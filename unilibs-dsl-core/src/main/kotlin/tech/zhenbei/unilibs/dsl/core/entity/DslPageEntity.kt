package tech.zhenbei.unilibs.dsl.core.entity

import tech.zhenbei.unilibs.dsl.api.domain.enums.DslPageStatus

import java.time.LocalDateTime

/**
 * DVML 页面（一企业多页，(enterpriseId, pageKey) 唯一）。
 */
class DslPageEntity {
    var id: Long? = null

    /**
     * 对外不透明行标识（DB uuid 列，UUIDv7）；雪花 id 仅内部使用
     */
    var uuid: String? = null
    var enterpriseId: Long? = null

    /**
     * C 端路由键（门户首页约定 home）
     */
    var pageKey: String? = null
    var name: String? = null

    /**
     * 内容分类 uuid（content_catalogs 透传，分类语义归 content）
     */
    var catalogUuid: String? = null

    /**
     * Page DSL 协议版本，当前 1.0
     */
    var schemaVersion: String? = null

    /**
     * 编辑器工作副本（完整 Page JSON）
     */
    var draftJson: String? = null
    var status: DslPageStatus? = null

    /**
     * 发布指针 → dvml_page_versions.id；null=未发布
     */
    var publishedVersionId: Long? = null
    var publishedAt: LocalDateTime? = null
    var createdAt: LocalDateTime? = null
    var updatedAt: LocalDateTime? = null
}
