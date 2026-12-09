package tech.zhenbei.unilibs.dsl.core.entity

import java.time.LocalDateTime

/**
 * DVML 页面模板（企业内自存的页面快照，与源页面解耦）。
 */
class DslPageTemplateEntity {
    var id: Long? = null

    /**
     * 对外不透明行标识（DB uuid 列）
     */
    var uuid: String? = null
    var enterpriseId: Long? = null
    var title: String? = null

    /**
     * 快照时的 Page DSL 协议版本
     */
    var schemaVersion: String? = null

    /**
     * 快照的完整 Page JSON
     */
    var schemaJson: String? = null
    var createdBy: Long? = null
    var createdAt: LocalDateTime? = null
    var updatedAt: LocalDateTime? = null
}
