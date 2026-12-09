package tech.zhenbei.unilibs.dsl.port

/**
 * 缓存端口（引擎 → 宿主方向，可降级）：公开读取结果缓存的出口。
 * 端口缺席或宿主缓存故障时引擎必须降级直查存储，不可用性为零——
 * 实现方吞掉底层异常、按未命中处理。
 */
interface DslCachePort {
    fun get(key: String): String?

    /** @param ttlSeconds 为 null 时用宿主默认 TTL */
    fun put(key: String, value: String, ttlSeconds: Long? = null)

    fun evict(key: String)
}
