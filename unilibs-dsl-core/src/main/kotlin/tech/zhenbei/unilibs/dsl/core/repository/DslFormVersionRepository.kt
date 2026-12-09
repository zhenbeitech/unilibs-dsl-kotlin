package tech.zhenbei.unilibs.dsl.core.repository

import tech.zhenbei.unilibs.dsl.core.entity.DslFormVersionEntity

import java.util.Optional

/**
 * FSML 表单版本持久化端口（不可变快照：只 insert 与读，绝不 update 历史行）。
 */
interface DslFormVersionRepository {

    /**
     * 插入版本行，生成的 id/uuid 回写实体。
     */
    fun save(entity: DslFormVersionEntity): Long?

    fun findById(id: Long?): Optional<DslFormVersionEntity>

    fun find(formId: Long?, version: Int): Optional<DslFormVersionEntity>

    /**
     * 表单全部版本，version 倒序。
     */
    fun listByFormId(formId: Long?): List<DslFormVersionEntity>

    /**
     * 下一个版本号（max+1，无历史时为 1）。
     */
    fun nextVersion(formId: Long?): Int

    fun deleteByFormId(formId: Long?)
}
