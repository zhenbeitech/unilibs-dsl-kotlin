package tech.zhenbei.unilibs.dsl.core.service

import tech.zhenbei.unilibs.rest.problem.ProblemException
import tech.zhenbei.unilibs.dsl.api.domain.enums.DslFormStatus
import tech.zhenbei.unilibs.dsl.api.domain.req.DslFormSubmitReq
import tech.zhenbei.unilibs.dsl.api.domain.resp.DslFormSubmissionStatsResp
import tech.zhenbei.unilibs.dsl.api.domain.resp.DslPublicFormResp
import tech.zhenbei.unilibs.dsl.api.port.DslContextPort
import tech.zhenbei.unilibs.dsl.api.port.DslFormUnitOfWork
import tech.zhenbei.unilibs.dsl.api.port.DslTenantPort
import tech.zhenbei.unilibs.dsl.api.service.DslFormPublicService
import tech.zhenbei.unilibs.dsl.api.support.DslExceptions
import tech.zhenbei.unilibs.dsl.core.entity.DslFormEntity
import tech.zhenbei.unilibs.dsl.core.entity.DslFormSubmissionEntity
import tech.zhenbei.unilibs.dsl.core.entity.DslFormVersionEntity
import tech.zhenbei.unilibs.dsl.core.repository.DslDuplicateKeyException
import tech.zhenbei.unilibs.dsl.core.repository.DslFormRepository
import tech.zhenbei.unilibs.dsl.core.repository.DslFormSubmissionRepository
import tech.zhenbei.unilibs.dsl.core.repository.DslFormVersionRepository
import tech.zhenbei.unilibs.dsl.core.service.validate.DslFormJsonValidator
import tech.zhenbei.unilibs.dsl.core.service.validate.FormSubmissionValidator
import tech.zhenbei.unilibs.dsl.core.service.validate.FsmlFieldRegistry
import tech.zhenbei.unilibs.dsl.core.support.DslFormStatsSupport
import tech.zhenbei.unilibs.dsl.core.support.DslFormSubmissionReader

import tools.jackson.databind.JsonNode

import java.time.LocalDateTime
import java.util.NoSuchElementException

/**
 * FSML 表单 C 端公开操作：企业由 enterpriseUuid 解析（页面/内容同款），
 * 只暴露发布指针指向的不可变版本快照（Runtime 永不读草稿）；提交按编译契约
 * 语义（FormSubmissionValidator）权威校验后落库并绑定命中 version；顺带留存
 * 提交者引用（由宿主可选解析）与不透明上下文，提交后发布
 * [tech.zhenbei.unilibs.dsl.api.domain.event.DslFormSubmittedEvent] 供宿主订阅并解释其业务含义。
 */
