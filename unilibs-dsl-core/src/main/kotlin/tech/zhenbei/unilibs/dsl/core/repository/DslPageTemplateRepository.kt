package tech.zhenbei.unilibs.dsl.core.repository

import tech.zhenbei.unilibs.dsl.core.entity.DslPageTemplateEntity

import java.util.Optional

/**
 * DVML 页面模板持久化端口。
 */
interface DslPageTemplateRepository {

    /**
     * 插入模板行，生成的 id/uuid 回写实体。
     */
    fun save(entity: DslPageTemplateEntity): Long?

    fun findById(id: Long?): Optional<DslPageTemplateEntity>

    fun findByUuid(uuid: String?): Optional<DslPageTemplateEntity>

    /**
     * 企业的模板，updated_at 倒序；q 非空时按标题模糊匹配。
     */
    fun query(enterpriseId: Long?, q: String?): List<DslPageTemplateEntity>

    fun delete(id: Long?)
}
