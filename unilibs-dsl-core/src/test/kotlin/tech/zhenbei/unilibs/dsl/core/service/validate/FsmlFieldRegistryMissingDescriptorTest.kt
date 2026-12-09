package tech.zhenbei.unilibs.dsl.core.service.validate

import tech.zhenbei.unilibs.dsl.api.form.FsmlFieldType
import tools.jackson.databind.JsonNode

import org.junit.jupiter.api.Test

import org.assertj.core.api.Assertions.assertThatThrownBy

/**
 * 宿主自定义字段类型 descriptor 缺席时注册期给出可定位错误（Spring 装配期 NPE 防线）。
 */
class FsmlFieldRegistryMissingDescriptorTest {

    @Test
    fun missingDescriptorFailsRegistrationWithFieldName() {
        assertThatThrownBy { FsmlFieldRegistry(listOf(NoDescriptorField)) }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessageContaining("Missing FSML descriptor: custom-widget")
    }

    private object NoDescriptorField : FsmlFieldType {
        override fun type(): String = "custom-widget"
        override fun version(): Int = 1
        override fun descriptor(): JsonNode? = null
        override fun validateElement(element: JsonNode) {
        }

        override fun compileAnswerSchema(element: JsonNode): JsonNode? = null

        override fun validateAnswer(element: JsonNode, answer: JsonNode): List<String> = listOf()
    }
}
