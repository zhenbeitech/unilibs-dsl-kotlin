package tech.zhenbei.unilibs.dsl.core.entity

import java.time.LocalDateTime

/**
 * FSML 表单不可变发布快照（只增不改；回滚 = 旧内容生成新版本行）。
 */
class DslFormVersionEntity {
    var id: Long? = null
    var uuid: String? = null
    var formId: Long? = null

    /**
     * 表单内自增版本号，从 1 起
     */
    var version: Int? = null
    var schemaVersion: String? = null

    /**
     * 冻结的完整 FSML JSON
     */
    var formJson: String? = null
    var createdBy: Long? = null
    var createdAt: LocalDateTime? = null
}
