package tech.zhenbei.unilibs.dsl.core.service

import tech.zhenbei.unilibs.dsl.api.domain.enums.DslPageStatus
import tech.zhenbei.unilibs.dsl.api.domain.resp.DslPublicPageResp
import tech.zhenbei.unilibs.dsl.api.port.DslTenantPort
import tech.zhenbei.unilibs.dsl.core.entity.DslPageEntity
import tech.zhenbei.unilibs.dsl.core.entity.DslPageVersionEntity
import tech.zhenbei.unilibs.dsl.core.repository.DslPageRepository
import tech.zhenbei.unilibs.dsl.core.repository.DslPageVersionRepository
import tech.zhenbei.unilibs.dsl.core.service.runtime.DslSnapshotCache
import tech.zhenbei.unilibs.dsl.port.DslCachePort

import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

import java.util.Optional

import org.assertj.core.api.Assertions.assertThat
import org.mockito.ArgumentMatchers.anyString
import org.mockito.ArgumentMatchers.eq
import org.mockito.Mockito.`when`
import org.mockito.Mockito.mock
import org.mockito.Mockito.times
import org.mockito.Mockito.verify

/**
 * 快照缓存语义：命中免回源、未命中回源后回填、发布侧失效后读到新版本。
 * 写侧失效在 DefaultDslPageServiceTest/VersionServiceTest 协同覆盖（同一 cache 假件）。
 */
class DefaultDslPublicServiceTest {

    private lateinit var pageRepository: DslPageRepository
    private lateinit var versionRepository: DslPageVersionRepository
    private lateinit var snapshotCache: DslSnapshotCache
    private lateinit var cacheStore: java.util.HashMap<String, String>
    private lateinit var service: DefaultDslPublicService

    @BeforeEach
    fun setUp() {
        pageRepository = mock(DslPageRepository::class.java)
        versionRepository = mock(DslPageVersionRepository::class.java)
        val tenantPort = mock(DslTenantPort::class.java)
        `when`(tenantPort.resolveEnterpriseId(ENTERPRISE_UUID)).thenReturn(ENTERPRISE_ID)
        // 带 Map 存储的内核端口假件：put/get/evict 有真实存取语义，缓存命中/回填断言才有意义
        cacheStore = java.util.HashMap()
        val cachePort: DslCachePort = object : DslCachePort {
            override fun get(key: String): String? {
                return cacheStore[key]
            }

            override fun put(key: String, value: String, ttlSeconds: Long?) {
                cacheStore[key] = value
            }

            override fun evict(key: String) {
                cacheStore.remove(key)
            }
        }
        snapshotCache = DslSnapshotCache(cachePort)
        service = DefaultDslPublicService(pageRepository, versionRepository, tenantPort, snapshotCache)
    }

    private fun stubPublished(version: Int, title: String) {
        val page = DslPageEntity()
        page.id = 7L
        page.enterpriseId = ENTERPRISE_ID
        page.pageKey = PAGE_KEY
        page.status = DslPageStatus.PUBLISHED
        page.publishedVersionId = version.toLong()
        `when`(pageRepository.findByKey(ENTERPRISE_ID, PAGE_KEY)).thenReturn(Optional.of(page))

        val versionRow = DslPageVersionEntity()
        versionRow.id = version.toLong()
        versionRow.pageId = 7L
        versionRow.version = version
        versionRow.schemaVersion = "1.0"
        versionRow.schemaJson = "{\"title\":\"" + title + "\"}"
        `when`(versionRepository.findById(version.toLong())).thenReturn(Optional.of(versionRow))
    }

    @Test
    fun cacheHitSkipsRepositories() {
        snapshotCache.put(ENTERPRISE_ID, PAGE_KEY,
                DslPublicPageResp(PAGE_KEY, "{\"cached\":true}", 1, "1.0"))

        val resp = service.publishedPage(ENTERPRISE_UUID, PAGE_KEY)

        assertThat(resp.version).isEqualTo(1)
        verify(pageRepository, times(0)).findByKey(eq(ENTERPRISE_ID), anyString())
    }

    @Test
    fun missPopulatesCacheAndSecondReadHits() {
        stubPublished(2, "v2")

        assertThat(service.publishedPage(ENTERPRISE_UUID, PAGE_KEY).version).isEqualTo(2)
        // 回填断言：快照 JSON 已写入内核缓存端口（键 dvml:snapshot:42:home）
        org.assertj.core.api.Assertions.assertThat(cacheStore).containsKey("dvml:snapshot:42:home")

        // 回填后：模拟指针仍停 v2 的读路径直接命中，不再查版本表
        assertThat(service.publishedPage(ENTERPRISE_UUID, PAGE_KEY).version).isEqualTo(2)
        verify(versionRepository, times(1)).findById(2L)
    }

    @Test
    fun evictedPointerIsReReadFromSource() {
        stubPublished(1, "v1")
        assertThat(service.publishedPage(ENTERPRISE_UUID, PAGE_KEY).version).isEqualTo(1)

        // 写侧（发布 v2）失效后回源读到新版本
        snapshotCache.evict(ENTERPRISE_ID, PAGE_KEY)
        stubPublished(2, "v2")
        assertThat(service.publishedPage(ENTERPRISE_UUID, PAGE_KEY).version).isEqualTo(2)
    }

    @Test
    fun nullCacheStillWorks() {
        val tenantPort = mock(DslTenantPort::class.java)
        `when`(tenantPort.resolveEnterpriseId(ENTERPRISE_UUID)).thenReturn(ENTERPRISE_ID)
        val bare = DefaultDslPublicService(pageRepository, versionRepository, tenantPort, null)
        stubPublished(1, "v1")
        assertThat(bare.publishedPage(ENTERPRISE_UUID, PAGE_KEY).version).isEqualTo(1)
    }

    companion object {
        private val ENTERPRISE_ID = 42L
        private const val ENTERPRISE_UUID = "e-uuid"
        private const val PAGE_KEY = "home"
    }
}
