package tech.zhenbei.unilibs.dsl.core.service

import tech.zhenbei.unilibs.rest.problem.ProblemException
import tech.zhenbei.unilibs.dsl.api.domain.enums.DslFormStatus
import tech.zhenbei.unilibs.dsl.api.domain.req.DslFormCreateReq
import tech.zhenbei.unilibs.dsl.api.domain.req.DslFormDraftSaveReq
import tech.zhenbei.unilibs.dsl.api.domain.resp.DslFormResp
import tech.zhenbei.unilibs.dsl.api.domain.resp.DslFormSubmissionResp
import tech.zhenbei.unilibs.dsl.api.domain.resp.DslFormSubmissionStatsResp
import tech.zhenbei.unilibs.dsl.api.domain.resp.DslFormSummaryResp
import tech.zhenbei.unilibs.dsl.api.domain.resp.DslPublicFormResp
import tech.zhenbei.unilibs.dsl.api.port.DslFormUnitOfWork
import tech.zhenbei.unilibs.dsl.api.service.DslFormService
import tech.zhenbei.unilibs.dsl.api.support.DslExceptions
import tech.zhenbei.unilibs.dsl.core.DslVersionMeta
import tech.zhenbei.unilibs.dsl.core.DslVersionService
import tech.zhenbei.unilibs.dsl.core.entity.DslFormEntity
import tech.zhenbei.unilibs.dsl.core.entity.DslFormVersionEntity
import tech.zhenbei.unilibs.dsl.core.repository.DslFormRepository
import tech.zhenbei.unilibs.dsl.core.repository.DslFormSubmissionRepository
import tech.zhenbei.unilibs.dsl.core.repository.DslFormVersionRepository
import tech.zhenbei.unilibs.dsl.core.service.validate.DslFormJsonValidator
import tech.zhenbei.unilibs.dsl.core.service.validate.FormAnswerSchemaCompiler
import tech.zhenbei.unilibs.dsl.core.service.validate.FsmlFieldRegistry
import tech.zhenbei.unilibs.dsl.core.store.DslFormDocumentStore
import tech.zhenbei.unilibs.dsl.core.support.DslFormStatsSupport
import tech.zhenbei.unilibs.dsl.core.support.DslFormSubmissionReader
import tech.zhenbei.unilibs.dsl.core.support.DslFormVersionedCsv
import tech.zhenbei.unilibs.dsl.core.support.DslPages
import tech.zhenbei.unilibs.rest.pagination.PageResult

import java.io.StringWriter
import java.io.Writer
import java.util.NoSuchElementException
import java.util.Objects
import java.util.function.Supplier

/**
 * FSML 表单控制台操作（镜像 DefaultDslPageService）。版本三件套
 * （草稿/不可变版本行/发布指针/撤发）由 unilibs-dsl [DslVersionService]
 * 内核编排，dvml_forms/dvml_form_versions 持久化细节收敛在
 * [DslFormDocumentStore]；保存草稿永不触碰指针，C 端不受影响。
 */
