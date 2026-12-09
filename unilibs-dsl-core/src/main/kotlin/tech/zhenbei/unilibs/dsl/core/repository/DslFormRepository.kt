package tech.zhenbei.unilibs.dsl.core.repository

import tech.zhenbei.unilibs.dsl.core.entity.DslFormEntity

import java.util.Optional

/**
 * FSML 表单仓库端口（V1 内存实现；PG MyBatis 版随 dvml_forms 表迁移落地）。
 */
interface DslFormRepository {

    fun save(entity: DslFormEntity): Long?

    fun findById(id: Long?): Optional<DslFormEntity>

    fun findByUuid(uuid: String?): Optional<DslFormEntity>

    fun findByKey(enterpriseId: Long?, formKey: String?): Optional<DslFormEntity>

    fun query(enterpriseId: Long?, q: String?): List<DslFormEntity>

    fun delete(id: Long?)
}
