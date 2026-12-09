package tech.zhenbei.unilibs.dsl.validate

/**
 * 协议档案（profile）提供的单条校验规则：声明所属层 + 对文档原文求值。
 * 内核不解析 JSON——解析与取值由规则实现自备（host 侧通常注入各自 parser）。
 */
interface DslDocumentRule {
    val layer: DslValidationLayer

    /**
     * @param content 文档原文；null = 宿主原样透传的空输入，是否可接受由
     * 协议层规则决定（fail-fast 宿主的「不能为空」检查即协议规则的一部分）
     * @return 本规则发现的错误；空列表 = 通过
     */
    fun validate(content: String?): List<DslValidationError>
}
