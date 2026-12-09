package tech.zhenbei.unilibs.dsl.api.service

import tech.zhenbei.unilibs.dsl.api.domain.req.DslPageCreateReq
import tech.zhenbei.unilibs.dsl.api.domain.req.DslPageDraftSaveReq
import tech.zhenbei.unilibs.dsl.api.domain.resp.DslPageResp
import tech.zhenbei.unilibs.dsl.api.domain.resp.DslPageSummaryResp
import tech.zhenbei.unilibs.rest.pagination.PageResult

/**
 * DVML 页面控制台操作。发布 = 服务端校验草稿 → 冻结进不可变版本行 →
 * 指针前移（原方案 §40）；保存草稿永不影响 C 端。
 */
interface DslPageService {

    /**
     * 新建页面（初始空页草稿），返回 uuid
     */
    fun createPage(enterpriseId: Long?, req: DslPageCreateReq): String

    fun listPages(enterpriseId: Long?, q: String?, page: Int?, size: Int?): PageResult<DslPageSummaryResp>

    fun getPage(enterpriseId: Long?, pageUuid: String): DslPageResp

    /**
     * 保存草稿（可同步改名）；服务端结构校验，非法 400
     */
    fun saveDraft(enterpriseId: Long?, pageUuid: String, req: DslPageDraftSaveReq): DslPageResp

    /**
     * 发布：校验 → 冻结新版本 → published_version_id 指向它
     */
    fun publishPage(enterpriseId: Long?, pageUuid: String): DslPageResp

    /**
     * 下线：指针置 null，状态回 draft；历史版本保留
     */
    fun unpublishPage(enterpriseId: Long?, pageUuid: String): DslPageResp

    /**
     * 删除页面及其全部版本
     */
    fun deletePage(enterpriseId: Long?, pageUuid: String)

    /**
     * pageKey 是否存在（不限发布状态；业务域按此做「先配后发」式引用校验）
     */
    fun existsByPageKey(enterpriseId: Long?, pageKey: String): Boolean
}
