package tech.zhenbei.unilibs.dsl.api.domain.resp

import java.time.LocalDateTime

/**
 * DVML Block 读模型。blockJson 为节点子树片段（插入页面时由编辑器重生成 id）。
 */
@JvmRecord
data class DslBlockResp(
    val uuid: String,
    val name: String,
    val blockJson: String,
    val createdAt: LocalDateTime?,
    val updatedAt: LocalDateTime?,
)
