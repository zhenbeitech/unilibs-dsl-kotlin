package tech.zhenbei.unilibs.dsl.api.domain.resp

import java.time.LocalDateTime

/**
 * DVML 页面模板列表行（不含快照 JSON，updated_at 倒序）。
 */
@JvmRecord
data class DslTemplateSummaryResp(
    val uuid: String,
    val title: String,
    val schemaVersion: String,
    val createdAt: LocalDateTime?,
    val updatedAt: LocalDateTime?,
)
