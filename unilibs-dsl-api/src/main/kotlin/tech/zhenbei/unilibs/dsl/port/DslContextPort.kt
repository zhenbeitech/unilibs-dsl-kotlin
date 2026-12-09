package tech.zhenbei.unilibs.dsl.port

/**
 * 请求上下文端口（引擎 → 宿主方向）：宿主鉴权/身份过滤器填充的会话语义，
 * 引擎不直读宿主的会话模型。端口缺席 = 一律匿名（控制台端点由宿主前置
 * 过滤器兜底鉴权，引擎内核不重复鉴权）。
 */
interface DslContextPort {

    /** 控制台侧：当前会话的租户 id（宿主缺失登录态时抛宿主 401 语义异常） */
    fun requireTenantId(): String

    /** C 端侧：访客 actor id（USER 层登录态）；匿名返回 null */
    fun currentActorIdOrNull(): String?
}
