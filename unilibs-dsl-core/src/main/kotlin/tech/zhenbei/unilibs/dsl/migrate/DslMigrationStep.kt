package tech.zhenbei.unilibs.dsl.migrate

/**
 * 一步迁移：`fromVersion` 文档 → `toVersion` 文档。step 只做向前单步变换，
 * 链式连续性由 [DslMigrator] 构造期校验。
 */
class DslMigrationStep(
    val fromVersion: String,
    val toVersion: String,
    val transform: (String) -> String,
)
