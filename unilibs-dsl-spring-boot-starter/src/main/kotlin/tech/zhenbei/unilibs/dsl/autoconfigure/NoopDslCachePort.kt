package tech.zhenbei.unilibs.dsl.autoconfigure

import tech.zhenbei.unilibs.dsl.port.DslCachePort

/**
 * 缓存端口缺省实现（降级态）：宿主未注册缓存时兜底——
 * 读恒未命中、写丢弃，引擎直查存储，可用性不受损。
 */
class NoopDslCachePort : DslCachePort {
    override fun get(key: String): String? = null

    override fun put(key: String, value: String, ttlSeconds: Long?) = Unit

    override fun evict(key: String) = Unit
}
