package tech.zhenbei.unilibs.dsl.core.service

import tech.zhenbei.unilibs.dsl.api.domain.req.DslPageCreateReq
import tech.zhenbei.unilibs.dsl.api.domain.req.DslPageDraftSaveReq
import tech.zhenbei.unilibs.dsl.api.domain.req.DslPagePatchReq
import tech.zhenbei.unilibs.dsl.api.service.DslPagePatchService
import tech.zhenbei.unilibs.dsl.core.repository.InMemoryDslPageRepository
import tech.zhenbei.unilibs.dsl.core.repository.InMemoryDslPageVersionRepository
import tech.zhenbei.unilibs.dsl.core.service.runtime.DslSnapshotCache

import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import tools.jackson.databind.json.JsonMapper

import org.assertj.core.api.Assertions.assertThat

/**
 * AI Patch 服务流（原方案 §79 Demo D 的服务端语义）：dryRun 只校验、
 * 正式应用保存草稿、错误不落库。
 */
class DefaultDslPagePatchServiceTest {

    private lateinit var pageService: DefaultDslPageService
    private lateinit var patchService: DefaultDslPagePatchService

    @BeforeEach
    fun setUp() {
        val repository = InMemoryDslPageRepository()
        pageService = DefaultDslPageService(repository, InMemoryDslPageVersionRepository(), DslSnapshotCache(null))
        patchService = DefaultDslPagePatchService(repository, pageService)
    }

    private fun createPage(): String {
        val uuid = pageService.createPage(100L, DslPageCreateReq("home", "门户首页", null))
        pageService.saveDraft(100L, uuid, DslPageDraftSaveReq("""
                {"schemaVersion":"1.0","page":{"id":"p","name":"门户首页","root":{"id":"root","type":"page",
                "props":{},"children":[{"id":"title-1","type":"text","props":{"text":"旧"}}]}},
                "theme":{"colors":{"primary":"#1677ff"}},"dataSources":{}}
                """, null))
        return uuid
    }

    @Test
    fun dryRun只校验不落库() {
        val uuid = createPage()
        val outcome = patchService.patchDraft(100L, uuid, DslPagePatchReq(true, listOf(
                DslPagePatchReq.PatchOpReq("replace", "/page/root/children/0/props/text",
                        JSON.readTree("\"新\""), null))))
        assertThat(outcome.result.applied).isTrue()
        assertThat(pageService.getPage(100L, uuid).draftJson).contains("旧")
    }

    @Test
    fun 正式应用保存草稿() {
        val uuid = createPage()
        val outcome = patchService.patchDraft(100L, uuid, DslPagePatchReq(false, listOf(
                DslPagePatchReq.PatchOpReq("replace", "/page/root/children/0/props/text",
                        JSON.readTree("\"已更新\""), null))))
        assertThat(outcome.result.applied).isTrue()
        assertThat(outcome.page).isNotNull()
        assertThat(pageService.getPage(100L, uuid).draftJson).contains("已更新")
    }

    @Test
    fun 越权op拒绝且不落库() {
        val uuid = createPage()
        val outcome = patchService.patchDraft(100L, uuid, DslPagePatchReq(false, listOf(
                DslPagePatchReq.PatchOpReq("replace", "/page/name", JSON.readTree("\"劫持\""), null))))
        assertThat(outcome.result.applied).isFalse()
        assertThat(outcome.result.errors).anyMatch { message -> message.contains("越权") }
        assertThat(pageService.getPage(100L, uuid).draftJson).doesNotContain("劫持")
    }

    companion object {
        private val JSON: JsonMapper = JsonMapper.builder().build()
    }
}
