package tech.zhenbei.unilibs.dsl.core.service.validate

import tech.zhenbei.unilibs.dsl.api.form.FsmlFieldType

import org.junit.jupiter.api.Test
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy

class FsmlSchemaEnforcementTest {
    private val JSON = JsonMapper.builder().build()

    private fun field(type: String, version: Int): FsmlFieldType {
        return object : FsmlFieldType {
            override fun type(): String {
                return type
            }

            override fun version(): Int {
                return version
            }

            override fun descriptor(): JsonNode {
                return try {
                    JSON.readTree("""
                            {"label":"Code","answerType":"string","configSchema":{"type":"object",
                             "properties":{"prefix":{"type":"string","minLength":1}},"required":["prefix"],"additionalProperties":false},
                             "scaffold":{"config":{"prefix":"X"}},"designerProperties":[],"targets":["dom"]}
                            """)
                } catch (e: Exception) {
                    throw RuntimeException(e)
                }
            }

            override fun validateElement(element: JsonNode) {
            }

            override fun compileAnswerSchema(element: JsonNode): JsonNode {
                return JSON.createObjectNode().put("type", "string").put("pattern", "^X").put("maxLength", 3)
            }

            override fun validateAnswer(element: JsonNode, answer: JsonNode): List<String> {
                return listOf()
            }
        }
    }

    private fun element(config: String): JsonNode {
        return JSON.readTree("{\"id\":\"code\",\"type\":\"test-code\",\"label\":\"Code\",\"config\":" + config + "}")
    }

    @Test
    fun genericEngineEnforcesSchemaEvenWhenPluginHooksAreEmpty() {
        val registry = FsmlFieldRegistry(listOf(field("test-code", 1)))
        assertThatThrownBy { registry.compileAnswerProperty(element("{}")) }.hasMessageContaining("prefix")
        val e = element("{\"prefix\":\"X\"}")
        assertThat(registry.validateAnswer(e, JSON.readTree("\"BAD\""))).isNotEmpty()
        assertThat(registry.validateAnswer(e, JSON.readTree("\"X123\""))).isNotEmpty()
        assertThat(registry.validateAnswer(e, JSON.readTree("42"))).isNotEmpty()
        assertThat(registry.validateAnswer(e, JSON.readTree("\"X1\""))).isEmpty()
    }

    @Test
    fun builtinsCanEvolveWithoutReplacingVersionOne() {
        val registry = FsmlFieldRegistry(listOf(field("input", 2)))
        assertThat(registry.require(JSON.readTree("{\"type\":\"input\"}")).version()).isEqualTo(1)
        assertThat(registry.require(JSON.readTree("{\"type\":\"input\",\"fieldVersion\":2}")).version()).isEqualTo(2)
        assertThatThrownBy { FsmlFieldRegistry(listOf(field("input", 1))) }.isInstanceOf(IllegalArgumentException::class.java)
    }

    @Test
    fun builtinNumberAndMultichoiceFollowTheirCompiledSchema() {
        val registry = FsmlFieldRegistry.DEFAULT
        val number = JSON.readTree("{\"id\":\"n\",\"type\":\"number\",\"label\":\"N\"}")
        assertThat(registry.validateAnswer(number, JSON.readTree("true"))).isNotEmpty()
        assertThat(registry.validateAnswer(number, JSON.readTree("\"1\""))).isNotEmpty()
        val multi = JSON.readTree("{\"id\":\"m\",\"type\":\"multi-choice\",\"label\":\"M\",\"options\":[{\"value\":\"a\",\"label\":\"A\"}]}")
        assertThat(registry.validateAnswer(multi, JSON.readTree("[\"a\",\"a\"]"))).isNotEmpty()
    }
}