abstract class AbstractDslFormPublicService(
    protected val repository: DslFormRepository,
    protected val versionRepository: DslFormVersionRepository,
    protected val submissionRepository: DslFormSubmissionRepository,
    private val tenantPort: DslTenantPort?,
    private val contextPort: DslContextPort?,
    fields: FsmlFieldRegistry,
    unitOfWork: DslFormUnitOfWork,
) : DslFormPublicService {

    protected val fields: FsmlFieldRegistry = java.util.Objects.requireNonNull(fields)
    protected val unitOfWork: DslFormUnitOfWork = java.util.Objects.requireNonNull(unitOfWork)

    override fun publishedForm(enterpriseUuid: String?, formKey: String?): DslPublicFormResp {
        return publishedForm(resolveEnterpriseId(enterpriseUuid), formKey)
    }

    final override fun publishedForm(enterpriseId: Long?, formKey: String?): DslPublicFormResp {
        if (formKey == null || formKey.isBlank()) {
            throw badRequest("缺少 formKey")
        }
        val form = repository.findByKey(enterpriseId, formKey.trim())
                .orElseThrow { NoSuchElementException("FSML form not found: $formKey") }
        val version = resolvePublishedVersion(form, formKey)
        return DslPublicFormResp(form.formKey!!, version.formJson!!,
                version.version, version.schemaVersion!!)
    }

    final override fun submit(enterpriseUuid: String?, formKey: String?, req: DslFormSubmitReq?): String {
        return submit(resolveEnterpriseId(enterpriseUuid), formKey, req)
    }

    final override fun submit(enterpriseId: Long?, formKey: String?, req: DslFormSubmitReq?): String {
        if (enterpriseId == null) throw badRequest("缺少企业上下文")
        return unitOfWork.execute(enterpriseId, if (formKey == null) "" else formKey.trim()) { doSubmit(enterpriseId, formKey, req) }
    }

    private fun doSubmit(enterpriseId: Long?, formKey: String?, req: DslFormSubmitReq?): String {
        val answers = req?.answers
        val form = repository.findByKey(enterpriseId, if (formKey == null) "" else formKey.trim())
                .orElseThrow { NoSuchElementException("FSML form not found: $formKey") }
        val version = resolvePublishedVersion(form, formKey)
        if (req != null && req.version != null && req.version != version.version)
            throw DslExceptions.conflict("表单版本已更新，请重新打开后填写")
        val publishedForm = DslFormJsonValidator.parseValid(version.formJson, fields)
        val violations = FormSubmissionValidator.validate(publishedForm, answers, fields)
        if (violations.isNotEmpty()) {
            throw badRequest(violations.joinToString("；"))
        }
        // C 端登录身份顺带落列（匿名提交为 null）——经上下文端口可选解析（宿主适配）
        val userUuid = contextPort?.currentUserUuidOrNull()
        validateBusinessSubmission(enterpriseId, form.formKey, publishedForm, answers, req)

        val submission = DslFormSubmissionEntity()
        submission.enterpriseId = enterpriseId
        submission.formId = form.id
        submission.formKey = form.formKey
        submission.version = version.version
        submission.answersJson = answers.toString()
        submission.submitterRef = userUuid
        submission.context = req!!.context ?: java.util.Map.of()
        submission.submittedAt = LocalDateTime.now()
        try {
            submissionRepository.save(submission)
        } catch (duplicateSubmitter: DslDuplicateKeyException) {
            throw duplicateSubmission(duplicateSubmitter)
        }
        unitOfWork.afterCommit { submissionCommitted(form, submission, publishedForm, answers, req) }
        return submission.uuid!!
    }

    protected abstract fun duplicateSubmission(failure: DslDuplicateKeyException): RuntimeException

    /**
     * Host-only policy hooks. Validation runs before save, notification after the outermost commit.
     */
    protected abstract fun validateBusinessSubmission(enterpriseId: Long?, formKey: String?, form: JsonNode, answers: JsonNode?, request: DslFormSubmitReq?)

    protected abstract fun submissionCommitted(form: DslFormEntity, submission: DslFormSubmissionEntity,
                                               document: JsonNode, answers: JsonNode?, request: DslFormSubmitReq?)

    override fun stats(enterpriseUuid: String?, formKey: String?): DslFormSubmissionStatsResp {
        val enterpriseId = resolveEnterpriseId(enterpriseUuid)
        val form = repository.findByKey(enterpriseId, if (formKey == null) "" else formKey.trim())
                .orElseThrow { NoSuchElementException("FSML form not found: $formKey") }
        val version = resolvePublishedVersion(form, formKey)
        val publishedForm = DslFormJsonValidator.parseValid(version.formJson, fields)
        val elements = DslFormStatsSupport.statElements(publishedForm.path("pages"))
        val rows = DslFormSubmissionReader.read(submissionRepository, enterpriseId, form.id, version.version)
        val stats = DslFormStatsSupport.aggregate(elements, rows.stream()
                .map { row -> DslFormStatsSupport.AnswersRow.of(row.submittedAt, row.answersJson) }
                .toList())
        return DslFormSubmissionStatsResp(stats.total, stats.elements, version.version)
    }

    override fun publishedFormEnterpriseId(enterpriseUuid: String?, formKey: String?): Long? {
        val enterpriseId = resolveEnterpriseId(enterpriseUuid)
        val form = repository.findByKey(enterpriseId, if (formKey == null) "" else formKey.trim())
                .orElseThrow { NoSuchElementException("FSML form not found: $formKey") }
        resolvePublishedVersion(form, formKey)
        return enterpriseId
    }

    private fun trimToNull(value: String?): String? {
        if (value == null || value.isBlank()) {
            return null
        }
        val trimmed = value.trim()
        return if (trimmed.isEmpty()) null else trimmed
    }

    private fun resolvePublishedVersion(form: DslFormEntity, formKey: String?): DslFormVersionEntity {
        if (form.status != DslFormStatus.PUBLISHED || form.publishedVersionId == null) {
            throw NoSuchElementException("FSML form not published: $formKey")
        }
        return versionRepository.findById(form.publishedVersionId)
                .orElseThrow { NoSuchElementException("FSML form version missing: $formKey") }
    }

    private fun resolveEnterpriseId(enterpriseUuid: String?): Long {
        if (enterpriseUuid == null || enterpriseUuid.isBlank()) {
            throw badRequest("缺少 enterpriseUuid")
        }
        if (tenantPort == null) {
            throw DslExceptions.serviceUnavailable("企业服务不可用")
        }
        val id = tenantPort.resolveEnterpriseId(enterpriseUuid.trim())
            ?: throw NoSuchElementException("Enterprise not found: $enterpriseUuid")
        return id
    }

    companion object {
        @JvmStatic
        internal fun badRequest(message: String): ProblemException {
            return DslExceptions.badRequest(message)
        }
    }
}
