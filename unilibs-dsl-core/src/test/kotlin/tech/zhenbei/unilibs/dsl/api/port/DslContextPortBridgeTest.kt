package tech.zhenbei.unilibs.dsl.api.port

import org.junit.jupiter.api.Test

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy

/**
 * 租户特化端口 default 桥接契约：宿主 requireEnterpriseId 返回 null（未抛 401 语义异常）
 * 时必须按端口契约失败，不得桥接成字符串 "null" 充当租户 id 静默错数据。
 */
class DslContextPortBridgeTest {

    @Test
    fun requireTenantIdFailsOnNullEnterpriseInsteadOfProducingNullString() {
        val port = object : DslContextPort {
            override fun requireEnterpriseId(): Long? = null
            override fun currentUserUuidOrNull(): String? = null
        }
        assertThatThrownBy { port.requireTenantId() }
            .isInstanceOf(IllegalStateException::class.java)
            .hasMessageContaining("tenant context is required")
    }

    @Test
    fun requireTenantIdBridgesEnterpriseIdToString() {
        val port = object : DslContextPort {
            override fun requireEnterpriseId(): Long? = 7L
            override fun currentUserUuidOrNull(): String? = null
        }
        assertThat(port.requireTenantId()).isEqualTo("7")
    }
}
