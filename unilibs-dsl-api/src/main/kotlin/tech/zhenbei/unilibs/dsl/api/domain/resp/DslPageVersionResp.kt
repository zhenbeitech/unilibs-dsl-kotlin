package tech.zhenbei.unilibs.dsl.api.domain.resp

import java.time.LocalDateTime

/**
 * DVML 页面版本行（不含快照本体，最新在前）。
 *
 * @param uuid 版本行 uuid（DB uuid 列）
 */
@JvmRecord
data class DslPageVersionResp(
    val uuid: String,
    val version: Int?,
    val schemaVersion: String,
    val createdAt: LocalDateTime?,
)
