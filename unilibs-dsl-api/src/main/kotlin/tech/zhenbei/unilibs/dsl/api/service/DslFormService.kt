package tech.zhenbei.unilibs.dsl.api.service

import tech.zhenbei.unilibs.dsl.api.domain.req.DslFormCreateReq
import tech.zhenbei.unilibs.dsl.api.domain.req.DslFormDraftSaveReq
import tech.zhenbei.unilibs.dsl.api.domain.resp.DslFormResp
import tech.zhenbei.unilibs.dsl.api.domain.resp.DslFormSubmissionResp
import tech.zhenbei.unilibs.dsl.api.domain.resp.DslFormSubmissionStatsResp
import tech.zhenbei.unilibs.dsl.api.domain.resp.DslFormSummaryResp
import tech.zhenbei.unilibs.dsl.api.domain.resp.DslPublicFormResp
import tech.zhenbei.unilibs.rest.pagination.PageResult

import java.io.Writer

/**
 * FSML 表单控制台操作（FSML v1.0，见 docs/superpowers/specs/2026-09-12-form-engine-design.md）。
 * 发布 = 服务端校验草稿 → 冻结 published_json 快照 + 版本号前移；保存草稿不影响 C 端。
 */
interface DslFormService {

    fun createForm(enterpriseId: Long?, req: DslFormCreateReq): String

    fun listForms(enterpriseId: Long?, q: String?, page: Int?, size: Int?): PageResult<DslFormSummaryResp>

    fun getForm(enterpriseId: Long?, formUuid: String): DslFormResp

    /**
     * formKey 定位（宿主编排桥接用——formKey 即宿主侧业务键，如 content 素材 uuid）。
     * 不存在/跨企业返回 null（幂等注册流的判存入口）；formKey 为 null 视同未命中。
     */
    fun findFormByKey(enterpriseId: Long?, formKey: String?): DslFormResp?

    fun saveDraft(enterpriseId: Long?, formUuid: String, req: DslFormDraftSaveReq): DslFormResp

    fun publishForm(enterpriseId: Long?, formUuid: String): DslFormResp

    fun unpublishForm(enterpriseId: Long?, formUuid: String): DslFormResp

    fun deleteForm(enterpriseId: Long?, formUuid: String)

    /**
     * 提交记录（企业端查看，时间倒序）
     */
    fun listSubmissions(enterpriseId: Long?, formUuid: String, limit: Int?): List<DslFormSubmissionResp>

    /**
     * Unified REST pagination (page is 1-based; size is capped at 100).
     */
    fun listSubmissions(enterpriseId: Long?, formUuid: String, page: Int?, size: Int?): PageResult<DslFormSubmissionResp>

    /**
     * Bounded lookup for an already paged host record list; tenant and form scoped.
     */
    @JvmSuppressWildcards
    fun findSubmissions(enterpriseId: Long?, formUuid: String, submissionUuids: List<String>?): List<DslFormSubmissionResp>

    /**
     * 提交聚合统计：只统计一个不可变版本。省略版本取当前发布版，下线后取最新历史版。
     */
    fun submissionStats(enterpriseId: Long?, formUuid: String): DslFormSubmissionStatsResp

    fun submissionStats(enterpriseId: Long?, formUuid: String, version: Int?): DslFormSubmissionStatsResp

    /**
     * Historical interpretation is always resolved from its immutable version.
     */
    fun formVersion(enterpriseId: Long?, formUuid: String, version: Int): DslPublicFormResp

    /**
     * Streaming writer extension; existing String export delegates here.
     */
    fun exportSubmissionsCsv(enterpriseId: Long?, formUuid: String, writer: Writer)

    /**
     * 完整提交记录 CSV 导出（版本对应的列头/选项 + BOM；含提交时间、提交者与版本）
     */
    fun exportSubmissionsCsv(enterpriseId: Long?, formUuid: String): String
}
