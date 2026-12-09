package tech.zhenbei.unilibs.dsl.core.store

import tech.zhenbei.unilibs.dsl.api.domain.enums.DslFormStatus
import tech.zhenbei.unilibs.dsl.core.DslDocumentStore
import tech.zhenbei.unilibs.dsl.core.DslVersionMeta
import tech.zhenbei.unilibs.dsl.core.entity.DslFormEntity
import tech.zhenbei.unilibs.dsl.core.entity.DslFormVersionEntity
import tech.zhenbei.unilibs.dsl.core.repository.DslFormRepository
import tech.zhenbei.unilibs.dsl.core.repository.DslFormVersionRepository

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * FSML 表单的引擎内核存储适配器：一个实例绑定一份已加载的表单实体
 * （store = 一份文档 × 一个租户，内核 SPI 契约）。把 dvml_forms
 * （草稿/指针/status/publishedAt）与 dvml_form_versions（不可变版本行，
 * 只 insert 与读）的持久化细节收敛到这一处，供 unilibs-dsl
 * DslVersionService 编排——发布/撤发/回滚的指针变迁全部经由
 * [movePublishedPointer]，别处不得直写 publishedVersionId/status。
 */
class DslFormDocumentStore(
    private val form: DslFormEntity,
    private val repository: DslFormRepository,
    private val versionRepository: DslFormVersionRepository,
) : DslDocumentStore {

    override fun loadDraft(): String? {
        return form.draftJson
    }

    override fun saveDraft(content: String) {
        form.draftJson = content
        form.updatedAt = LocalDateTime.now()
        repository.save(form)
    }

    override fun loadPublishedContent(): String? {
        if (form.publishedVersionId == null) {
            return null
        }
        return versionRepository.findById(form.publishedVersionId)
                .map { obj: DslFormVersionEntity -> obj.formJson }
                .orElse(null)
    }

    override fun createVersion(content: String, label: String?): DslVersionMeta {
        val snapshot = DslFormVersionEntity()
        snapshot.formId = form.id
        snapshot.version = versionRepository.nextVersion(form.id)
        snapshot.schemaVersion = form.schemaVersion
        snapshot.formJson = content
        versionRepository.save(snapshot)
        return toMeta(snapshot)
    }

    override fun loadVersion(versionId: Long): DslVersionMeta? {
        return versionRepository.findById(versionId)
                .map { snapshot: DslFormVersionEntity -> toMeta(snapshot) }
                .orElse(null)
    }

    override fun listVersions(): List<DslVersionMeta> {
        return versionRepository.listByFormId(form.id)
                .map { snapshot: DslFormVersionEntity -> toMeta(snapshot) }
    }

    override fun publishedVersionId(): Long? {
        return form.publishedVersionId
    }

    override fun movePublishedPointer(versionId: Long?) {
        form.publishedVersionId = versionId
        if (versionId == null) {
            form.status = DslFormStatus.DRAFT
            form.publishedAt = null
        } else {
            form.status = DslFormStatus.PUBLISHED
            form.publishedAt = LocalDateTime.now()
        }
        form.updatedAt = LocalDateTime.now()
        repository.save(form)
    }

    private fun toMeta(snapshot: DslFormVersionEntity): DslVersionMeta {
        return DslVersionMeta(
                snapshot.id!!,
                "v" + snapshot.version,
                toInstant(snapshot.createdAt),
                snapshot.formJson!!,
        )
    }

    companion object {
        private fun toInstant(time: LocalDateTime?): Instant {
            return time?.atZone(ZoneId.systemDefault())?.toInstant() ?: Instant.now()
        }
    }
}
