package tech.zhenbei.unilibs.dsl.core.service

import tech.zhenbei.unilibs.rest.problem.ProblemException
import tech.zhenbei.unilibs.dsl.api.domain.req.DslPageCreateReq
import tech.zhenbei.unilibs.dsl.api.domain.req.DslPageDraftSaveReq
import tech.zhenbei.unilibs.dsl.core.repository.InMemoryDslPageRepository
import tech.zhenbei.unilibs.dsl.core.repository.InMemoryDslPageVersionRepository
import tech.zhenbei.unilibs.dsl.core.service.runtime.DslSnapshotCache

import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.http.HttpStatus

import java.util.NoSuchElementException
import java.util.concurrent.atomic.AtomicInteger

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy

/**
 * DVML 页面服务流：建页→存草稿→发布（指针+版本）→下线→删除；租户隔离与 pageKey 唯一。
 */
class DefaultDslPageServiceTest {

    private lateinit var pageRepository: InMemoryDslPageRepository
    private lateinit var versionRepository: InMemoryDslPageVersionRepository
    private lateinit var service: DefaultDslPageService

    @BeforeEach
    fun setUp() {
        pageRepository = InMemoryDslPageRepository()
        versionRepository = InMemoryDslPageVersionRepository()
        service = DefaultDslPageService(pageRepository, versionRepository, DslSnapshotCache(null))
    }

    @Test
    fun 建页写入默认空页且pageKey企业内唯一() {
        val uuid = service.createPage(ENTERPRISE, DslPageCreateReq("home", "门户首页", null))
        val page = service.getPage(ENTERPRISE, uuid)
        assertThat(page.pageKey).isEqualTo("home")
        assertThat(page.status).isEqualTo("draft")
        assertThat(page.draftJson).contains("\"root\"").contains("门户首页")
        assertThat(page.publishedVersion).isNull()

        service.createPage(OTHER_ENTERPRISE, DslPageCreateReq("home", "别家首页", null))
        assertThatThrownBy { service.createPage(ENTERPRISE, DslPageCreateReq("home", "重复", null)) }
                .isInstanceOf(ProblemException::class.java)
                .hasMessageContaining("已存在")
    }

    @Test
    fun 建页分类透传且超长拒绝() {
        val uuid = service.createPage(ENTERPRISE, DslPageCreateReq("landing", "落地页", " cat-9 "))
        assertThat(service.getPage(ENTERPRISE, uuid).catalogUuid).isEqualTo("cat-9")
        assertThatThrownBy { service.createPage(ENTERPRISE, DslPageCreateReq("big", "超长分类", "x".repeat(65))) }
                .isInstanceOf(ProblemException::class.java)
                .hasMessageContaining("分类标识")
    }

    @Test
    fun 保存草稿须过结构校验且可同步改名() {
        val uuid = service.createPage(ENTERPRISE, DslPageCreateReq("home", "门户首页", null))
        val broken = "{\"schemaVersion\":\"9.9\"}"
        assertThatThrownBy { service.saveDraft(ENTERPRISE, uuid, DslPageDraftSaveReq(broken, null)) }
                .isInstanceOf(ProblemException::class.java)

        service.saveDraft(ENTERPRISE, uuid, DslPageDraftSaveReq(pageJson("门户首页 v2"), "门户首页 v2"))
        val page = service.getPage(ENTERPRISE, uuid)
        assertThat(page.name).isEqualTo("门户首页 v2")
        assertThat(page.draftJson).contains("v2")
    }

    @Test
    fun 保存草稿null草稿走400而非入口NPE() {
        val uuid = service.createPage(ENTERPRISE, DslPageCreateReq("blank", "空草稿", null))
        assertThatThrownBy { service.saveDraft(ENTERPRISE, uuid, DslPageDraftSaveReq(null, null)) }
                .isInstanceOf(ProblemException::class.java)
                .hasMessageContaining("draftJson 不能为空")
    }

    @Test
    fun 发布冻结新版本并前移指针_再次发布版本号自增() {
        val uuid = service.createPage(ENTERPRISE, DslPageCreateReq("home", "门户首页", null))
        service.saveDraft(ENTERPRISE, uuid, DslPageDraftSaveReq(pageJson("v1 内容"), null))

        val published = service.publishPage(ENTERPRISE, uuid)
        assertThat(published.status).isEqualTo("published")
        assertThat(published.publishedVersion).isEqualTo(1)

        service.saveDraft(ENTERPRISE, uuid, DslPageDraftSaveReq(pageJson("v2 内容"), null))
        val republished = service.publishPage(ENTERPRISE, uuid)
        assertThat(republished.publishedVersion).isEqualTo(2)
        // 不可变：v1 快照仍是 v1 内容
        assertThat(versionRepository.find(pageRepository.findByUuid(uuid).orElseThrow().id, 1)
                .orElseThrow().schemaJson).contains("v1 内容")
    }

