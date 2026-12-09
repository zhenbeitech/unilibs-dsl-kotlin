package tech.zhenbei.unilibs.dsl.core.repository

import tech.zhenbei.unilibs.dsl.core.entity.DslFormSubmissionEntity

import java.util.concurrent.atomic.AtomicLong

/**
 * 内存实现（单测/缺省装配）。
 */
class InMemoryDslFormSubmissionRepository : DslFormSubmissionRepository {

    private val sequence = AtomicLong()
    private val store = LinkedHashMap<Long, DslFormSubmissionEntity>()

    override fun save(entity: DslFormSubmissionEntity): Long? {
        if (entity.id == null) {
            entity.id = sequence.incrementAndGet()
            entity.uuid = java.util.UUID.randomUUID().toString()
        }
        store[entity.id!!] = entity
        return entity.id
    }

    override fun listByForm(enterpriseId: Long?, formId: Long?, limit: Int): List<DslFormSubmissionEntity> {
        return store.values.stream()
                .filter { submission -> java.util.Objects.equals(submission.enterpriseId, enterpriseId)
                        && java.util.Objects.equals(submission.formId, formId) }
                .sorted { a, b -> b.id!!.compareTo(a.id!!) }
                .limit(Math.max(1, limit).toLong())
                .toList()
    }

    override fun pageByForm(enterpriseId: Long?, formId: Long?, offset: Long, limit: Int): List<DslFormSubmissionEntity> {
        if (offset < 0 || limit <= 0) return listOf()
        return store.values.stream()
                .filter { submission -> java.util.Objects.equals(submission.enterpriseId, enterpriseId)
                        && java.util.Objects.equals(submission.formId, formId) }
                .sorted { a, b -> b.id!!.compareTo(a.id!!) }
                .skip(offset)
                .limit(limit.toLong())
                .toList()
    }

    override fun findByUuids(enterpriseId: Long?, formId: Long?, submissionUuids: List<String>?): List<DslFormSubmissionEntity> {
        return store.values.stream().filter { row -> java.util.Objects.equals(row.enterpriseId, enterpriseId)
                && java.util.Objects.equals(row.formId, formId) && submissionUuids!!.contains(row.uuid) }.toList()
    }

    override fun lastIdByForm(enterpriseId: Long?, formId: Long?): Long {
        return store.values.stream().filter { row -> java.util.Objects.equals(row.enterpriseId, enterpriseId)
                && java.util.Objects.equals(row.formId, formId) }
                .mapToLong { obj -> obj.id!! }
                .max().orElse(0L)
    }

    override fun scanByForm(enterpriseId: Long?, formId: Long?, version: Int?,
                            afterId: Long, throughId: Long, size: Int): List<DslFormSubmissionEntity> {
        return store.values.stream().filter { row -> java.util.Objects.equals(row.enterpriseId, enterpriseId)
                && java.util.Objects.equals(row.formId, formId) && (version == null || java.util.Objects.equals(row.version, version))
                && row.id!! > afterId && row.id!! <= throughId }
                .sorted { a, b -> a.id!!.compareTo(b.id!!) }
                .limit(Math.max(1, size).toLong()).toList()
    }

    override fun countByForm(enterpriseId: Long?, formId: Long?): Long {
        return store.values.stream()
                .filter { submission -> java.util.Objects.equals(submission.enterpriseId, enterpriseId)
                        && java.util.Objects.equals(submission.formId, formId) }
                .count()
    }
}
