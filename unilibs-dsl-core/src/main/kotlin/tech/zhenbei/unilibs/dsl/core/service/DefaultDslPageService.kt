package tech.zhenbei.unilibs.dsl.core.service

import tech.zhenbei.unilibs.rest.problem.ProblemException
import tech.zhenbei.unilibs.dsl.api.domain.enums.DslPageStatus
import tech.zhenbei.unilibs.dsl.api.domain.req.DslPageCreateReq
import tech.zhenbei.unilibs.dsl.api.domain.req.DslPageDraftSaveReq
import tech.zhenbei.unilibs.dsl.api.domain.resp.DslPageResp
import tech.zhenbei.unilibs.dsl.api.domain.resp.DslPageSummaryResp
import tech.zhenbei.unilibs.dsl.api.service.DslPageService
import tech.zhenbei.unilibs.dsl.api.service.DslPageValidator
import tech.zhenbei.unilibs.dsl.api.support.DslExceptions
import tech.zhenbei.unilibs.dsl.core.DslVersionMeta
import tech.zhenbei.unilibs.dsl.core.DslVersionService
import tech.zhenbei.unilibs.dsl.core.entity.DslPageEntity
import tech.zhenbei.unilibs.dsl.core.entity.DslPageVersionEntity
import tech.zhenbei.unilibs.dsl.core.repository.DslPageRepository
import tech.zhenbei.unilibs.dsl.core.repository.DslPageVersionRepository
import tech.zhenbei.unilibs.dsl.core.service.convert.DslPageViews
import tech.zhenbei.unilibs.dsl.core.service.runtime.DslSnapshotCache
import tech.zhenbei.unilibs.dsl.core.service.validate.DslPageJsonValidator
import tech.zhenbei.unilibs.dsl.core.store.DslPageDocumentStore
import tech.zhenbei.unilibs.dsl.core.support.DslPages
import tech.zhenbei.unilibs.rest.pagination.PageResult

import org.springframework.transaction.annotation.Transactional

import java.util.regex.Pattern

/**
 * DVML 页面控制台操作。版本三件套（草稿/不可变版本行/发布指针/撤发，原方案 §40）
 * 由 unilibs-dsl [DslVersionService] 内核编排，dvml_pages/dvml_page_versions
 * 持久化细节收敛在 [DslPageDocumentStore]；保存草稿永不触碰指针，C 端不受影响。
 */
