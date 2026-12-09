package tech.zhenbei.unilibs.dsl.core.repository

import tech.zhenbei.unilibs.dsl.core.entity.DslFormEntity

import java.util.Optional
import java.util.concurrent.atomic.AtomicLong

/**
 * 内存实现（单测/缺省装配），语义与未来 MyBatis 版一致。
 */
class InMemoryDslFormRepository : DslFormRepository {

    private val sequence = AtomicLong()
    private val store = LinkedHashMap<Long, DslFormEntity>()

    override fun save(entity: DslFormEntity): Long? {
        if (entity.id == null) {
            entity.id = sequence.incrementAndGet()
            entity.uuid = java.util.UUID.randomUUID().toString()
        }
        store[entity.id!!] = entity
        return entity.id
    }

    override fun findById(id: Long?): Optional<DslFormEntity> {
        return Optional.ofNullable(if (id == null) null else store[id])
    }

    override fun findByUuid(uuid: String?): Optional<DslFormEntity> {
        if (uuid == null || uuid.isBlank()) {
            return Optional.empty()
        }
        return store.values.stream()
                .filter { form -> uuid == form.uuid }
                .findFirst()
    }

    override fun findByKey(enterpriseId: Long?, formKey: String?): Optional<DslFormEntity> {
        return store.values.stream()
                .filter { form -> java.util.Objects.equals(form.enterpriseId, enterpriseId)
                        && formKey!! == form.formKey }
                .findFirst()
    }

    override fun query(enterpriseId: Long?, q: String?): List<DslFormEntity> {
        val needle = if (q == null || q.isBlank()) null else q.trim()
        return store.values.stream()
                .filter { form -> java.util.Objects.equals(form.enterpriseId, enterpriseId) }
                .filter { form -> needle == null || form.name != null && form.name!!.contains(needle) }
                .sorted { a, b -> b.id!!.compareTo(a.id!!) }
                .toList()
    }

    override fun delete(id: Long?) {
        if (id != null) {
            store.remove(id)
        }
    }
}
