package tech.zhenbei.unilibs.dsl.api.domain.resp

import java.time.LocalDateTime

/**
 * DVML 页面完整读模型（控制台编辑器用）。发布快照本体经版本接口读取，
 * 此处只给指针信息。
 *
 * @param uuid             对外不透明行标识（DB uuid 列，UUIDv7）；雪花 id 仅内部使用
 * @param catalogUuid      内容分类 uuid（content_catalogs 透传，可空）
 * @param schemaVersion    Page DSL 协议版本，当前 1.0
 * @param status           小写 code：draft | published | archived
 * @param publishedVersion 当前发布版本号；未发布为 null
 */
@JvmRecord
data class DslPageResp(
    val uuid: String,
    val pageKey: String,
    val name: String,
    val catalogUuid: String?,
    val schemaVersion: String,
    val status: String?,
    val publishedVersion: Int?,
    val draftJson: String,
    val publishedAt: LocalDateTime?,
    val createdAt: LocalDateTime?,
    val updatedAt: LocalDateTime?,
)
