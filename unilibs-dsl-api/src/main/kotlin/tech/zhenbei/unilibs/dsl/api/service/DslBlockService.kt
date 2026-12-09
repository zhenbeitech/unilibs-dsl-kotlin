package tech.zhenbei.unilibs.dsl.api.service

import tech.zhenbei.unilibs.dsl.api.domain.req.DslBlockCreateReq
import tech.zhenbei.unilibs.dsl.api.domain.req.DslBlockUpdateReq
import tech.zhenbei.unilibs.dsl.api.domain.resp.DslBlockResp
import tech.zhenbei.unilibs.rest.pagination.PageResult

/**
 * DVML Block（Component/Block/Template 粒度划分的中间层，原方案 §31）：
 * 多节点的企业内可复用组合。Template（完整页面）由复制/导入导出覆盖，不设表。
 */
interface DslBlockService {

    fun createBlock(enterpriseId: Long?, req: DslBlockCreateReq): String

    /**
     * 企业的 Block，updated_at 倒序；q 非空时按名称模糊匹配
     */
    fun listBlocks(enterpriseId: Long?, q: String?, page: Int?, size: Int?): PageResult<DslBlockResp>

    fun getBlock(enterpriseId: Long?, blockUuid: String): DslBlockResp

    fun updateBlock(enterpriseId: Long?, blockUuid: String, req: DslBlockUpdateReq): DslBlockResp

    fun deleteBlock(enterpriseId: Long?, blockUuid: String)

    fun listAll(enterpriseId: Long?): List<DslBlockResp>
}