open class DefaultDslPageService(
    private val repository: DslPageRepository,
    private val versionRepository: DslPageVersionRepository,
    /**
     * 可空（redis 缺席降级）：发布指针变更时失效 C 端快照缓存
     */
    private val snapshotCache: DslSnapshotCache?,
    private val pageValidator: DslPageValidator,
) : DslPageService {

    constructor(repository: DslPageRepository,
                versionRepository: DslPageVersionRepository,
                snapshotCache: DslSnapshotCache) : this(repository, versionRepository, snapshotCache, DefaultDslPageValidator())

    override fun createPage(enterpriseId: Long?, req: DslPageCreateReq): String {
        if (req.pageKey == null || req.pageKey!!.isBlank()) {
            throw badRequest("pageKey 不能为空")
        }
        val pageKey = req.pageKey!!.trim()
        if (!PAGE_KEY_PATTERN.matcher(pageKey).matches()) {
            throw badRequest("pageKey 只允许小写字母/数字/中划线")
        }
        val name = requireName(req.name)
        requireEnterpriseId(enterpriseId)
        val catalogUuid = normalizeCatalog(req.catalogUuid)
        if (repository.findByKey(enterpriseId, pageKey).isPresent) {
            throw badRequest("pageKey 已存在: $pageKey")
        }
        val page = DslPageEntity()
        page.enterpriseId = enterpriseId
        page.pageKey = pageKey
        page.name = name
        page.catalogUuid = catalogUuid
        page.schemaVersion = DslPageJsonValidator.SCHEMA_VERSION
        page.draftJson = DslPageJsonValidator.emptyPageJson(name)
        pageValidator.validate(page.draftJson!!)
        page.status = DslPageStatus.DRAFT
        repository.save(page)
        return page.uuid!!
    }

    override fun listPages(enterpriseId: Long?, q: String?, page: Int?, size: Int?): PageResult<DslPageSummaryResp> {
        val rows = repository.query(requireEnterpriseId(enterpriseId), q).stream()
                .map { obj: DslPageEntity -> toSummaryWithDirty(obj) }
                .toList()
        return DslPages.slice(rows, page, size)
    }

    override fun getPage(enterpriseId: Long?, pageUuid: String): DslPageResp {
        val page = requirePage(enterpriseId, pageUuid)
        return DslPageViews.toResp(page, publishedVersionOf(page))
    }

    override fun saveDraft(enterpriseId: Long?, pageUuid: String, req: DslPageDraftSaveReq): DslPageResp {
        val page = requirePage(enterpriseId, pageUuid)
        if (req.draftJson == null || req.draftJson!!.isBlank()) {
            throw badRequest("draftJson 不能为空")
        }
        // 服务端强制再校验（原方案 §39）
        pageValidator.validate(req.draftJson!!)
        if (req.name != null) {
            page.name = requireName(req.name)
        }
        versioned(page).saveDraft(req.draftJson!!)
        return DslPageViews.toResp(page, publishedVersionOf(page))
    }

    @Transactional
    override fun publishPage(enterpriseId: Long?, pageUuid: String): DslPageResp {
        val page = requirePage(enterpriseId, pageUuid)
        // 冻结前再校验一次（发布路径的权威校验）
        pageValidator.validate(page.draftJson!!)
        val published = versioned(page).publish(null)
        evictSnapshot(page)
        return DslPageViews.toResp(page, businessVersionOf(published))
    }

    @Transactional
    override fun unpublishPage(enterpriseId: Long?, pageUuid: String): DslPageResp {
        val page = requirePage(enterpriseId, pageUuid)
        if (!DslPageViews.isPublished(page)) {
            throw badRequest("页面尚未发布")
        }
        versioned(page).unpublish()
        evictSnapshot(page)
        return DslPageViews.toResp(page, null)
    }

    @Transactional
    override fun deletePage(enterpriseId: Long?, pageUuid: String) {
        val page = requirePage(enterpriseId, pageUuid)
        versionRepository.deleteByPageId(page.id)
        repository.delete(page.id)
        evictSnapshot(page)
    }

    override fun existsByPageKey(enterpriseId: Long?, pageKey: String): Boolean {
        if (pageKey.isBlank()) {
            return false
        }
        return repository.findByKey(requireEnterpriseId(enterpriseId), pageKey.trim()).isPresent
    }

    /**
     * 发布指针变更/页面删除后失效 C 端快照缓存（cache 可空降级）
     */
    private fun evictSnapshot(page: DslPageEntity) {
        if (snapshotCache != null) {
            snapshotCache.evict(page.enterpriseId, page.pageKey)
        }
    }

    private fun publishedVersionOf(page: DslPageEntity): Int? {
        if (page.publishedVersionId == null) {
            return null
        }
        return versionRepository.findById(page.publishedVersionId)
                .map { obj: DslPageVersionEntity -> obj.version }
                .orElse(null)
    }

    /**
     * 列表行：版本号与「待更新」判定均出自内核（dirty 特指已发布又改过）
     */
    private fun toSummaryWithDirty(page: DslPageEntity): DslPageSummaryResp {
        return DslPageViews.toSummary(page, publishedVersionOf(page), versioned(page).isDraftDirty())
    }

    /**
     * 版本编排走 unilibs-dsl 内核：store 适配器绑定当前已加载的页面实体（文档×租户）
     */
    private fun versioned(page: DslPageEntity): DslVersionService {
        return DslVersionService(DslPageDocumentStore(page, repository, versionRepository))
    }

    /**
     * 内核版本行主键 → 业务版本号（列表/详情展示用）
     */
    private fun businessVersionOf(meta: DslVersionMeta): Int? {
        return versionRepository.findById(meta.id)
                .map { obj: DslPageVersionEntity -> obj.version }
                .orElse(null)
    }

    private fun requirePage(enterpriseId: Long?, pageUuid: String): DslPageEntity {
        return DslPageLookup.requirePage(repository, requireEnterpriseId(enterpriseId), pageUuid)
    }

    companion object {
        private const val MAX_NAME = 64
        private const val MAX_CATALOG = 64

        /**
         * 与 api 契约 @Pattern 同式的 pageKey 守卫（服务层权威，web 层注解只是前置提示）
         */
        private val PAGE_KEY_PATTERN: Pattern =
                Pattern.compile("^[a-z][a-z0-9-]{0,62}[a-z0-9]$")

        private fun requireName(name: String?): String {
            if (name == null || name.isBlank()) {
                throw badRequest("页面名称不能为空")
            }
            val trimmed = name.trim()
            if (trimmed.length > MAX_NAME) {
                throw badRequest("页面名称最长 " + MAX_NAME + " 字")
            }
            return trimmed
        }

        /**
         * 分类透传字段（content_catalogs uuid）：trimToNull + 长度上限，引擎不校验其存在性
         */
        private fun normalizeCatalog(catalogUuid: String?): String? {
            if (catalogUuid == null || catalogUuid.isBlank()) {
                return null
            }
            if (catalogUuid.trim().length > MAX_CATALOG) {
                throw badRequest("分类标识最长 " + MAX_CATALOG + " 字")
            }
            return catalogUuid.trim()
        }

        private fun requireEnterpriseId(enterpriseId: Long?): Long {
            if (enterpriseId == null) {
                throw IllegalStateException("enterpriseId is required")
            }
            return enterpriseId
        }

        @JvmStatic
        internal fun badRequest(message: String): ProblemException {
            return DslExceptions.badRequest(message)
        }
    }
}
