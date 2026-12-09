package tech.zhenbei.unilibs.dsl.api.domain.resp

import java.time.LocalDateTime

/**
 * FSML 表单完整读模型（控制台编辑器用）。发布快照经公开接口按 formKey 读取。
 *
 * @param catalogUuid 内容分类 uuid（content_catalogs 透传，可空）
 */
@JvmRecord
data class DslFormResp(
    val uuid: String,
    val formKey: String,
    val name: String,
    val catalogUuid: String?,
    val schemaVersion: String,
    val status: String,
    val publishedVersion: Int?,
    val draftJson: String,
    val publishedAt: LocalDateTime?,
    val createdAt: LocalDateTime?,
    val updatedAt: LocalDateTime?,
)
