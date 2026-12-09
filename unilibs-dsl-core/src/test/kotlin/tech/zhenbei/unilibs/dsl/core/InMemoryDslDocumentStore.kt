package tech.zhenbei.unilibs.dsl.core

import java.time.Instant
import java.util.concurrent.atomic.AtomicLong

/** 单测用内存 SPI 实现：一个实例 = 一份文档（租户维度与本测试无关） */
class InMemoryDslDocumentStore : DslDocumentStore {
    private val idGen = AtomicLong(0)
    private var draft: String? = null
    private val versions = mutableListOf<DslVersionMeta>()
    private var pointer: Long? = null

    override fun loadDraft(): String? = draft

    override fun saveDraft(content: String) {
        draft = content
    }

    override fun loadPublishedContent(): String? =
        pointer?.let { id -> versions.firstOrNull { it.id == id }?.content }

    override fun createVersion(content: String, label: String?): DslVersionMeta {
        val version = DslVersionMeta(idGen.incrementAndGet(), label, Instant.now(), content)
        versions += version
        return version
    }

    override fun loadVersion(versionId: Long): DslVersionMeta? = versions.firstOrNull { it.id == versionId }

    override fun listVersions(): List<DslVersionMeta> = versions.toList()

    override fun publishedVersionId(): Long? = pointer

    override fun movePublishedPointer(versionId: Long?) {
        pointer = versionId
    }
}
