package tech.zhenbei.unilibs.dsl.api.service

import tech.zhenbei.unilibs.dsl.api.domain.req.DslPageVersionRollbackReq
import tech.zhenbei.unilibs.dsl.api.domain.resp.DslPageResp
import tech.zhenbei.unilibs.dsl.api.domain.resp.DslPageVersionDetailResp
import tech.zhenbei.unilibs.dsl.api.domain.resp.DslPageVersionResp
import tech.zhenbei.unilibs.rest.pagination.PageResult

/**
 * DVML 页面版本：不可变快照的读取与指针式回滚（原方案 §41/§78）。
 */
interface DslPageVersionService {

    /**
     * 版本列表，最新在前
     */
    fun listVersions(enterpriseId: Long?, pageUuid: String, page: Int?, size: Int?): PageResult<DslPageVersionResp>

    /**
     * 版本详情（含快照本体）；版本不存在 404 语义
     */
    fun getVersion(enterpriseId: Long?, pageUuid: String, version: Int): DslPageVersionDetailResp

    /**
     * 回滚 = 该版本内容重新发布为「新版本」，指针前移
     */
    fun rollback(enterpriseId: Long?, pageUuid: String, req: DslPageVersionRollbackReq?): DslPageResp
}
