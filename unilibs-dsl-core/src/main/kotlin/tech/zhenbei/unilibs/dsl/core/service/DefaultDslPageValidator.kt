package tech.zhenbei.unilibs.dsl.core.service

import tech.zhenbei.unilibs.dsl.api.service.DslPageValidator

/**
 * [DslPageValidator] 默认实现：委托页面结构校验器（协议+结构分层编排，
 * 非法即 400 中文 reason 直达）。
 */
class DefaultDslPageValidator : DslPageValidator {

    override fun validate(pageJson: String) {
        tech.zhenbei.unilibs.dsl.core.service.validate.DslPageJsonValidator.parseValid(pageJson)
    }
}
