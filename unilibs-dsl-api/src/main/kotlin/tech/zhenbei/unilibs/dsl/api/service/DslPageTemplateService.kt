package tech.zhenbei.unilibs.dsl.api.service

import tech.zhenbei.unilibs.dsl.api.domain.req.DslTemplateApplyReq
import tech.zhenbei.unilibs.dsl.api.domain.req.DslTemplateCreateReq
import tech.zhenbei.unilibs.dsl.api.domain.resp.DslPageResp
import tech.zhenbei.unilibs.dsl.api.domain.resp.DslTemplateResp
import tech.zhenbei.unilibs.dsl.api.domain.resp.DslTemplateSummaryResp
import tech.zhenbei.unilibs.rest.pagination.PageResult

/**
 * DVML 页面模板：企业自存页面快照，可预览、以之为底新建页面（借鉴原 diy 模板库）。
 * 模板是独立快照——源页面后续修改/删除不影响模板，反之亦然。
 */
interface DslPageTemplateService {

    /**
     * 把页面当前草稿快照为模板（草稿先过协议校验）
     */
    fun createTemplate(enterpriseId: Long?, req: DslTemplateCreateReq): DslTemplateResp

    /**
     * 模板列表（q 模糊匹配标题，updated_at 倒序）
     */
    fun listTemplates(enterpriseId: Long?, q: String?, page: Int?, size: Int?): PageResult<DslTemplateSummaryResp>

    /**
     * 模板详情（含快照 JSON，预览用）
     */
    fun getTemplate(enterpriseId: Long?, templateUuid: String): DslTemplateResp

    fun deleteTemplate(enterpriseId: Long?, templateUuid: String)

    /**
     * 从模板新建页面：pageKey 企业内唯一，模板 JSON 成为新页草稿，返回新页面读模型
     */
    fun applyTemplate(enterpriseId: Long?, templateUuid: String, req: DslTemplateApplyReq): DslPageResp
}
