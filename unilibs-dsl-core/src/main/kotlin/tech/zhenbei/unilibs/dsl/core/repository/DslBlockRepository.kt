package tech.zhenbei.unilibs.dsl.core.repository

import tech.zhenbei.unilibs.dsl.core.entity.DslBlockEntity

import java.util.Optional

/**
 * DVML Block 持久化端口。
 */
interface DslBlockRepository {

    /**
     * 插入或更新（按 id 判定），生成的 id/uuid 回写实体。
     */
    fun save(entity: DslBlockEntity): Long?

    fun findById(id: Long?): Optional<DslBlockEntity>

    fun findByUuid(uuid: String?): Optional<DslBlockEntity>

    /**
     * 企业内按名称精确查找（重名守卫）。
     */
    fun findByName(enterpriseId: Long?, name: String?): Optional<DslBlockEntity>

    /**
     * 企业的 Block，updated_at 倒序；q 非空时按名称模糊匹配。
     */
    fun query(enterpriseId: Long?, q: String?): List<DslBlockEntity>

    fun delete(id: Long?)
}
