package tech.zhenbei.unilibs.dsl.api.port

/**
 * 租户解析端口（引擎 → 宿主方向的最小边界）：C 端公开读取凭 enterpriseUuid
 * 定位企业。宿主（组合根）注册适配器；引擎不感知任何宿主模块。
 *
 * <p>契约：未命中抛 [java.util.NoSuchElementException]；适配器还须保证
 * 宿主租户服务缺席时抛 503 语义（引擎侧对 null 返回值兜底同语义）。</p>
 *
 * <p>本端口是 unilibs-dsl 内核端口的租户特化视图：宿主以 Long enterpriseId
 * 说话，default 方法桥接内核的 String tenantId 契约——实现方只实现宿主方法。</p>
 */
interface DslTenantPort : tech.zhenbei.unilibs.dsl.port.DslTenantPort {

    fun resolveEnterpriseId(enterpriseUuid: String): Long?

    override fun resolveTenantId(tenantHint: String): String = resolveEnterpriseId(tenantHint).toString()
}
