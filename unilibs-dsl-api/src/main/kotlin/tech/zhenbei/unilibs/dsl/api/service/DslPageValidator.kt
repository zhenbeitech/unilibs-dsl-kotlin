package tech.zhenbei.unilibs.dsl.api.service

/**
 * DVML 页面文档权威校验（业务域消费引擎的窄契约）：页面 JSON 结构规则归引擎
 * 所有，业务域不得自建第二套。非法文档以 400 语义拒绝，首条错误为中文可读原因。
 */
interface DslPageValidator {

    /**
     * 校验通过静默返回；非法抛 400 语义异常
     */
    fun validate(pageJson: String)
}
