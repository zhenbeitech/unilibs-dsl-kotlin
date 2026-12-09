package tech.zhenbei.unilibs.dsl.validate

/**
 * 分层校验执行器：按 PROTOCOL → STRUCTURE → SEMANTIC 逐层执行全部规则，
 * 任一层产出错误即短路（后层规则在前层未过时不该跑——它们的前提不成立）。
 */
class DslLayeredValidator(rules: List<DslDocumentRule>) {

    private val rulesByLayer: Map<DslValidationLayer, List<DslDocumentRule>> =
        DslValidationLayer.entries.associateWith { layer -> rules.filter { it.layer == layer } }

    fun validate(content: String?): DslValidationResult {
        val errors = mutableListOf<DslValidationError>()
        for (layer in DslValidationLayer.entries) {
            for (rule in rulesByLayer.getValue(layer)) {
                errors += rule.validate(content)
            }
            if (errors.any { it.layer == layer }) {
                return DslValidationResult(errors.toList())
            }
        }
        return DslValidationResult(errors.toList())
    }
}
