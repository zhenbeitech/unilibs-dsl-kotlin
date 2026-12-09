package tech.zhenbei.unilibs.dsl.validate

/**
 * 分层校验结果：errors 按 层→规则 顺序聚合，任一层失败即停止收集后层。
 */
data class DslValidationResult(val errors: List<DslValidationError>) {
    val isValid: Boolean get() = errors.isEmpty()

    /** 宿主保存/发布前调用：失败时抛出携带全部错误的异常 */
    fun requireValid() {
        if (!isValid) throw DslValidationException(errors)
    }
}

/** 校验失败异常：errors 为首个失败层及之前的全部错误 */
class DslValidationException(val errors: List<DslValidationError>) :
    RuntimeException("DSL validation failed: ${errors.joinToString("; ") { "${it.layer}${it.path?.let { p -> "[$p]" } ?: ""} ${it.message}" }}")
