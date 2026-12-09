package tech.zhenbei.unilibs.dsl.core.repository

import tech.zhenbei.unilibs.dsl.core.entity.DslPageTemplateEntity

import java.time.LocalDateTime
import java.util.Comparator
import java.util.Optional
import java.util.concurrent.atomic.AtomicLong

/**
 * 内存实现（单测/缺省装配），语义与 MyBatis 版一致。
 */
class InMemoryDslPageTemplateRepository : DslPageTemplateRepository {

    private val sequence = AtomicLong()
    private val store = LinkedHashMap<Long, DslPageTemplateEntity>()

    override fun save(entity: DslPageTemplateEntity): Long? {
        if (entity.id == null) {
            entity.id = sequence.incrementAndGet()
            // 与 DB 层 uuid 列 FieldFill.INSERT 行为对齐（测试双打得有对外标识）
            entity.uuid = java.util.UUID.randomUUID().toString()
        }
        store[entity.id!!] = entity
        return entity.id
    }

    override fun findById(id: Long?): Optional<DslPageTemplateEntity> {
        return Optional.ofNullable(if (id == null) null else store[id])
    }

    override fun findByUuid(uuid: String?): Optional<DslPageTemplateEntity> {
        if (uuid == null || uuid.isBlank()) {
            return Optional.empty()
        }
        return store.values.stream()
                .filter { row -> uuid == row.uuid }
                .findFirst()
    }

    override fun query(enterpriseId: Long?, q: String?): List<DslPageTemplateEntity> {
        val needle = if (q == null || q.isBlank()) null else q.trim()
        return store.values.stream()
                .filter { row -> java.util.Objects.equals(row.enterpriseId, enterpriseId) }
                .filter { row -> needle == null || row.title != null && row.title!!.contains(needle) }
                .sorted(
                        Comparator.comparing(
                                { row: DslPageTemplateEntity -> row.updatedAt },
                                Comparator.nullsLast<LocalDateTime>(Comparator.reverseOrder()),
                        ).thenComparing { a, b -> b.id!!.compareTo(a.id!!) },
                )
                .toList()
    }

    override fun delete(id: Long?) {
        if (id != null) {
            store.remove(id)
        }
    }
}