abstract class AbstractDslFormService(
    private val repository: DslFormRepository,
    private val versionRepository: DslFormVersionRepository,
    private val submissionRepository: DslFormSubmissionRepository,
    fields: FsmlFieldRegistry,
    unitOfWork: DslFormUnitOfWork,
) : DslFormService {

    protected val fields: FsmlFieldRegistry = java.util.Objects.requireNonNull(fields)
    private val unitOfWork: DslFormUnitOfWork = java.util.Objects.requireNonNull(unitOfWork)

    final override fun createForm(enterpriseId: Long?, req: DslFormCreateReq): String {
        return unitOfWork.execute(enterpriseId, if (req.formKey == null) "new" else req.formKey!!.trim()) { doCreateForm(enterpriseId, req) }
    }

    private fun doCreateForm(enterpriseId: Long?, req: DslFormCreateReq): String {
        requireEnterpriseId(enterpriseId)
        if (req.formKey == null || req.formKey!!.isBlank()) {
            throw badRequest("formKey 不能为空")
        }
        val formKey = req.formKey!!.trim()
        if (!FORM_KEY_PATTERN.matcher(formKey).matches()) {
            throw badRequest("formKey 只允许小写字母/数字/中划线")
        }
        val name = requireName(req.name)
        val catalogUuid = normalizeCatalog(req.catalogUuid)
        if (repository.findByKey(enterpriseId, formKey).isPresent) {
            throw badRequest("formKey 已存在: $formKey")
        }
        val form = DslFormEntity()
        form.enterpriseId = enterpriseId
        form.formKey = formKey
        form.name = name
        form.catalogUuid = catalogUuid
        form.schemaVersion = DslFormJsonValidator.SCHEMA_VERSION
        form.draftJson = DslFormJsonValidator.emptyFormJson(name)
        form.status = DslFormStatus.DRAFT
        repository.save(form)
        return form.uuid!!
    }

    override fun listForms(enterpriseId: Long?, q: String?, page: Int?, size: Int?): PageResult<DslFormSummaryResp> {
        val rows = repository.query(requireEnterpriseId(enterpriseId), q).stream()
                .map { obj: DslFormEntity -> toSummary(obj) }
                .toList()
        return DslPages.slice(rows, page, size)
    }

    override fun getForm(enterpriseId: Long?, formUuid: String): DslFormResp {
        val form = requireForm(enterpriseId, formUuid)
        return toResp(form, resolvePublishedVersion(form))
    }

    override fun findFormByKey(enterpriseId: Long?, formKey: String?): DslFormResp? {
        return repository.findByKey(enterpriseId, if (formKey == null) "" else formKey.trim())
                .map { form -> toResp(form, resolvePublishedVersion(form)) }
                .orElse(null)
    }

    final override fun saveDraft(enterpriseId: Long?, formUuid: String, req: DslFormDraftSaveReq): DslFormResp {
        return mutate(enterpriseId, formUuid, Supplier { doSaveDraft(enterpriseId, formUuid, req) })
    }

    private fun doSaveDraft(enterpriseId: Long?, formUuid: String, req: DslFormDraftSaveReq): DslFormResp {
        val form = requireForm(enterpriseId, formUuid)
        if (req.formJson == null || req.formJson!!.isBlank()) {
            throw badRequest("formJson 不能为空")
        }
        DslFormJsonValidator.parseValid(req.formJson, fields)
        if (req.name != null && !req.name!!.isBlank()) {
            if (req.name!!.length > MAX_NAME) {
                throw badRequest("表单名称最长 64 字")
            }
            form.name = req.name!!.trim()
        }
        versioned(form).saveDraft(req.formJson!!)
        return toResp(form, resolvePublishedVersion(form))
    }

    final override fun publishForm(enterpriseId: Long?, formUuid: String): DslFormResp {
        return mutate(enterpriseId, formUuid, Supplier { doPublishForm(enterpriseId, formUuid) })
    }

    private fun doPublishForm(enterpriseId: Long?, formUuid: String): DslFormResp {
        val form = requireForm(enterpriseId, formUuid)
        val document = DslFormJsonValidator.parseValid(form.draftJson, fields)
        FormAnswerSchemaCompiler.compileNode(document, fields)
        val published: DslVersionMeta = versioned(form).publish(null)
        val version = versionRepository.findById(published.id)
                .map { obj: DslFormVersionEntity -> obj.version }
                .orElseThrow { NoSuchElementException("FSML form version missing: " + form.formKey) }
        return toResp(form, version)
    }

    final override fun unpublishForm(enterpriseId: Long?, formUuid: String): DslFormResp {
        return mutate(enterpriseId, formUuid, Supplier { doUnpublishForm(enterpriseId, formUuid) })
    }

    private fun doUnpublishForm(enterpriseId: Long?, formUuid: String): DslFormResp {
        val form = requireForm(enterpriseId, formUuid)
        versioned(form).unpublish()
        return toResp(form, null)
    }

    final override fun deleteForm(enterpriseId: Long?, formUuid: String) {
        mutate(enterpriseId, formUuid, Supplier {
            doDeleteForm(enterpriseId, formUuid)
            null
        })
    }

    private fun doDeleteForm(enterpriseId: Long?, formUuid: String) {
        val form = requireForm(enterpriseId, formUuid)
        if (submissionRepository.countByForm(enterpriseId, form.id) > 0)
            throw DslExceptions.conflict("已有提交的表单不能删除，请下线并保留历史版本")
        versionRepository.deleteByFormId(form.id)
        repository.delete(form.id)
    }

    override fun listSubmissions(enterpriseId: Long?, formUuid: String, limit: Int?): List<DslFormSubmissionResp> {
        val form = requireForm(enterpriseId, formUuid)
        val capped = if (limit == null) 100 else Math.min(Math.max(1, limit), MAX_SUBMISSION_LIST)
        return submissionRepository.listByForm(enterpriseId, form.id, capped).stream()
                .map { submission: tech.zhenbei.unilibs.dsl.core.entity.DslFormSubmissionEntity ->
                    DslFormSubmissionResp(
                            submission.uuid!!, form.uuid!!, form.formKey!!,
                            submission.answersJson!!, submission.submitterRef, submission.context,
                            submission.submittedAt, submission.version)
                }
                .toList()
    }

    override fun listSubmissions(enterpriseId: Long?, formUuid: String, page: Int?, size: Int?): PageResult<DslFormSubmissionResp> {
        val form = requireForm(enterpriseId, formUuid)
        val current = if (page == null) 1 else Math.max(1, page)
        val requested = if (size == null) 20 else Math.min(100, Math.max(1, size))
        val offset = (current - 1).toLong() * requested
        val rows = submissionRepository.pageByForm(enterpriseId, form.id, offset, requested).stream()
                .map { submission: tech.zhenbei.unilibs.dsl.core.entity.DslFormSubmissionEntity ->
                    DslFormSubmissionResp(
                            submission.uuid!!, form.uuid!!, form.formKey!!,
                            submission.answersJson!!, submission.submitterRef, submission.context,
                            submission.submittedAt, submission.version)
                }
                .toList()
        return PageResult.of(rows, submissionRepository.countByForm(enterpriseId, form.id), current.toLong(), requested.toLong())
    }

    final override fun findSubmissions(enterpriseId: Long?, formUuid: String, submissionUuids: List<String>?): List<DslFormSubmissionResp> {
        val form = requireForm(enterpriseId, formUuid)
        if (submissionUuids == null || submissionUuids.isEmpty()) return listOf()
        if (submissionUuids.size > MAX_SUBMISSION_LIST) throw badRequest("每次最多查询 500 条提交")
        return submissionRepository.findByUuids(enterpriseId, form.id, submissionUuids).stream()
                .map { row -> DslFormSubmissionResp(row.uuid!!, form.uuid!!, form.formKey!!,
                        row.answersJson!!, row.submitterRef, row.context, row.submittedAt, row.version) }.toList()
    }

    final override fun submissionStats(enterpriseId: Long?, formUuid: String): DslFormSubmissionStatsResp {
        return submissionStats(enterpriseId, formUuid, null)
    }

    final override fun submissionStats(enterpriseId: Long?, formUuid: String, requestedVersion: Int?): DslFormSubmissionStatsResp {
        val form = requireForm(enterpriseId, formUuid)
        val versions = versionRepository.listByFormId(form.id)
        if (versions.isEmpty()) {
            if (requestedVersion != null)
                throw NoSuchElementException("FSML version not found: $requestedVersion")
            return DslFormSubmissionStatsResp(0, listOf(), null)
        }
        val version = if (requestedVersion != null) requestedVersion else if (form.publishedVersionId != null)
                versionRepository.findById(form.publishedVersionId).orElseThrow().version!!
        else
            versions.first().version!!
        val snapshot = versionRepository.find(form.id, version)
                .orElseThrow { NoSuchElementException("FSML version not found: $version") }
        val pages = DslFormJsonValidator.parseValid(snapshot.formJson, fields).path("pages")
        val rows = DslFormSubmissionReader.read(submissionRepository, enterpriseId, form.id, version)
        val stats = DslFormStatsSupport.aggregate(DslFormStatsSupport.statElements(pages), rows.stream()
                .map { row -> DslFormStatsSupport.AnswersRow.of(row.submittedAt, row.answersJson) }.toList())
        return DslFormSubmissionStatsResp(stats.total, stats.elements, version)
    }

    final override fun formVersion(enterpriseId: Long?, formUuid: String, version: Int): DslPublicFormResp {
        val form = requireForm(enterpriseId, formUuid)
        val snapshot = versionRepository.find(form.id, version)
                .orElseThrow { NoSuchElementException("FSML version not found: $version") }
        return DslPublicFormResp(form.formKey!!, snapshot.formJson!!, version, snapshot.schemaVersion!!)
    }

    final override fun exportSubmissionsCsv(enterpriseId: Long?, formUuid: String): String {
        val writer = StringWriter()
        exportSubmissionsCsv(enterpriseId, formUuid, writer)
        return writer.toString()
    }

    final override fun exportSubmissionsCsv(enterpriseId: Long?, formUuid: String, writer: Writer) {
        val form = requireForm(enterpriseId, formUuid)
        val through = submissionRepository.lastIdByForm(enterpriseId, form.id)
        val definitions = LinkedHashMap<Int, tools.jackson.databind.JsonNode>()
        for (version in versionRepository.listByFormId(form.id)) {
            definitions[version.version!!] = DslFormJsonValidator.parseValid(version.formJson, fields).path("pages")
        }
        val export = DslFormVersionedCsv(writer, definitions)
        DslFormSubmissionReader.forEach(submissionRepository, enterpriseId, form.id, null, through) { batch -> export.append(batch) }
    }

    /**
     * 版本编排走 unilibs-dsl 内核：store 适配器绑定当前已加载的表单实体（文档×租户）
     */
    private fun versioned(form: DslFormEntity): DslVersionService {
        return DslVersionService(DslFormDocumentStore(form, repository, versionRepository))
    }

    private fun <T> mutate(enterpriseId: Long?, formUuid: String, operation: Supplier<T>): T {
        // Resolve the stable key before locking; operation reloads after locking. Submit locks the same key.
        val key = requireForm(enterpriseId, formUuid).formKey!!
        return unitOfWork.execute(enterpriseId, key, operation)
    }

    private fun requireForm(enterpriseId: Long?, formUuid: String): DslFormEntity {
        return repository.findByUuid(formUuid)
                .filter { candidate -> Objects.equals(candidate.enterpriseId, requireEnterpriseId(enterpriseId)) }
                .orElseThrow { NoSuchElementException("表单不存在") }
    }

    /**
     * 指针 → 版本号（版本行缺失视为未发布）
     */
    private fun resolvePublishedVersion(form: DslFormEntity): Int? {
        if (form.status != DslFormStatus.PUBLISHED || form.publishedVersionId == null) {
            return null
        }
        return versionRepository.findById(form.publishedVersionId)
                .map { obj: DslFormVersionEntity -> obj.version }
                .orElseThrow { NoSuchElementException("FSML form version missing: " + form.formKey) }
    }

    private fun toSummary(form: DslFormEntity): DslFormSummaryResp {
        val publishedVersion = resolvePublishedVersion(form)
        val draftDirty = versioned(form).isDraftDirty()
        return DslFormSummaryResp(form.uuid!!, form.formKey!!, form.name!!,
                form.catalogUuid, form.status!!.name.lowercase(), publishedVersion, draftDirty, form.updatedAt)
    }

    private fun toResp(form: DslFormEntity, publishedVersion: Int?): DslFormResp {
        return DslFormResp(form.uuid!!, form.formKey!!, form.name!!, form.catalogUuid,
                form.schemaVersion!!, form.status!!.name.lowercase(), publishedVersion, form.draftJson!!,
                form.publishedAt, form.createdAt, form.updatedAt)
    }

    private fun requireEnterpriseId(enterpriseId: Long?): Long {
        if (enterpriseId == null) {
            throw badRequest("缺少企业上下文")
        }
        return enterpriseId
    }

    private fun requireName(name: String?): String {
        if (name == null || name.isBlank()) {
            throw badRequest("表单名称不能为空")
        }
        if (name.length > MAX_NAME) {
            throw badRequest("表单名称最长 64 字")
        }
        return name.trim()
    }

    /**
     * 分类透传字段（content_catalogs uuid）：trimToNull + 长度上限，引擎不校验其存在性
     */
    private fun normalizeCatalog(catalogUuid: String?): String? {
        if (catalogUuid == null || catalogUuid.isBlank()) {
            return null
        }
        if (catalogUuid.trim().length > MAX_CATALOG) {
            throw badRequest("分类标识最长 64 字")
        }
        return catalogUuid.trim()
    }

    companion object {
        private const val MAX_NAME = 64
        private const val MAX_CATALOG = 64
        private const val MAX_SUBMISSION_LIST = 500
        private val FORM_KEY_PATTERN =
                java.util.regex.Pattern.compile("^(?:[a-z][a-z0-9-]{0,62}|[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12})$")

        @JvmStatic
        internal fun badRequest(message: String): ProblemException {
            return DslExceptions.badRequest(message)
        }
    }
}
