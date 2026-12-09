package tech.zhenbei.unilibs.dsl.port

/**
 * 引擎事件标记接口：宿主事件实现本接口即获得 [DslEventPort] 发布资格。
 * 消费语义（AFTER_COMMIT、失败不拖挂主链路）由宿主适配器保证。
 */
interface DslEngineEvent

/**
 * 事件端口（引擎 → 宿主方向）：文档发布/提交等领域事件的出口。
 * 嵌入形态下通常适配为 Spring ApplicationEventPublisher。
 */
interface DslEventPort {
    fun publish(event: DslEngineEvent)
}
