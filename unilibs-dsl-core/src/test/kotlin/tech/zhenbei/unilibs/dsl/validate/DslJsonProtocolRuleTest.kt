package tech.zhenbei.unilibs.dsl.validate

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DslJsonProtocolRuleTest {

    private val rule = DslJsonProtocolRule(
        domainWord = "表单",
        maxJsonLength = 8 * 1024,
        schemaVersion = "1.0",
        versionSuffix = "",
    ) { content -> DslDocumentHead(topLevelObject = content!!.startsWith("{"), schemaVersion = "1.0") }

    @Test
    fun `blank content yields blank message`() {
        assertEquals("表单 JSON 不能为空", rule.validate(null).single().message)
        assertEquals("表单 JSON 不能为空", rule.validate("  ").single().message)
    }

    @Test
    fun `oversize yields size limit message in KB`() {
        val error = rule.validate("x".repeat(8 * 1024 + 1)).single()
        assertEquals("表单 JSON 超过 8KB 上限", error.message)
    }

    @Test
    fun `non object top level yields object message`() {
        val arrayRule = DslJsonProtocolRule("页面", 1024, "1.0", "（协议升级须走 Migrator）") {
            DslDocumentHead(false, "1.0")
        }
        assertEquals("页面 JSON 顶层必须是对象", arrayRule.validate("[1]").single().message)
    }

    @Test
    fun `wrong version yields version message with suffix`() {
        val strict = DslJsonProtocolRule("页面", 1024, "1.0", "（协议升级须走 Migrator）") {
            DslDocumentHead(true, "0.9")
        }
        assertEquals("schemaVersion 必须为 1.0（协议升级须走 Migrator）", strict.validate("{}").single().message)
    }

    @Test
    fun `clean head passes`() {
        assertTrue(rule.validate("{\"schemaVersion\":\"1.0\"}").isEmpty())
    }

    @Test
    fun `probe exception message passes through verbatim`() {
        val picky = DslJsonProtocolRule("表单", 1024, "1.0") {
            throw IllegalStateException("表单 JSON 解析失败: 尾随 token")
        }
        assertEquals("表单 JSON 解析失败: 尾随 token", picky.validate("{}").single().message)
    }
}
