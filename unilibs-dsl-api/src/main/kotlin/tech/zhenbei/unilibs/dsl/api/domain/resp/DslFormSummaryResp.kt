package tech.zhenbei.unilibs.dsl.api.domain.resp

import java.time.LocalDateTime

/**
 * FSML 表单列表项（不含表单 JSON）。draftDirty 用于列表「待更新」徽标。
 *
 * @param catalogUuid 内容分类 uuid（content_catalogs 透传，可空）
 */
@JvmRecord
data class DslFormSummaryResp(
    val uuid: String,
    val formKey: String,
    val name: String,
    val catalogUuid: String?,
    val status: String,
    val publishedVersion: Int?,
    val draftDirty: Boolean,
    val updatedAt: LocalDateTime?,
)
