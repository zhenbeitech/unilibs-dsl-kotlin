package tech.zhenbei.unilibs.dsl.autoconfigure

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.boot.autoconfigure.AutoConfigurations
import org.springframework.boot.test.context.runner.ApplicationContextRunner
import tech.zhenbei.unilibs.dsl.port.DslCachePort
import tech.zhenbei.unilibs.dsl.port.DslEngineEvent
import tech.zhenbei.unilibs.dsl.port.DslEventPort

class DslAutoConfigurationTest {

    private val contextRunner = ApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(DslAutoConfiguration::class.java))
        .withPropertyValues("unilibs.dsl.fsml.in-memory.enabled=true", "unilibs.dsl.dvml.in-memory.enabled=true")

    @Test
    fun `defaults bridge event port to spring and degrade cache to noop`() {
        contextRunner.run { context ->
            assertThat(context).hasSingleBean(DslEventPort::class.java)
            assertThat(context).hasSingleBean(DslCachePort::class.java)
            assertThat(context.getBean(DslEventPort::class.java)).isInstanceOf(SpringDslEventPort::class.java)
            assertThat(context.getBean(DslCachePort::class.java)).isInstanceOf(NoopDslCachePort::class.java)

            // 无监听器时发布即成功送达总线（no-op delivery），不抛异常
            context.getBean(DslEventPort::class.java).publish(object : DslEngineEvent {})
            assertThat(context.getBean(DslCachePort::class.java).get("any")).isNull()
        }
    }

    @Test
    fun `host provided beans override defaults`() {
        val customPort = object : DslEventPort {
            override fun publish(event: DslEngineEvent) = Unit
        }
        contextRunner
            .withBean("customDslEventPort", DslEventPort::class.java, java.util.function.Supplier { customPort })
            .run { context ->
                assertThat(context.getBean(DslEventPort::class.java)).isSameAs(customPort)
                assertThat(context).hasSingleBean(DslCachePort::class.java)
            }
    }

    @Test
    fun `tenant and context ports are never defaulted`() {
        contextRunner.run { context ->
            assertThat(context).doesNotHaveBean("dslTenantPort")
            assertThat(context).doesNotHaveBean("dslContextPort")
        }
    }

    @Test
    fun `unilibs dsl enabled false disables everything`() {
        contextRunner
            .withPropertyValues("unilibs.dsl.enabled=false")
            .run { context ->
                assertThat(context).doesNotHaveBean(DslEventPort::class.java)
                assertThat(context).doesNotHaveBean(DslCachePort::class.java)
            }
    }

    @Test
    fun `persistent form storage requires explicit transaction adapter`() {
        contextRunner.withBean(
            tech.zhenbei.unilibs.dsl.core.repository.DslFormRepository::class.java,
            java.util.function.Supplier { org.mockito.Mockito.mock(tech.zhenbei.unilibs.dsl.core.repository.DslFormRepository::class.java) },
        ).run { context ->
            assertThat(context).hasFailed()
            assertThat(context.startupFailure).hasStackTraceContaining("Persistent FSML repositories require a host DslFormUnitOfWork")
        }
    }

    @Test
    fun `missing form persistence never silently enables writable memory`() {
        ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(DslAutoConfiguration::class.java))
            .run { context -> assertThat(context).hasFailed() }
    }
}
