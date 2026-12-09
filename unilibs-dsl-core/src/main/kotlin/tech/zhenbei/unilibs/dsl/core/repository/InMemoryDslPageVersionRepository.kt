package tech.zhenbei.unilibs.dsl.core.repository

import tech.zhenbei.unilibs.dsl.core.entity.DslPageVersionEntity

import java.util.Optional
import java.util.concurrent.atomic.AtomicLong

/**
 * 内存实现（单测/缺省装配）。
 */
class InMemoryDslPageVersionRepository : DslPageVersionRepository {

    private val sequence = AtomicLong()
    private val store = LinkedHashMap<Long, DslPageVersionEntity>()

    override fun save(entity: DslPageVersionEntity): Long? {
        if (entity.id == null) {
            entity.id = sequence.incrementAndGet()
            // 与 DB 层 uuid 列 FieldFill.INSERT 行为对齐
            entity.uuid = java.util.UUID.randomUUID().toString()
        }
        store[entity.id!!] = entity
        return entity.id
    }

    override fun findById(id: Long?): Optional<DslPageVersionEntity> {
        return Optional.ofNullable(if (id == null) null else store[id])
    }

    override fun find(pageId: Long?, version: Int): Optional<DslPageVersionEntity> {
        return store.values.stream()
                .filter { row -> row.pageId != null && row.pageId == pageId
                        && row.version != null && row.version == version }
                .findFirst()
    }

    override fun listByPageId(pageId: Long?): List<DslPageVersionEntity> {
        return store.values.stream()
                .filter { row -> row.pageId != null && row.pageId == pageId }
                .sorted { a, b -> b.version!!.compareTo(a.version!!) }
                .toList()
    }

    override fun nextVersion(pageId: Long?): Int {
        return listByPageId(pageId).stream()
                .findFirst()
                .map { row -> row.version!! + 1 }
                .orElse(1)
    }

    override fun deleteByPageId(pageId: Long?) {
        store.values.removeIf { row -> row.pageId != null && row.pageId == pageId }
    }
}
