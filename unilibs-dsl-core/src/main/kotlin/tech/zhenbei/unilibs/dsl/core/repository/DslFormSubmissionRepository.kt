package tech.zhenbei.unilibs.dsl.core.repository

import tech.zhenbei.unilibs.dsl.core.entity.DslFormSubmissionEntity

/**
 * FSML 提交记录仓库端口（V1 内存实现）。
 */
interface DslFormSubmissionRepository {

    fun save(entity: DslFormSubmissionEntity): Long?

    /**
     * formId 下提交记录，submittedAt 倒序，limit 截断
     */
    fun listByForm(enterpriseId: Long?, formId: Long?, limit: Int): List<DslFormSubmissionEntity>

    /**
     * One offset page, ordered by submission id descending. Implementations should push
     * the offset and limit into the persistence query instead of loading earlier pages.
     */
    fun pageByForm(enterpriseId: Long?, formId: Long?, offset: Long, limit: Int): List<DslFormSubmissionEntity>

    fun findByUuids(enterpriseId: Long?, formId: Long?, submissionUuids: List<String>?): List<DslFormSubmissionEntity>

    /**
     * Stable high-water mark for a complete read; concurrent inserts after this boundary are excluded.
     */
    fun lastIdByForm(enterpriseId: Long?, formId: Long?): Long

    /**
     * Ascending keyset scan, (afterId, throughId], optionally restricted to one immutable version.
     */
    fun scanByForm(enterpriseId: Long?, formId: Long?, version: Int?,
                   afterId: Long, throughId: Long, size: Int): List<DslFormSubmissionEntity>

    fun countByForm(enterpriseId: Long?, formId: Long?): Long
}
