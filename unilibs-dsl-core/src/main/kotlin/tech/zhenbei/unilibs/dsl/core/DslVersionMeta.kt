package tech.zhenbei.unilibs.dsl.core

import java.time.Instant

/**
 * DSL 文档的不可变版本行（发布即冻结）：只增不改，回滚 = 旧内容出新版本。
 *
 * @param id 宿主存储分配的版本 id（自增或雪花，内核不假设形态）
 * @param label 发布标签（人工备注或 `rollback:<versionId>` 约定）
 * @param createdAt 冻结时刻
 * @param content 文档内容原文（JSON 由 profile 解析，内核只按字符串比较）
 */
data class DslVersionMeta(
    val id: Long,
    val label: String?,
    val createdAt: Instant,
    val content: String,
)
