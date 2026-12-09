package tech.zhenbei.unilibs.dsl.api.domain.req

import jakarta.validation.constraints.NotBlank

/**
 * AI 调整页面（人话 → Patch ops）。LLM 调用经 unilibs-ai AiChatClient
 * （operation=dvml.patch 路由）；引擎自有 prompt/校验，不依赖任何宿主 AI 模块。
 *
 * @param intent         用户调整意图（自然语言）
 * @param documentDigest 当前文档摘要 JSON（页面结构大纲；由 console 从 DocumentModel 生成）
 * @param materialDigest 物料摘要 JSON（可用物料 type/props 契约；由 console 从物料清单生成）
 */
@JvmRecord
data class DslAiPatchReq(
    @field:NotBlank(message = "intent 不能为空")
    val intent: String?,
    val documentDigest: String?,
    val materialDigest: String?,
)
