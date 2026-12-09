package tech.zhenbei.unilibs.dsl.core.repository

import tech.zhenbei.unilibs.dsl.core.entity.DslBlockEntity

import java.util.Optional
import java.util.concurrent.atomic.AtomicLong

/**
 * 内存实现（单测/缺省装配），语义与 MyBatis 版一致。
 */
class InMemoryDslBlockRepository : DslBlockRepository {

    private val sequence = AtomicLong()
    private val store = LinkedHashMap<Long, DslBlockEntity>()

    override fun save(entity: DslBlockEntity): Long? {
        if (entity.id == null) {
            entity.id = sequence.incrementAndGet()
            // 与 DB 层 uuid 列 FieldFill.INSERT 行为对齐（测试双打得有对外标识）
            entity.uuid = java.util.UUID.randomUUID().toString()
        }
        store[entity.id!!] = entity
        return entity.id
    }

    override fun findById(id: Long?): Optional<DslBlockEntity> {
        return Optional.ofNullable(if (id == null) null else store[id])
    }

    override fun findByUuid(uuid: String?): Optional<DslBlockEntity> {
        if (uuid == null || uuid.isBlank()) {
            return Optional.empty()
        }
        return store.values.stream()
                .filter { block -> uuid == block.uuid }
                .findFirst()
    }

    override fun findByName(enterpriseId: Long?, name: String?): Optional<DslBlockEntity> {
        return store.values.stream()
                .filter { block -> java.util.Objects.equals(block.enterpriseId, enterpriseId)
                        && name!! == block.name }
                .findFirst()
    }

    override fun query(enterpriseId: Long?, q: String?): List<DslBlockEntity> {
        val needle = if (q == null || q.isBlank()) null else q.trim()
        return store.values.stream()
                .filter { block -> java.util.Objects.equals(block.enterpriseId, enterpriseId) }
                .filter { block -> needle == null || block.name != null && block.name!!.contains(needle) }
                .sorted { a, b -> b.id!!.compareTo(a.id!!) }
                .toList()
    }

    override fun delete(id: Long?) {
        if (id != null) {
            store.remove(id)
        }
    }
}
