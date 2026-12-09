package tech.zhenbei.unilibs.dsl.core.entity

import java.time.LocalDateTime

/**
 * DVML 页面不可变发布快照（只增不改；回滚 = 旧内容生成新版本行）。
 */
class DslPageVersionEntity {
    var id: Long? = null
    var uuid: String? = null
    var pageId: Long? = null

    /**
     * 页内自增版本号，从 1 起
     */
    var version: Int? = null
    var schemaVersion: String? = null

    /**
     * 冻结的完整 Page JSON
     */
    var schemaJson: String? = null
    var createdBy: Long? = null
    var createdAt: LocalDateTime? = null
}
