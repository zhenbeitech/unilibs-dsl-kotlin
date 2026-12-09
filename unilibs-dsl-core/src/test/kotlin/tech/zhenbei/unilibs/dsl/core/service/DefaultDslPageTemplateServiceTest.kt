package tech.zhenbei.unilibs.dsl.core.service

import tech.zhenbei.unilibs.rest.problem.ProblemException
import tech.zhenbei.unilibs.dsl.api.domain.req.DslPageCreateReq
import tech.zhenbei.unilibs.dsl.api.domain.req.DslPageDraftSaveReq
import tech.zhenbei.unilibs.dsl.api.domain.req.DslTemplateApplyReq
import tech.zhenbei.unilibs.dsl.api.domain.req.DslTemplateCreateReq
import tech.zhenbei.unilibs.dsl.core.repository.InMemoryDslPageRepository
import tech.zhenbei.unilibs.dsl.core.repository.InMemoryDslPageTemplateRepository
import tech.zhenbei.unilibs.dsl.core.repository.InMemoryDslPageVersionRepository
import tech.zhenbei.unilibs.dsl.core.service.runtime.DslSnapshotCache

import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

import java.util.NoSuchElementException

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy

/**
 * DVML 页面模板流：存快照→列表/详情→以模板新建（pageKey 唯一、模板 JSON 成为新页草稿）；
 * 租户隔离与源页面解耦（借鉴原 diy 模板库语义）。
 */
class DefaultDslPageTemplateServiceTest {

    private lateinit var pageService: DefaultDslPageService
    private lateinit var templateService: DefaultDslPageTemplateService

    @BeforeEach
    fun setUp() {
        val templateRepository = InMemoryDslPageTemplateRepository()
        pageService = DefaultDslPageService(InMemoryDslPageRepository(),
                InMemoryDslPageVersionRepository(), DslSnapshotCache(null))
        templateService = DefaultDslPageTemplateService(templateRepository, pageService)
    }

    private fun createPageWithDraft(pageKey: String, draftJson: String): String {
        val uuid = pageService.createPage(ENTERPRISE, DslPageCreateReq(pageKey, "门户首页", null))
        pageService.saveDraft(ENTERPRISE, uuid, DslPageDraftSaveReq(draftJson, null))
        return uuid
    }

    @Test
    fun 存为模板快照当前草稿且与源页面解耦() {
        val pageUuid = createPageWithDraft("home", pageJson("夏季促销"))

        val template = templateService.createTemplate(ENTERPRISE,
                DslTemplateCreateReq(pageUuid, "夏季促销模板"))

        assertThat(template.uuid).isNotBlank()
        assertThat(template.title).isEqualTo("夏季促销模板")
        assertThat(template.pageJson).isEqualTo(pageJson("夏季促销"))
        assertThat(template.schemaVersion).isEqualTo("1.0")

        // 源页面后续修改不影响模板快照
        pageService.saveDraft(ENTERPRISE, pageUuid, DslPageDraftSaveReq(pageJson("改版后"), "改版后"))
        assertThat(templateService.getTemplate(ENTERPRISE, template.uuid).pageJson)
                .isEqualTo(pageJson("夏季促销"))
    }

    @Test
    fun 模板列表按租户隔离且支持标题模糊搜索() {
        val pageUuid = createPageWithDraft("home", pageJson("页面"))
        templateService.createTemplate(ENTERPRISE, DslTemplateCreateReq(pageUuid, "夏季促销"))
        templateService.createTemplate(ENTERPRISE, DslTemplateCreateReq(pageUuid, "冬季清仓"))

        assertThat(templateService.listTemplates(ENTERPRISE, "促销", 1, 20).data).hasSize(1)
        assertThat(templateService.listTemplates(ENTERPRISE, null, 1, 20).data).hasSize(2)

        // 其他企业的模板互不可见
        val otherPage = pageService.createPage(OTHER_ENTERPRISE, DslPageCreateReq("home", "别家页", null))
        templateService.createTemplate(OTHER_ENTERPRISE, DslTemplateCreateReq(otherPage, "别家模板"))
        assertThat(templateService.listTemplates(ENTERPRISE, null, 1, 20).data).hasSize(2)
        assertThat(templateService.listTemplates(OTHER_ENTERPRISE, null, 1, 20).data).hasSize(1)
    }

    @Test
    fun 从模板新建页面_模板JSON成为新页草稿() {
        val pageUuid = createPageWithDraft("home", pageJson("活动模板内容"))
        val template = templateService.createTemplate(ENTERPRISE,
                DslTemplateCreateReq(pageUuid, "活动模板"))

        val created = templateService.applyTemplate(ENTERPRISE, template.uuid,
                DslTemplateApplyReq("campaign-2026", null))
        assertThat(created.pageKey).isEqualTo("campaign-2026")
        // name 缺省沿用模板标题
        assertThat(created.name).isEqualTo("活动模板")
        assertThat(created.draftJson).isEqualTo(pageJson("活动模板内容"))
        assertThat(created.status).isEqualTo("draft")
        assertThat(created.publishedVersion).isNull()

        // pageKey 企业内唯一：同一模板可重复应用，但 pageKey 不得冲突
        assertThatThrownBy {
            templateService.applyTemplate(ENTERPRISE, template.uuid,
                    DslTemplateApplyReq("campaign-2026", "重名页"))
        }
                .isInstanceOf(ProblemException::class.java)
                .hasMessageContaining("已存在")
    }

    @Test
    fun 越权访问404语义_删除模板不影响已建页面() {
        val pageUuid = createPageWithDraft("home", pageJson("门户首页"))

        assertThatThrownBy {
            templateService.createTemplate(ENTERPRISE,
                    DslTemplateCreateReq("no-such-page", "模板"))
        }
                .isInstanceOf(NoSuchElementException::class.java)

        val template = templateService.createTemplate(ENTERPRISE,
                DslTemplateCreateReq(pageUuid, "秘密模板"))
        assertThatThrownBy { templateService.getTemplate(OTHER_ENTERPRISE, template.uuid) }
                .isInstanceOf(NoSuchElementException::class.java)
        assertThatThrownBy { templateService.deleteTemplate(OTHER_ENTERPRISE, template.uuid) }
                .isInstanceOf(NoSuchElementException::class.java)

        val applied = templateService.applyTemplate(ENTERPRISE, template.uuid,
                DslTemplateApplyReq("from-template", null))
        templateService.deleteTemplate(ENTERPRISE, template.uuid)
        assertThat(templateService.listTemplates(ENTERPRISE, null, 1, 20).data).isEmpty()
        // 已用它创建的页面不受影响
        assertThat(pageService.getPage(ENTERPRISE, applied.uuid).draftJson).isEqualTo(pageJson("门户首页"))
    }

    companion object {
        private val ENTERPRISE = 100L
        private val OTHER_ENTERPRISE = 200L

        private fun pageJson(marker: String): String {
            return "{\"schemaVersion\":\"1.0\",\"page\":{\"id\":\"portal-page\",\"name\":\"" + marker +
                    "\",\"root\":{\"id\":\"root\",\"type\":\"page\",\"children\":[]}},\"theme\":{},\"dataSources\":{}}"
        }
    }
}
