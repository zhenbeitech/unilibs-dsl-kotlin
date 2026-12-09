package tech.zhenbei.unilibs.dsl.api.domain.resp

import java.time.LocalDateTime

/**
 * DVML 页面模板完整读模型（模板库预览用，含快照的完整 Page JSON）。
 */
@JvmRecord
data class DslTemplateResp(
    val uuid: String,
    val title: String,
    val schemaVersion: String,
    val pageJson: String,
    val createdAt: LocalDateTime?,
    val updatedAt: LocalDateTime?,
)
