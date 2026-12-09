package tech.zhenbei.unilibs.dsl.core.service.runtime

import tech.zhenbei.unilibs.dsl.api.domain.resp.DslPublicPageResp
import tech.zhenbei.unilibs.dsl.port.DslCachePort

import org.junit.jupiter.api.Test
import tools.jackson.databind.json.JsonMapper

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatCode
import org.mockito.ArgumentMatchers.anyString
import org.mockito.ArgumentMatchers.eq
import org.mockito.Mockito.`when`
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify

class DslSnapshotCacheTest {

    @Test
    fun putWritesJsonUnderEnterpriseKeyWithTtl() {
        val cachePort = mock(DslCachePort::class.java)

        DslSnapshotCache(cachePort).put(42L, "home", RESP)

        verify(cachePort).put(eq("dvml:snapshot:42:home") ?: "", anyString() ?: "", eq(1800L))
    }

    @Test
    fun getDecodesStoredSnapshot() {
        val cachePort = mock(DslCachePort::class.java)
        `when`(cachePort.get("dvml:snapshot:42:home")).thenReturn(json(RESP))

        val hit = DslSnapshotCache(cachePort).get(42L, "home")

        assertThat(hit).isPresent
        assertThat(hit.orElseThrow().version).isEqualTo(2)
        assertThat(hit.orElseThrow().pageKey).isEqualTo("home")
    }

    @Test
    fun nullPortDegradesToNoop() {
        val cache = DslSnapshotCache(null)

        assertThat(cache.get(42L, "home")).isEmpty
        assertThatCode {
            cache.put(42L, "home", RESP)
            cache.evict(42L, "home")
        }.doesNotThrowAnyException()
    }

    @Test
    fun corruptedJsonReadsAsMiss() {
        val cachePort = mock(DslCachePort::class.java)
        `when`(cachePort.get("dvml:snapshot:42:home")).thenReturn("{not-json")

        assertThat(DslSnapshotCache(cachePort).get(42L, "home")).isEmpty
    }

    @Test
    fun evictDeletesKey() {
        val cachePort = mock(DslCachePort::class.java)
        DslSnapshotCache(cachePort).evict(42L, "home")
        verify(cachePort).evict("dvml:snapshot:42:home")
    }

    @Test
    fun blankKeysAreNoop() {
        val cachePort = mock(DslCachePort::class.java)
        val cache = DslSnapshotCache(cachePort)

        assertThat(cache.get(42L, " ")).isEmpty
        verify(cachePort, never()).get(anyString())
    }

    companion object {
        private val RESP =
                DslPublicPageResp("home", "{\"schemaVersion\":\"1.0\"}", 2, "1.0")

        private fun json(resp: DslPublicPageResp): String {
            return try {
                JsonMapper.builder().findAndAddModules().build().writeValueAsString(resp)
            } catch (e: Exception) {
                throw IllegalStateException(e)
            }
        }
    }
}
