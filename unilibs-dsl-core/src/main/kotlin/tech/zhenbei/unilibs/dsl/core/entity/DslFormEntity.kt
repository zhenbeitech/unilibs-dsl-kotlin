package tech.zhenbei.unilibs.dsl.core.entity

import tech.zhenbei.unilibs.dsl.api.domain.enums.DslFormStatus

import java.time.LocalDateTime

/**
 * FSML 表单（一企业多表单，(enterpriseId, formKey) 唯一）。
 * 发布语义与页面引擎同款：published_version_id 指向 dvml_form_versions 不可变快照行。
 */
class DslFormEntity {
    var id: Long? = null

    /**
     * 对外不透明行标识
     */
    var uuid: String? = null
    var enterpriseId: Long? = null

    /**
     * C 端路由键
     */
    var formKey: String? = null
    var name: String? = null

    /**
     * 内容分类 uuid（content_catalogs 透传，分类语义归 content）
     */
    var catalogUuid: String? = null

    /**
     * FSML 协议版本，当前 1.0
     */
    var schemaVersion: String? = null

    /**
     * 编辑器工作副本（完整 FSML JSON）
     */
    var draftJson: String? = null

    /**
     * 发布指针 → dvml_form_versions.id；null=未发布
     */
    var publishedVersionId: Long? = null
    var status: DslFormStatus? = null
    var publishedAt: LocalDateTime? = null
    var createdAt: LocalDateTime? = null
    var updatedAt: LocalDateTime? = null
}
