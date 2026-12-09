package tech.zhenbei.unilibs.dsl.autoconfigure

import org.springframework.context.ApplicationEventPublisher
import tech.zhenbei.unilibs.dsl.port.DslEngineEvent
import tech.zhenbei.unilibs.dsl.port.DslEventPort

/**
 * 事件端口适配器（嵌入形态默认实现）：桥接到宿主 Spring 事件总线。
 * AFTER_COMMIT / 失败不拖挂主链路等语义由宿主监听方（@TransactionalEventListener）兑现。
 */
class SpringDslEventPort(private val publisher: ApplicationEventPublisher) : DslEventPort {

    override fun publish(event: DslEngineEvent) {
        publisher.publishEvent(event)
    }
}
