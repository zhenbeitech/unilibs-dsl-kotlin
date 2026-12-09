package tech.zhenbei.unilibs.dsl.core.repository

import tech.zhenbei.unilibs.dsl.api.domain.enums.DslPageStatus
import tech.zhenbei.unilibs.dsl.core.entity.DslPageEntity

import java.time.LocalDateTime
import java.util.Comparator
import java.util.Optional
import java.util.concurrent.atomic.AtomicLong

/**
 * 内存实现（单测/缺省装配），语义与 MyBatis 版一致。
 */
class InMemoryDslPageRepository : DslPageRepository {

    private val sequence = AtomicLong()
    private val store = LinkedHashMap<Long, DslPageEntity>()

    override fun save(entity: DslPageEntity): Long? {
        if (entity.id == null) {
            entity.id = sequence.incrementAndGet()
            // 与 DB 层 uuid 列 FieldFill.INSERT 行为对齐（测试双打得有对外标识）
            entity.uuid = java.util.UUID.randomUUID().toString()
        }
        store[entity.id!!] = entity
        return entity.id
    }

    override fun findById(id: Long?): Optional<DslPageEntity> {
        return Optional.ofNullable(if (id == null) null else store[id])
    }

    override fun findByUuid(uuid: String?): Optional<DslPageEntity> {
        if (uuid == null || uuid.isBlank()) {
            return Optional.empty()
        }
        return store.values.stream()
                .filter { page -> uuid == page.uuid }
                .findFirst()
    }

    override fun findByKey(enterpriseId: Long?, pageKey: String?): Optional<DslPageEntity> {
        return store.values.stream()
                .filter { page -> java.util.Objects.equals(page.enterpriseId, enterpriseId)
                        && pageKey!! == page.pageKey }
                .findFirst()
    }

    override fun query(enterpriseId: Long?, q: String?): List<DslPageEntity> {
        val needle = if (q == null || q.isBlank()) null else q.trim()
        return store.values.stream()
                .filter { page -> java.util.Objects.equals(page.enterpriseId, enterpriseId) }
                .filter { page -> needle == null || page.name != null && page.name!!.contains(needle) }
                // 与 MyBatis 版 orderByDesc(updatedAt).orderByDesc(id) 语义一致；实体 updatedAt 可能为 null
                .sorted(
                        Comparator.comparing(
                                { page: DslPageEntity -> page.updatedAt },
                                Comparator.nullsLast<LocalDateTime>(Comparator.reverseOrder()),
                        ).thenComparing { a, b -> b.id!!.compareTo(a.id!!) },
                )
                .toList()
    }

    override fun unpublish(id: Long?) {
        val page = if (id == null) null else store[id]
        if (page != null) {
            page.status = DslPageStatus.DRAFT
            page.publishedVersionId = null
            page.publishedAt = null
        }
    }

    override fun delete(id: Long?) {
        if (id != null) {
            store.remove(id)
        }
    }

    fun all(): List<DslPageEntity> {
        return ArrayList(store.values)
    }
}
