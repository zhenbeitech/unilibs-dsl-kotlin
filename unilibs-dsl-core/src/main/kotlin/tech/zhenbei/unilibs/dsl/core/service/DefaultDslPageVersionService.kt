package tech.zhenbei.unilibs.dsl.core.service

import tech.zhenbei.unilibs.dsl.api.domain.req.DslPageVersionRollbackReq
import tech.zhenbei.unilibs.dsl.api.domain.resp.DslPageResp
import tech.zhenbei.unilibs.dsl.api.domain.resp.DslPageVersionDetailResp
import tech.zhenbei.unilibs.dsl.api.domain.resp.DslPageVersionResp
import tech.zhenbei.unilibs.dsl.api.service.DslPageValidator
import tech.zhenbei.unilibs.dsl.api.service.DslPageVersionService
import tech.zhenbei.unilibs.dsl.core.DslVersionService
import tech.zhenbei.unilibs.dsl.core.entity.DslPageEntity
import tech.zhenbei.unilibs.dsl.core.entity.DslPageVersionEntity
import tech.zhenbei.unilibs.dsl.core.repository.DslPageRepository
import tech.zhenbei.unilibs.dsl.core.repository.DslPageVersionRepository
import tech.zhenbei.unilibs.dsl.core.service.convert.DslPageViews
import tech.zhenbei.unilibs.dsl.core.service.runtime.DslSnapshotCache
import tech.zhenbei.unilibs.dsl.core.store.DslPageDocumentStore
import tech.zhenbei.unilibs.dsl.core.support.DslPages
import tech.zhenbei.unilibs.rest.pagination.PageResult

import org.springframework.transaction.annotation.Transactional

import java.util.NoSuchElementException

/**
 * DVML 页面版本：不可变快照读取 + 指针式回滚。回滚编排由 unilibs-dsl
 * [DslVersionService] 承担——旧内容发布为新版本、历史行绝不改写（原方案 §78）。
 */
open class DefaultDslPageVersionService(
    private val repository: DslPageRepository,
    private val versionRepository: DslPageVersionRepository,
    /**
     * 可空（redis 缺席降级）：回滚即指针前移，失效 C 端快照缓存
     */
    private val snapshotCache: DslSnapshotCache?,
    private val pageValidator: DslPageValidator,
) : DslPageVersionService {

    constructor(repository: DslPageRepository,
                versionRepository: DslPageVersionRepository,
                snapshotCache: DslSnapshotCache) : this(repository, versionRepository, snapshotCache, DefaultDslPageValidator())

    override fun listVersions(enterpriseId: Long?, pageUuid: String, page: Int?, size: Int?): PageResult<DslPageVersionResp> {
        val pageEntity = requirePage(enterpriseId, pageUuid)
        val rows = versionRepository.listByPageId(pageEntity.id).stream()
                .map { obj: DslPageVersionEntity -> DslPageViews.toVersionResp(obj) }
                .toList()
        return DslPages.slice(rows, page, size)
    }

    override fun getVersion(enterpriseId: Long?, pageUuid: String, version: Int): DslPageVersionDetailResp {
        val pageEntity = requirePage(enterpriseId, pageUuid)
        val row = versionRepository.find(pageEntity.id, version)
                .orElseThrow { NoSuchElementException("DVML page version not found: $version") }
        return DslPageViews.toVersionDetail(row)
    }

    @Transactional
    override fun rollback(enterpriseId: Long?, pageUuid: String, req: DslPageVersionRollbackReq?): DslPageResp {
        val pageEntity = requirePage(enterpriseId, pageUuid)
        val targetVersion = if (req == null || req.version == null) -1 else req.version!!
        val source = versionRepository.find(pageEntity.id, targetVersion)
                .orElseThrow { NoSuchElementException("DVML page version not found: $targetVersion") }

        // 防御：历史快照也必须过当前协议校验，再由内核以新版本发布（不改写历史行）
        pageValidator.validate(source.schemaJson!!)
        DslVersionService(DslPageDocumentStore(pageEntity, repository, versionRepository))
                .rollback(source.id!!)
        if (snapshotCache != null) {
            snapshotCache.evict(pageEntity.enterpriseId, pageEntity.pageKey)
        }
        val publishedVersion = versionRepository.findById(pageEntity.publishedVersionId)
                .map { obj: DslPageVersionEntity -> obj.version }
                .orElseThrow { NoSuchElementException("DVML page version missing after rollback") }
        return DslPageResp(
                pageEntity.uuid!!,
                pageEntity.pageKey!!,
                pageEntity.name!!,
                pageEntity.catalogUuid,
                pageEntity.schemaVersion!!,
                pageEntity.status!!.name.lowercase(),
                publishedVersion,
                pageEntity.draftJson!!,
                pageEntity.publishedAt,
                pageEntity.createdAt,
                pageEntity.updatedAt)
    }

    private fun requirePage(enterpriseId: Long?, pageUuid: String): DslPageEntity {
        return DslPageLookup.requirePage(repository, enterpriseId, pageUuid)
    }
}
