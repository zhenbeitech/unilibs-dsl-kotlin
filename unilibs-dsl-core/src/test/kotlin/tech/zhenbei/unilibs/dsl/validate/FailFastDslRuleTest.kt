package tech.zhenbei.unilibs.dsl.validate

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class FailFastDslRuleTest {

    @Test
    fun `passing check yields no errors`() {
        val rule = FailFastDslRule(DslValidationLayer.PROTOCOL) { }
        assertTrue(rule.validate("{}").isEmpty())
    }

    @Test
    fun `thrown exception becomes single error with its message`() {
        val rule = FailFastDslRule(DslValidationLayer.STRUCTURE) {
            throw IllegalStateException("schemaVersion 必须为 1.0")
        }
        val errors = rule.validate("{}")
        assertEquals(1, errors.size)
        assertEquals(DslValidationLayer.STRUCTURE, errors[0].layer)
        assertEquals("schemaVersion 必须为 1.0", errors[0].message)
    }

    @Test
    fun `layered validator short-circuits on fail-fast protocol failure`() {
        val protocol = FailFastDslRule(DslValidationLayer.PROTOCOL) {
            throw IllegalStateException("协议坏")
        }
        var structureRan = false
        val structure = FailFastDslRule(DslValidationLayer.STRUCTURE) { structureRan = true }

        val result = DslLayeredValidator(listOf(protocol, structure)).validate("{}")

        assertEquals(listOf("协议坏"), result.errors.map { it.message })
        assertTrue(!structureRan)
    }
}
