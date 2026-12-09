package tech.zhenbei.unilibs.dsl.validate

/**
 * Layer1 协议封套规则（机制）：任何 schema 驱动 DSL 的通用头部守卫——
 * 非空 / 大小上限 / 顶层对象 / schemaVersion 匹配。领域结构（元素、节点树）
 * 是 profile 的事，本规则只认封套。
 *
 * 错误文案模板（{domain} = [domainWord]）逐字面向最终用户：
 * `{domain} JSON 不能为空` / `{domain} JSON 超过 {n}KB 上限` /
 * `{domain} JSON 顶层必须是对象` / `schemaVersion 必须为 {v}[{versionSuffix}]`。
 * 探针解析异常按其自身消息收敛（方言细节由实现方表述）。
 */
class DslJsonProtocolRule(
    private val domainWord: String,
    private val maxJsonLength: Int,
    private val schemaVersion: String,
    private val versionSuffix: String = "",
    private val probe: DslJsonProbe,
) : DslDocumentRule {

    override val layer: DslValidationLayer = DslValidationLayer.PROTOCOL

    override fun validate(content: String?): List<DslValidationError> {
        if (content == null || content.isBlank()) {
            return err("${domainWord} JSON 不能为空")
        }
        if (content.length > maxJsonLength) {
            return err("${domainWord} JSON 超过 ${maxJsonLength / 1024}KB 上限")
        }
        val head = try {
            probe.probe(content)
        } catch (cause: Exception) {
            return err(cause.message ?: "${domainWord} JSON 解析失败")
        }
        if (!head.topLevelObject) {
            return err("${domainWord} JSON 顶层必须是对象")
        }
        if (head.schemaVersion != schemaVersion) {
            return err("schemaVersion 必须为 $schemaVersion$versionSuffix")
        }
        return emptyList()
    }

    private fun err(message: String) = listOf(DslValidationError(layer, null, message))
}
