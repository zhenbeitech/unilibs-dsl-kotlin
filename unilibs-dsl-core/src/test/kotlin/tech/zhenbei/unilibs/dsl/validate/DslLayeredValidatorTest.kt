package tech.zhenbei.unilibs.dsl.validate

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DslLayeredValidatorTest {

    private class Rule(
        override val layer: DslValidationLayer,
        private val errors: List<DslValidationError> = emptyList(),
        val hits: MutableList<Int> = mutableListOf(),
    ) : DslDocumentRule {
        override fun validate(content: String?): List<DslValidationError> {
            hits += 1
            return errors
        }
    }

    @Test
    fun `all layers run in order when clean`() {
        val protocol = Rule(DslValidationLayer.PROTOCOL)
        val structure = Rule(DslValidationLayer.STRUCTURE)
        val semantic = Rule(DslValidationLayer.SEMANTIC)

        val result = DslLayeredValidator(listOf(semantic, protocol, structure)).validate("{}")

        assertTrue(result.isValid)
        assertEquals(listOf(1), protocol.hits)
        assertEquals(listOf(1), structure.hits)
        assertEquals(listOf(1), semantic.hits)
    }

    @Test
    fun `structure failure short-circuits semantic layer`() {
        val structure = Rule(
            DslValidationLayer.STRUCTURE,
            listOf(DslValidationError(DslValidationLayer.STRUCTURE, "pages[0]", "元素 id 重复")),
        )
        val semantic = Rule(DslValidationLayer.SEMANTIC)

        val result = DslLayeredValidator(listOf(structure, semantic)).validate("{}")

        assertTrue(!result.isValid)
        assertEquals(1, result.errors.size)
        // 语义层规则在结构层失败时不应执行
        assertTrue(semantic.hits.isEmpty())
    }

    @Test
    fun `errors aggregate within same layer`() {
        val rule1 = Rule(
            DslValidationLayer.STRUCTURE,
            listOf(DslValidationError(DslValidationLayer.STRUCTURE, "a", "错误一")),
        )
        val rule2 = Rule(
            DslValidationLayer.STRUCTURE,
            listOf(DslValidationError(DslValidationLayer.STRUCTURE, "b", "错误二")),
        )

        val result = DslLayeredValidator(listOf(rule1, rule2)).validate("{}")

        assertEquals(2, result.errors.size)
        assertEquals(listOf("错误一", "错误二"), result.errors.map { it.message })
    }

    @Test
    fun `requireValid throws with all errors in message`() {
        val validator = DslLayeredValidator(
            listOf(
                Rule(
                    DslValidationLayer.PROTOCOL,
                    listOf(
                        DslValidationError(
                            DslValidationLayer.PROTOCOL,
                            path = null,
                            message = "schemaVersion 缺失"
                        )
                    ),
                ),
            ),
        )
        val ex = org.junit.jupiter.api.Assertions.assertThrows(DslValidationException::class.java) {
            validator.validate("{}").requireValid()
        }
        assertEquals(1, ex.errors.size)
        assertTrue(ex.message!!.contains("schemaVersion 缺失"))
    }
}