    @Test
    fun 列表draftDirty标记已发布后草稿再改动() {
        val uuid = service.createPage(ENTERPRISE, DslPageCreateReq("home", "门户首页", null))
        // 未发布：永不 dirty
        assertThat(service.listPages(ENTERPRISE, null, 1, 20).data[0].draftDirty).isFalse()

        service.saveDraft(ENTERPRISE, uuid, DslPageDraftSaveReq(pageJson("v1"), null))
        service.publishPage(ENTERPRISE, uuid)
        assertThat(service.listPages(ENTERPRISE, null, 1, 20).data[0].draftDirty).isFalse()

        // 已发布后改草稿（内容不同才 dirty；原样保存不算）
        service.saveDraft(ENTERPRISE, uuid, DslPageDraftSaveReq(pageJson("v1"), null))
        assertThat(service.listPages(ENTERPRISE, null, 1, 20).data[0].draftDirty).isFalse()
        service.saveDraft(ENTERPRISE, uuid, DslPageDraftSaveReq(pageJson("v2"), null))
        assertThat(service.listPages(ENTERPRISE, null, 1, 20).data[0].draftDirty).isTrue()
    }

    @Test
    fun 下线后C端语义404且历史保留() {
        val uuid = service.createPage(ENTERPRISE, DslPageCreateReq("home", "门户首页", null))
        service.publishPage(ENTERPRISE, uuid)
        service.unpublishPage(ENTERPRISE, uuid)
        val page = service.getPage(ENTERPRISE, uuid)
        assertThat(page.status).isEqualTo("draft")
        assertThat(page.publishedVersion).isNull()
        assertThat(versionRepository.listByPageId(pageRepository.findByUuid(uuid).orElseThrow().id)).hasSize(1)

        assertThatThrownBy { service.unpublishPage(ENTERPRISE, uuid) }
                .isInstanceOf(ProblemException::class.java)
                .hasMessageContaining("尚未发布")
    }

    @Test
    fun 删除页面连同版本一并删除() {
        val uuid = service.createPage(ENTERPRISE, DslPageCreateReq("home", "门户首页", null))
        service.publishPage(ENTERPRISE, uuid)
        val pageId = pageRepository.findByUuid(uuid).orElseThrow().id
        service.deletePage(ENTERPRISE, uuid)
        assertThat(pageRepository.findByUuid(uuid)).isEmpty()
        assertThat(versionRepository.listByPageId(pageId)).isEmpty()
    }

    @Test
    fun 跨企业访问一律404语义() {
        val uuid = service.createPage(ENTERPRISE, DslPageCreateReq("home", "门户首页", null))
        assertThatThrownBy { service.getPage(OTHER_ENTERPRISE, uuid) }
                .isInstanceOf(NoSuchElementException::class.java)
        assertThatThrownBy { service.publishPage(OTHER_ENTERPRISE, uuid) }
                .isInstanceOf(NoSuchElementException::class.java)
    }

    @Test
    fun 非法入参返回400() {
        assertThatThrownBy { service.createPage(ENTERPRISE, DslPageCreateReq("Home", "大写", null)) }
                .isInstanceOf(ProblemException::class.java)
                .extracting { throwable: Throwable -> (throwable as ProblemException).code }
                .isEqualTo("bad_request")
    }

    @Test
    fun 宿主页面校验器覆盖建页保存发布路径() {
        val calls = AtomicInteger()
        val custom = DefaultDslPageService(
                pageRepository, versionRepository, DslSnapshotCache(null),
                object : tech.zhenbei.unilibs.dsl.api.service.DslPageValidator {
                    override fun validate(pageJson: String) {
                        calls.incrementAndGet()
                    }
                })
        val uuid = custom.createPage(ENTERPRISE, DslPageCreateReq("custom", "自定义", null))
        custom.saveDraft(ENTERPRISE, uuid, DslPageDraftSaveReq(pageJson("内容"), null))
        custom.publishPage(ENTERPRISE, uuid)
        assertThat(calls).hasValue(3)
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
