package tech.zhenbei.unilibs.dsl.api.domain.resp

/**
 * DVML 页面 C 端读模型：仅已发布版本（原方案 §56：Runtime 永不读草稿）。
 */
@JvmRecord
data class DslPublicPageResp(
    val pageKey: String,
    val pageJson: String,
    val version: Int?,
    val schemaVersion: String,
)
