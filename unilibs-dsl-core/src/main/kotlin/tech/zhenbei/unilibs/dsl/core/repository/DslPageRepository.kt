package tech.zhenbei.unilibs.dsl.core.repository

import tech.zhenbei.unilibs.dsl.core.entity.DslPageEntity

import java.util.Optional

/**
 * DVML 页面持久化端口。
 */
interface DslPageRepository {

    /**
     * 插入或更新（按 id 判定），生成的 id/uuid 回写实体。
     */
    fun save(entity: DslPageEntity): Long?

    fun findById(id: Long?): Optional<DslPageEntity>

    fun findByUuid(uuid: String?): Optional<DslPageEntity>

    /**
     * 企业内按 pageKey 精确查找（C 端运行时入口）。
     */
    fun findByKey(enterpriseId: Long?, pageKey: String?): Optional<DslPageEntity>

    /**
     * 企业的页面，updated_at 倒序；q 非空时按名称模糊匹配。
     */
    fun query(enterpriseId: Long?, q: String?): List<DslPageEntity>

    /**
     * 下线：status→draft 并清空发布指针与发布时间。
     * 必须独立于 save：save 走选择性更新（null 字段不落列），清空指针列只能由显式 UPDATE 完成。
     */
    fun unpublish(id: Long?)

    fun delete(id: Long?)
}
