package tech.zhenbei.unilibs.dsl.api.domain.resp

import java.time.LocalDateTime

/**
 * DVML 页面列表行（updated_at 倒序）。draftDirty = 已发布后草稿又被改过
 * （草稿 JSON 与发布快照不一致），控制台据此展示「待更新」徽标。
 *
 * @param catalogUuid 内容分类 uuid（content_catalogs 透传，可空）
 */
@JvmRecord
data class DslPageSummaryResp(
    val uuid: String,
    val pageKey: String,
    val name: String,
    val catalogUuid: String?,
    val status: String?,
    val publishedVersion: Int?,
    val draftDirty: Boolean,
    val updatedAt: LocalDateTime?,
)
