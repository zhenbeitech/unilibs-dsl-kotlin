package tech.zhenbei.unilibs.dsl.core.entity

import java.time.LocalDateTime

/**
 * FSML 表单提交记录。answersJson 为原始答案 JSON（元素 id 为键，经编译契约校验后落库）；version 记录提交命中的发布版本。
 */
class DslFormSubmissionEntity {
    var id: Long? = null
    var uuid: String? = null
    var enterpriseId: Long? = null
    var formId: Long? = null

    /**
     * 冗余快照：formKey（表单删除后记录仍可追溯）
     */
    var formKey: String? = null

    /**
     * 提交命中的发布版本号
     */
    var version: Int? = null
    var answersJson: String? = null

    /**
     * Optional submitting actor reference, resolved by the host.
     */
    var submitterRef: String? = null

    /**
     * Opaque host context; no product fields in the storage contract.
     */
    var context: Map<String, String> = java.util.Map.of()
    var submittedAt: LocalDateTime? = null
}
