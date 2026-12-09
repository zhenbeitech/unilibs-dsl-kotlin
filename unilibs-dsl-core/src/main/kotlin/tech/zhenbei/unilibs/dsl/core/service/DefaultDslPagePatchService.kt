package tech.zhenbei.unilibs.dsl.core.service

import tech.zhenbei.unilibs.rest.problem.ProblemException
import tech.zhenbei.unilibs.dsl.api.domain.req.DslPageDraftSaveReq
import tech.zhenbei.unilibs.dsl.api.domain.req.DslPagePatchReq
import tech.zhenbei.unilibs.dsl.api.domain.resp.DslPatchResultResp
import tech.zhenbei.unilibs.dsl.api.service.DslPagePatchService
import tech.zhenbei.unilibs.dsl.api.service.DslPagePatchService.PatchOutcome
import tech.zhenbei.unilibs.dsl.api.service.DslPageService
import tech.zhenbei.unilibs.dsl.api.service.DslPageValidator
import tech.zhenbei.unilibs.dsl.api.support.DslExceptions
import tech.zhenbei.unilibs.dsl.core.entity.DslPageEntity
import tech.zhenbei.unilibs.dsl.core.repository.DslPageRepository
import tech.zhenbei.unilibs.dsl.core.service.validate.DslPagePatchApplier

import tools.jackson.core.JacksonException
import tools.jackson.databind.json.JsonMapper
import tools.jackson.databind.node.ObjectNode

/**
 * AI Patch 服务（原方案 §44）：基线取当前草稿（权威校验后），applier 就地改写，
 * 应用后再过一次 parseValid 兜底；dryRun 不落库。
 */
class DefaultDslPagePatchService(
    private val repository: DslPageRepository,
    private val pageService: DslPageService,
    private val pageValidator: DslPageValidator,
) : DslPagePatchService {

    constructor(repository: DslPageRepository, pageService: DslPageService)
            : this(repository, pageService, DefaultDslPageValidator())

    override fun patchDraft(enterpriseId: Long?, pageUuid: String, req: DslPagePatchReq?): PatchOutcome {
        if (req == null || req.ops == null) {
            throw badRequest("缺少 Patch 内容")
        }
        val page: DslPageEntity = DslPageLookup.requirePage(repository, enterpriseId, pageUuid)
        pageValidator.validate(page.draftJson!!)
        val baseline: ObjectNode = try {
            JSON.readTree(page.draftJson) as ObjectNode
        } catch (error: JacksonException) {
            throw badRequest("页面 JSON 无法解析")
        }

        val errors = DslPagePatchApplier.apply(baseline, req.ops)
        if (errors.isNotEmpty()) {
            return PatchOutcome(DslPatchResultResp(false, errors), null)
        }

        val patched = baseline.toString()
        val dryRun = java.lang.Boolean.TRUE == req.dryRun
        // 应用后再过一次权威校验（同页面保存路径）
        pageValidator.validate(patched)
        if (dryRun) {
            return PatchOutcome(DslPatchResultResp(true, listOf()), null)
        }

        val updated = pageService.saveDraft(enterpriseId, pageUuid,
                DslPageDraftSaveReq(patched, null))
        return PatchOutcome(DslPatchResultResp(true, listOf()), updated)
    }

    companion object {
        private val JSON: JsonMapper = JsonMapper.builder().findAndAddModules().build()

        @JvmStatic
        internal fun badRequest(message: String): ProblemException {
            return DslExceptions.badRequest(message)
        }
    }
}
