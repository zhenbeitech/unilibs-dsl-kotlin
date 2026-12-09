package tech.zhenbei.unilibs.dsl.port

/**
 * 租户解析端口（引擎 → 宿主方向的最小边界）：公开读取凭外部输入
 * （enterpriseUuid / 域名 / 自定义 hint）定位租户。租户 id 统一为字符串，
 * 宿主适配器自行在其数值形态间换算。
 *
 * 契约：未命中抛 [java.util.NoSuchElementException]；宿主租户能力缺席时
 * 由适配器抛出宿主的 503 语义异常。
 */
interface DslTenantPort {
    fun resolveTenantId(tenantHint: String): String
}
