package tech.zhenbei.unilibs.dsl.migrate

/**
 * schemaVersion 升级器：注册连续的迁移步链，把任意历史版本的文档
 * 逐步迁移到 [latestVersion]。同版本原样返回；链断档即构造期失败（开发期暴露）。
 */
class DslMigrator(
    val latestVersion: String,
    steps: List<DslMigrationStep>,
) {
    private val chain: Map<String, DslMigrationStep> = steps.associateBy { it.fromVersion }

    init {
        steps.forEach { step ->
            val reachable = step.toVersion == latestVersion || chain.containsKey(step.toVersion)
            require(reachable) {
                "broken migration chain: ${step.fromVersion} -> ${step.toVersion} 无法继续走到 $latestVersion"
            }
        }
    }

    fun migrate(content: String, fromSchemaVersion: String): String {
        if (fromSchemaVersion == latestVersion) return content
        var current = fromSchemaVersion
        var result = content
        val applied = mutableSetOf<String>()
        while (current != latestVersion) {
            val step = chain[current] ?: throw DslMigrationException("no migration step from schemaVersion $current")
            check(applied.add(step.fromVersion)) { "migration cycle detected at ${step.fromVersion}" }
            result = step.transform(result)
            current = step.toVersion
        }
        return result
    }
}

class DslMigrationException(message: String) : RuntimeException(message)
