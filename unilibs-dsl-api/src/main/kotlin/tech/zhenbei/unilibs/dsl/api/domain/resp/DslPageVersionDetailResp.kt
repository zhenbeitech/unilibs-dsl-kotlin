package tech.zhenbei.unilibs.dsl.api.domain.resp

import java.time.LocalDateTime

/**
 * DVML 页面版本详情：不可变发布快照本体。
 */
@JvmRecord
data class DslPageVersionDetailResp(
    val version: Int?,
    val schemaVersion: String,
    val schemaJson: String,
    val createdAt: LocalDateTime?,
)
