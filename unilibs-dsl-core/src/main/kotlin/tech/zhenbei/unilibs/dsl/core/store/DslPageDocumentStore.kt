package tech.zhenbei.unilibs.dsl.core.store

import tech.zhenbei.unilibs.dsl.api.domain.enums.DslPageStatus
import tech.zhenbei.unilibs.dsl.core.DslDocumentStore
import tech.zhenbei.unilibs.dsl.core.DslVersionMeta
import tech.zhenbei.unilibs.dsl.core.entity.DslPageEntity
import tech.zhenbei.unilibs.dsl.core.entity.DslPageVersionEntity
import tech.zhenbei.unilibs.dsl.core.repository.DslPageRepository
import tech.zhenbei.unilibs.dsl.core.repository.DslPageVersionRepository

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * DVML 页面的引擎内核存储适配器（镜像 [DslFormDocumentStore]）：一个实例
 * 绑定一份已加载的页面实体。把 dvml_pages（草稿/指针/status/publishedAt）与
 * dvml_page_versions（不可变版本行）的持久化细节收敛到这一处，供 unilibs-dsl
 * DslVersionService 编排。指针清空（撤发）走 [DslPageRepository.unpublish]——
 * 选择性更新会跳过 null 列，普通 save 落不了 null 指针。
 */
class DslPageDocumentStore(
    private val page: DslPageEntity,
    private val repository: DslPageRepository,
    private val versionRepository: DslPageVersionRepository,
) : DslDocumentStore {

    override fun loadDraft(): String? {
        return page.draftJson
    }

    override fun saveDraft(content: String) {
        page.draftJson = content
        repository.save(page)
    }

    override fun loadPublishedContent(): String? {
        if (page.publishedVersionId == null) {
            return null
        }
        return versionRepository.findById(page.publishedVersionId)
                .map { obj: DslPageVersionEntity -> obj.schemaJson }
                .orElse(null)
    }

    override fun createVersion(content: String, label: String?): DslVersionMeta {
        val version = DslPageVersionEntity()
        version.pageId = page.id
        version.version = versionRepository.nextVersion(page.id)
        version.schemaVersion = page.schemaVersion
        version.schemaJson = content
        versionRepository.save(version)
        return toMeta(version)
    }

    override fun loadVersion(versionId: Long): DslVersionMeta? {
        return versionRepository.findById(versionId)
                .map { row: DslPageVersionEntity -> toMeta(row) }
                .orElse(null)
    }

    override fun listVersions(): List<DslVersionMeta> {
        return versionRepository.listByPageId(page.id)
                .map { row: DslPageVersionEntity -> toMeta(row) }
    }

    override fun publishedVersionId(): Long? {
        return page.publishedVersionId
    }

    override fun movePublishedPointer(versionId: Long?) {
        page.publishedVersionId = versionId
        if (versionId == null) {
            // 指针/时间清 null 不能走 save（选择性更新跳过 null 列）
            repository.unpublish(page.id)
            return
        }
        page.status = DslPageStatus.PUBLISHED
        page.publishedAt = LocalDateTime.now()
        repository.save(page)
    }

    private fun toMeta(version: DslPageVersionEntity): DslVersionMeta {
        return DslVersionMeta(
                version.id!!,
                "v" + version.version,
                toInstant(version.createdAt),
                version.schemaJson!!,
        )
    }

    companion object {
        private fun toInstant(time: LocalDateTime?): Instant {
            return time?.atZone(ZoneId.systemDefault())?.toInstant() ?: Instant.now()
        }
    }
}
