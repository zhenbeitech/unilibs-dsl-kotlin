package tech.zhenbei.unilibs.dsl.core.support

import tech.zhenbei.unilibs.dsl.core.entity.DslFormSubmissionEntity
import tech.zhenbei.unilibs.dsl.core.repository.DslFormSubmissionRepository

import java.util.function.Consumer

/**
 * Complete, bounded database reads; no implicit statistics/export row ceiling.
 */
object DslFormSubmissionReader {

    @JvmStatic
    fun forEach(repository: DslFormSubmissionRepository, tenant: Long?, form: Long?, version: Int?,
                consumer: Consumer<List<DslFormSubmissionEntity>>) {
        forEach(repository, tenant, form, version, repository.lastIdByForm(tenant, form), consumer)
    }

    @JvmStatic
    fun forEach(repository: DslFormSubmissionRepository, tenant: Long?, form: Long?, version: Int?,
                through: Long, consumer: Consumer<List<DslFormSubmissionEntity>>) {
        var after = 0L
        while (after < through) {
            val batch = repository.scanByForm(tenant, form, version, after, through, 500)
            if (batch.isEmpty()) break
            val next = batch.last().id!!
            if (next <= after || next > through || batch.size > 500)
                throw IllegalStateException("Invalid FSML submission cursor")
            consumer.accept(batch)
            after = next
        }
    }

    @JvmStatic
    fun read(repository: DslFormSubmissionRepository, tenant: Long?, form: Long?, version: Int?): List<DslFormSubmissionEntity> {
        val rows = ArrayList<DslFormSubmissionEntity>()
        forEach(repository, tenant, form, version) { batch: List<DslFormSubmissionEntity> -> rows.addAll(batch) }
        return rows
    }
}
