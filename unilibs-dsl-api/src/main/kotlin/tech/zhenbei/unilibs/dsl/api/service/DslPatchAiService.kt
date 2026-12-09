package tech.zhenbei.unilibs.dsl.api.service

import tech.zhenbei.unilibs.dsl.api.domain.req.DslAiPatchReq
import tech.zhenbei.unilibs.dsl.api.domain.resp.DslAiPatchResp

/**
 * AI 调整页面（自然语言 → Patch ops）。LLM 调用走 unilibs-ai AiChatClient
 * （operation=dvml.patch 路由到模型平台配置的模型）——引擎自有 prompt、
 * 自有校验（操作白名单 + 指针白名单），不依赖任何宿主 AI 模块：
 * 引擎拆到哪里，AI 能力跟到哪里。
 */
interface DslPatchAiService {

    fun patch(enterpriseId: Long?, req: DslAiPatchReq): DslAiPatchResp
}
