package tech.zhenbei.unilibs.dsl.validate

/**
 * 命令式规则的内核适配器：宿主校验器以 fail-fast 风格持有领域规则
 * （非法即抛异常，首条错误直达用户），本适配器把它包装成内核收集式
 * [DslDocumentRule]——抛出即该层失败，异常消息原样作为错误 reason。
 *
 * Java 侧用方法引用：`new FailFastDslRule(DslValidationLayer.PROTOCOL, V::checkProtocol)`。
 */
class FailFastDslRule(
    override val layer: DslValidationLayer,
    private val checker: FailFastCheck,
) : DslDocumentRule {

    /** Java 友好的 SAM：校验通过静默返回，失败抛任意异常（消息为用户可读 reason）；content 可为 null */
    fun interface FailFastCheck {
        fun check(content: String?)
    }

    override fun validate(content: String?): List<DslValidationError> =
        try {
            checker.check(content)
            emptyList()
        } catch (cause: Exception) {
            listOf(DslValidationError(layer, null, cause.message ?: cause.javaClass.simpleName))
        }
}
