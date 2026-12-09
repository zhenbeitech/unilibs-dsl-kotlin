package tech.zhenbei.unilibs.dsl.api.domain.enums

/**
 * DVML 页面状态（小写 code 存列）。archived 为下线预留态，V1 不写。
 * 与 diy 不同：发布语义落在 published_version_id 指针 + 不可变版本行上。
 */
enum class DslPageStatus {
    DRAFT,
    PUBLISHED,
    ARCHIVED
}
