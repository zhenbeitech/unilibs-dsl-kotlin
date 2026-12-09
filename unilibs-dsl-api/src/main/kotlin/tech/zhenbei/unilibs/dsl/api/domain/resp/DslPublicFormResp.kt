package tech.zhenbei.unilibs.dsl.api.domain.resp

/**
 * FSML 表单 C 端读模型：仅已发布冻结快照（Runtime 永不读草稿）。
 */
@JvmRecord
data class DslPublicFormResp(
    val formKey: String,
    val formJson: String,
    val version: Int?,
    val schemaVersion: String,
)
