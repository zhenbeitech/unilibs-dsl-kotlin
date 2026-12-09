package tech.zhenbei.unilibs.dsl.validate

/**
 * 一条校验错误：出错的层 + 文档内路径（可空）+ 人话消息。
 * 消息面向最终用户（宿主 400 reason 直接透出），写清楚"哪里、为什么"。
 */
data class DslValidationError(
    val layer: DslValidationLayer,
    val path: String? = null,
    val message: String,
)
