package tech.zhenbei.unilibs.dsl.api.service

import tech.zhenbei.unilibs.dsl.api.domain.req.DslFormSubmitReq
import tech.zhenbei.unilibs.dsl.api.domain.resp.DslFormSubmissionStatsResp
import tech.zhenbei.unilibs.dsl.api.domain.resp.DslPublicFormResp

/**
 * FSML 表单 C 端公开操作：企业由 enterpriseUuid 解析（content 公开端点同款），
 * 只暴露发布冻结快照；提交按编译契约（标准 JSON Schema 语义）权威校验后落库，
 * 并留存访客身份/分享归因、发布 FormSubmitted 事件（下游线索捕获）。
 */
interface DslFormPublicService {

    fun publishedForm(enterpriseUuid: String?, formKey: String?): DslPublicFormResp

    fun publishedForm(enterpriseId: Long?, formKey: String?): DslPublicFormResp

    /**
     * 校验并保存提交；非法 400，表单未发布/不存在 404。返回提交行 uuid
     * （宿主归因薄表外键——2026-10-18 表单收敛 P2，content 素材表单桥接用）。
     */
    fun submit(enterpriseUuid: String?, formKey: String?, req: DslFormSubmitReq?): String

    /**
     * 服务端编排版提交（宿主已持企业 id，免 uuid 解析）：语义同
     * [submit]，返回提交行 uuid。
     * 仅供宿主业务编排（content 素材表单桥接）调用——公开 HTTP 面一律走 uuid 版。
     */
    fun submit(enterpriseId: Long?, formKey: String?, req: DslFormSubmitReq?): String

    /**
     * 匿名上传前置校验：企业定位 + form_key 存在且已发布；返回解析后的企业 id
     * （存储按企业路由）。表单未发布/不存在 404，企业服务缺席 503。
     */
    fun publishedFormEnterpriseId(enterpriseUuid: String?, formKey: String?): Long?

    /**
     * 公开计票/统计（投票评选等场景）：仅聚合发布快照的已提交行（按当前发布版本
     * 元素口径），只含分布/均值等聚合数，无任何提交者明细（PII 不出公开面）。
     * 未发布/不存在 404。
     */
    fun stats(enterpriseUuid: String?, formKey: String?): DslFormSubmissionStatsResp
}
