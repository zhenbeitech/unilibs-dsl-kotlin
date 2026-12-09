package tech.zhenbei.unilibs.dsl.core.repository

import tech.zhenbei.unilibs.dsl.core.entity.DslFormVersionEntity

import java.util.Optional
import java.util.concurrent.atomic.AtomicLong

/**
 * 内存实现（单测/缺省装配），语义与 MyBatis 版一致。
 */
class InMemoryDslFormVersionRepository : DslFormVersionRepository {

    private val sequence = AtomicLong()
    private val store = LinkedHashMap<Long, DslFormVersionEntity>()

    override fun save(entity: DslFormVersionEntity): Long? {
        if (entity.id == null) {
            entity.id = sequence.incrementAndGet()
            entity.uuid = java.util.UUID.randomUUID().toString()
        }
        store[entity.id!!] = entity
        return entity.id
    }

    override fun findById(id: Long?): Optional<DslFormVersionEntity> {
        return Optional.ofNullable(if (id == null) null else store[id])
    }

    override fun find(formId: Long?, version: Int): Optional<DslFormVersionEntity> {
        return store.values.stream()
                .filter { row -> java.util.Objects.equals(row.formId, formId) && row.version == version }
                .findFirst()
    }

    override fun listByFormId(formId: Long?): List<DslFormVersionEntity> {
        return store.values.stream()
                .filter { row -> java.util.Objects.equals(row.formId, formId) }
                .sorted { a, b -> b.version!!.compareTo(a.version!!) }
                .toList()
    }

    override fun nextVersion(formId: Long?): Int {
        return listByFormId(formId).stream()
                .findFirst()
                .map { row -> row.version!! + 1 }
                .orElse(1)
    }

    override fun deleteByFormId(formId: Long?) {
        store.values.removeIf { row -> java.util.Objects.equals(row.formId, formId) }
    }
}
