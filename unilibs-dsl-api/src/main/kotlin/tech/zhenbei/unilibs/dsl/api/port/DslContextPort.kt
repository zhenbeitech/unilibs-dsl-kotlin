package tech.zhenbei.unilibs.dsl.api.port

/**
 * 请求上下文端口（引擎 → 宿主方向）：宿主鉴权/身份过滤器填充的会话语义，
 * 引擎不直读宿主的 LoginUserContext。宿主（组合根）注册适配器；端口缺席 =
 * 一律匿名（控制台端点由宿主前置过滤器兜底，引擎内核不重复鉴权）。
 *
 * <p>本端口是 unilibs-dsl 内核端口的租户特化视图：宿主以 Long enterpriseId
 * 说话，default 方法桥接内核的 String tenantId 契约——实现方只实现宿主方法。</p>
 */
interface DslContextPort : tech.zhenbei.unilibs.dsl.port.DslContextPort {

    /**
     * 控制台侧：当前员工会话的企业 id（宿主缺失登录态时抛宿主 401 语义异常）
     */
    fun requireEnterpriseId(): Long?

    /**
     * C 端侧：访客 C 端 user uuid（USER 层登录态）；匿名返回 null
     */
    fun currentUserUuidOrNull(): String?

    /**
     * 宿主实现返回 null（登录态缺席却未抛 401 语义异常）时按端口契约失败，
     * 不得桥接成字符串 "null" 充当租户 id 静默错数据。
     */
    override fun requireTenantId(): String =
        requireEnterpriseId()?.toString()
            ?: throw IllegalStateException("DslContextPort.requireEnterpriseId() returned null; tenant context is required")

    override fun currentActorIdOrNull(): String? = currentUserUuidOrNull()
}
