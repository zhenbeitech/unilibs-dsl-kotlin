package tech.zhenbei.unilibs.dsl.core.service.runtime

import tech.zhenbei.unilibs.dsl.api.domain.resp.DslPublicPageResp
import tech.zhenbei.unilibs.dsl.port.DslCachePort

import tools.jackson.databind.json.JsonMapper

import java.util.Optional

/**
 * 发布快照读缓存（spec §十二 M6 可选项，M11 收口）：C 端快照读是门户最高频路径，
 * 命中即免 PG 两次查询。键 `dvml:snapshot:{enterpriseId}:{pageKey}`，
 * 显式失效由写侧（publish/unpublish/rollback/delete）调用 [evict]，
 * TTL 30 分钟兜底防失效丢失后长期漂移。存储走内核 [DslCachePort]——
 * redis 在场为 `RedisDslCachePort`、缺席为 starter 的 Noop（恒 miss），
 * 传 null（单测）时整体降级直读；异常一律按 miss 处理（内核端口契约）。
 */
class DslSnapshotCache(
    /**
     * 可空（单测直读降级）；null 外的场景由内核端口实现自带异常吞噬
     */
    private val cachePort: DslCachePort?,
) {

    fun get(enterpriseId: Long?, pageKey: String?): Optional<DslPublicPageResp> {
        if (cachePort == null || enterpriseId == null || pageKey == null || pageKey.isBlank()) {
            return Optional.empty()
        }
        return try {
            val raw = cachePort.get(key(enterpriseId, pageKey))
                ?: return Optional.empty()
            Optional.ofNullable(MAPPER.readValue(raw, DslPublicPageResp::class.java))
        } catch (ignored: Exception) {
            // 缓存脏数据按 miss 处理，回源重建
            Optional.empty()
        }
    }

    fun put(enterpriseId: Long?, pageKey: String?, resp: DslPublicPageResp?) {
        if (cachePort == null || enterpriseId == null || pageKey == null || pageKey.isBlank() || resp == null) {
            return
        }
        try {
            cachePort.put(key(enterpriseId, pageKey), MAPPER.writeValueAsString(resp), TTL.seconds)
        } catch (ignored: Exception) {
            // 响应已回源生成，写缓存失败只影响下次命中
        }
    }

    fun evict(enterpriseId: Long?, pageKey: String?) {
        if (cachePort == null || enterpriseId == null || pageKey == null || pageKey.isBlank()) {
            return
        }
        try {
            cachePort.evict(key(enterpriseId, pageKey))
        } catch (ignored: Exception) {
            // 失效失败由 TTL 兜底
        }
    }

    companion object {
        private const val KEY_PREFIX = "dvml:snapshot:"
        private val TTL: java.time.Duration = java.time.Duration.ofMinutes(30)
        private val MAPPER: JsonMapper = JsonMapper.builder().findAndAddModules().build()

        private fun key(enterpriseId: Long, pageKey: String): String {
            return KEY_PREFIX + enterpriseId + ":" + pageKey
        }
    }
}
