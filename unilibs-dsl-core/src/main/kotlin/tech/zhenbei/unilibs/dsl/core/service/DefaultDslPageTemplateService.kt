package tech.zhenbei.unilibs.dsl.core.service

import tech.zhenbei.unilibs.rest.problem.ProblemException
import tech.zhenbei.unilibs.dsl.api.domain.req.DslPageCreateReq
import tech.zhenbei.unilibs.dsl.api.domain.req.DslPageDraftSaveReq
import tech.zhenbei.unilibs.dsl.api.domain.req.DslTemplateApplyReq
import tech.zhenbei.unilibs.dsl.api.domain.req.DslTemplateCreateReq
import tech.zhenbei.unilibs.dsl.api.domain.resp.DslPageResp
import tech.zhenbei.unilibs.dsl.api.domain.resp.DslTemplateResp
import tech.zhenbei.unilibs.dsl.api.domain.resp.DslTemplateSummaryResp
import tech.zhenbei.unilibs.dsl.api.service.DslPageService
import tech.zhenbei.unilibs.dsl.api.service.DslPageTemplateService
import tech.zhenbei.unilibs.dsl.api.service.DslPageValidator
import tech.zhenbei.unilibs.dsl.api.support.DslExceptions
import tech.zhenbei.unilibs.dsl.core.entity.DslPageTemplateEntity
import tech.zhenbei.unilibs.dsl.core.repository.DslPageTemplateRepository
import tech.zhenbei.unilibs.dsl.core.service.convert.DslPageViews
import tech.zhenbei.unilibs.dsl.core.support.DslPages
import tech.zhenbei.unilibs.rest.pagination.PageResult

import org.springframework.transaction.annotation.Transactional

import java.util.NoSuchElementException
import java.util.Objects

/**
 * DVML 页面模板：页面草稿快照的存/查/删/以模板新建（借鉴原 diy 模板库）。
 * 模板 JSON 在创建时过协议校验，apply 复用页面服务的建页+存草稿不变量
 * （pageKey 唯一、服务端强制再校验）。
 */
open class DefaultDslPageTemplateService(
    private val repository: DslPageTemplateRepository,
    private val pageService: DslPageService,
    private val pageValidator: DslPageValidator,
) : DslPageTemplateService {

    constructor(repository: DslPageTemplateRepository, pageService: DslPageService)
            : this(repository, pageService, DefaultDslPageValidator())

    override fun createTemplate(enterpriseId: Long?, req: DslTemplateCreateReq): DslTemplateResp {
        if (req.pageUuid == null || req.pageUuid!!.isBlank()) {
            throw badRequest("pageUuid 不能为空")
        }
        val title = requireTitle(req.title)
        val source = pageService.getPage(requireEnterpriseId(enterpriseId), req.pageUuid!!.trim())
        // 快照必须过当前协议校验：模板是未来的草稿，不能把坏 JSON 存进库
        pageValidator.validate(source.draftJson)
        val template = DslPageTemplateEntity()
        template.enterpriseId = requireEnterpriseId(enterpriseId)
        template.title = title
        template.schemaVersion = source.schemaVersion
        template.schemaJson = source.draftJson
        repository.save(template)
        return DslPageViews.toTemplateResp(template)
    }

    override fun listTemplates(enterpriseId: Long?, q: String?, page: Int?, size: Int?): PageResult<DslTemplateSummaryResp> {
        val rows = repository.query(requireEnterpriseId(enterpriseId), q).stream()
                .map { obj: DslPageTemplateEntity -> DslPageViews.toTemplateSummary(obj) }
                .toList()
        return DslPages.slice(rows, page, size)
    }

    override fun getTemplate(enterpriseId: Long?, templateUuid: String): DslTemplateResp {
        return DslPageViews.toTemplateResp(requireTemplate(enterpriseId, templateUuid))
    }

    override fun deleteTemplate(enterpriseId: Long?, templateUuid: String) {
        val template = requireTemplate(enterpriseId, templateUuid)
        repository.delete(template.id)
    }

    @Transactional
    override fun applyTemplate(enterpriseId: Long?, templateUuid: String, req: DslTemplateApplyReq): DslPageResp {
        val template = requireTemplate(enterpriseId, templateUuid)
        if (req.pageKey == null || req.pageKey!!.isBlank()) {
            throw badRequest("pageKey 不能为空")
        }
        val name = if (req.name == null || req.name!!.isBlank()) template.title!! else req.name!!.trim()
        // 复用页面服务不变量：pageKey 唯一守卫 + 默认空页；草稿再被模板快照覆盖（服务端强制再校验）
        val pageUuid = pageService.createPage(requireEnterpriseId(enterpriseId),
                DslPageCreateReq(req.pageKey!!.trim(), name, null))
        return pageService.saveDraft(enterpriseId, pageUuid,
                DslPageDraftSaveReq(template.schemaJson, null))
    }

    private fun requireTemplate(enterpriseId: Long?, templateUuid: String): DslPageTemplateEntity {
        val template = repository.findByUuid(templateUuid)
                .orElseThrow { NoSuchElementException("DVML template not found: $templateUuid") }
        if (!Objects.equals(template.enterpriseId, enterpriseId)) {
            throw NoSuchElementException("DVML template not found: $templateUuid")
        }
        return template
    }

    companion object {
        private const val MAX_TITLE = 64

        private fun requireTitle(title: String?): String {
            if (title == null || title.isBlank()) {
                throw badRequest("模板名称不能为空")
            }
            val trimmed = title.trim()
            if (trimmed.length > MAX_TITLE) {
                throw badRequest("模板名称最长 " + MAX_TITLE + " 字")
            }
            return trimmed
        }

        private fun requireEnterpriseId(enterpriseId: Long?): Long {
            if (enterpriseId == null) {
                throw IllegalStateException("enterpriseId is required")
            }
            return enterpriseId
        }

        @JvmStatic
        internal fun badRequest(message: String): ProblemException {
            return DslExceptions.badRequest(message)
        }
    }
}
