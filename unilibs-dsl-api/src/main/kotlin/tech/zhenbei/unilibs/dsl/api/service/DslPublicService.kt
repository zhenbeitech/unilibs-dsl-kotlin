package tech.zhenbei.unilibs.dsl.api.service

import tech.zhenbei.unilibs.dsl.api.domain.resp.DslPublicPageResp

/**
 * DVML 页面 C 端公开读取（匿名；企业由 enterpriseUuid 解析，content feed 同款）。
 * 仅暴露已发布版本；未发布/跨企业/不存在一律 404 语义。
 */
interface DslPublicService {

    fun publishedPage(enterpriseUuid: String?, pageKey: String?): DslPublicPageResp
}
