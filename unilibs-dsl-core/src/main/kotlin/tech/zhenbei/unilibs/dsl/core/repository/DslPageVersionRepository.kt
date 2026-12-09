package tech.zhenbei.unilibs.dsl.core.repository

import tech.zhenbei.unilibs.dsl.core.entity.DslPageVersionEntity

import java.util.Optional

/**
 * DVML 页面版本持久化端口（不可变快照：只 insert 与读，绝不 update 历史行）。
 */
interface DslPageVersionRepository {

    /**
     * 插入版本行，生成的 id/uuid 回写实体。
     */
    fun save(entity: DslPageVersionEntity): Long?

    fun findById(id: Long?): Optional<DslPageVersionEntity>

    fun find(pageId: Long?, version: Int): Optional<DslPageVersionEntity>

    /**
     * 页面全部版本，version 倒序。
     */
    fun listByPageId(pageId: Long?): List<DslPageVersionEntity>

    /**
     * 下一个版本号（max+1，无历史时为 1）。
     */
    fun nextVersion(pageId: Long?): Int

    fun deleteByPageId(pageId: Long?)
}
