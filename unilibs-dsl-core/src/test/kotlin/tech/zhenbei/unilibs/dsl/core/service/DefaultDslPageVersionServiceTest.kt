package tech.zhenbei.unilibs.dsl.core.service

import tech.zhenbei.unilibs.dsl.api.domain.req.DslPageCreateReq
import tech.zhenbei.unilibs.dsl.api.domain.req.DslPageDraftSaveReq
import tech.zhenbei.unilibs.dsl.api.domain.req.DslPageVersionRollbackReq
import tech.zhenbei.unilibs.dsl.core.repository.InMemoryDslPageRepository
import tech.zhenbei.unilibs.dsl.core.repository.InMemoryDslPageVersionRepository
import tech.zhenbei.unilibs.dsl.core.service.runtime.DslSnapshotCache

import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

import java.util.NoSuchElementException

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy

/**
 * 版本语义（原方案 §40/§78）：发布不可变、回滚生成新版本指针前移、历史行绝不改写。
 */
class DefaultDslPageVersionServiceTest {

    private lateinit var pageRepository: InMemoryDslPageRepository
    private lateinit var versionRepository: InMemoryDslPageVersionRepository
    private lateinit var pageService: DefaultDslPageService
    private lateinit var versionService: DefaultDslPageVersionService
    private lateinit var uuid: String

    @BeforeEach
    fun setUp() {
        pageRepository = InMemoryDslPageRepository()
        versionRepository = InMemoryDslPageVersionRepository()
        pageService = DefaultDslPageService(pageRepository, versionRepository, DslSnapshotCache(null))
        versionService = DefaultDslPageVersionService(pageRepository, versionRepository, DslSnapshotCache(null))
        uuid = pageService.createPage(ENTERPRISE, DslPageCreateReq("home", "门户首页", null))
        pageService.saveDraft(ENTERPRISE, uuid, DslPageDraftSaveReq(pageJson("v1 内容"), null))
        pageService.publishPage(ENTERPRISE, uuid)
        pageService.saveDraft(ENTERPRISE, uuid, DslPageDraftSaveReq(pageJson("v2 内容"), null))
        pageService.publishPage(ENTERPRISE, uuid)
    }

    @Test
    fun 版本列表最新在前且详情含快照本体() {
        val versions = versionService.listVersions(ENTERPRISE, uuid, null, null).data
        assertThat(versions).extracting("version").containsExactly(2, 1)

        val detail = versionService.getVersion(ENTERPRISE, uuid, 1)
        assertThat(detail.schemaJson).contains("v1 内容")
    }

    @Test
    fun 回滚生成新版本而非改写历史() {
        val rolledBack = versionService.rollback(ENTERPRISE, uuid, DslPageVersionRollbackReq(1))
        assertThat(rolledBack.publishedVersion).isEqualTo(3)
        // 指针指向的新版本内容 = v1
        assertThat(versionService.getVersion(ENTERPRISE, uuid, 3).schemaJson).contains("v1 内容")
        // 历史行不变
        assertThat(versionService.getVersion(ENTERPRISE, uuid, 1).schemaJson).contains("v1 内容")
        assertThat(versionService.getVersion(ENTERPRISE, uuid, 2).schemaJson).contains("v2 内容")
    }

    @Test
    fun 回滚不存在的版本404语义() {
        assertThatThrownBy { versionService.rollback(ENTERPRISE, uuid, DslPageVersionRollbackReq(99)) }
                .isInstanceOf(NoSuchElementException::class.java)
        assertThatThrownBy { versionService.getVersion(ENTERPRISE, uuid, 99) }
                .isInstanceOf(NoSuchElementException::class.java)
    }

    @Test
    fun 跨企业读版本404语义() {
        assertThatThrownBy { versionService.getVersion(999L, uuid, 1) }
                .isInstanceOf(NoSuchElementException::class.java)
    }

    companion object {
        private val ENTERPRISE = 100L

        private fun pageJson(marker: String): String {
            return "{\"schemaVersion\":\"1.0\",\"page\":{\"id\":\"portal-page\",\"name\":\"" + marker +
                    "\",\"root\":{\"id\":\"root\",\"type\":\"page\",\"children\":[]}},\"theme\":{},\"dataSources\":{}}"
        }
    }
}
