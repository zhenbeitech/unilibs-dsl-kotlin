package tech.zhenbei.unilibs.dsl.api.service

import tech.zhenbei.unilibs.dsl.api.domain.req.DslPagePatchReq
import tech.zhenbei.unilibs.dsl.api.domain.resp.DslPageResp
import tech.zhenbei.unilibs.dsl.api.domain.resp.DslPatchResultResp

/**
 * AI Patch 通道（原方案 §42-45）：AI 只走 Patch 修改草稿，四操作白名单 +
 * 指针限定；应用前后都过服务端权威校验。dryRun 只校验不落库。
 */
interface DslPagePatchService {

    /**
     * 应用失败返回 applied=false + errors；成功且非 dryRun 时保存草稿并回页面对象
     */
    fun patchDraft(enterpriseId: Long?, pageUuid: String, req: DslPagePatchReq?): PatchOutcome

    /**
     * applied=true 且非 dryRun 时携带 page
     */
    @JvmRecord
    data class PatchOutcome(val result: DslPatchResultResp, val page: DslPageResp?)
}
