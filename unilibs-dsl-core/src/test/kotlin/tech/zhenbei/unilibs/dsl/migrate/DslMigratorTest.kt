package tech.zhenbei.unilibs.dsl.migrate

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class DslMigratorTest {

    @Test
    fun `chains steps up to latest version`() {
        val migrator = DslMigrator(
            "1.2",
            listOf(
                DslMigrationStep("1.0", "1.1") { it.replace("old", "new") },
                DslMigrationStep("1.1", "1.2") { "$it+" },
            ),
        )

        assertEquals("""{"x":"new"}+""", migrator.migrate("""{"x":"old"}""", "1.0"))
    }

    @Test
    fun `already latest returns content untouched`() {
        val migrator = DslMigrator("1.2", listOf(DslMigrationStep("1.1", "1.2") { "$it!" }))
        val content = """{"v":1}"""
        assertEquals(content, migrator.migrate(content, "1.2"))
    }

    @Test
    fun `partial chain still works`() {
        val migrator = DslMigrator(
            "1.2",
            listOf(
                DslMigrationStep("1.0", "1.1") { it },
                DslMigrationStep("1.1", "1.2") { "$it!" },
            ),
        )
        assertEquals("""{"v":1}!""", migrator.migrate("""{"v":1}""", "1.1"))
    }

    @Test
    fun `missing step fails at construction`() {
        assertThrows(IllegalArgumentException::class.java) {
            DslMigrator("1.3", listOf(DslMigrationStep("1.0", "1.1") { it }))
        }
    }

    @Test
    fun `migrating from unknown version throws at runtime`() {
        val migrator = DslMigrator("1.1", listOf(DslMigrationStep("1.0", "1.1") { it }))
        assertThrows(DslMigrationException::class.java) {
            migrator.migrate("{}", "0.9")
        }
    }
}
