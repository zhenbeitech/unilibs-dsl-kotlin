package tech.zhenbei.unilibs.dsl.validate

/**
 * 校验分层（Layer 哲学，DVML/FSML 同款）：前层失败则后层不执行。
 */
enum class DslValidationLayer {
    /** Layer1 协议骨架：schemaVersion / 必备字段 / 可解析性 */
    PROTOCOL,

    /** Layer2 结构规则：id 唯一 / 引用存在 / 数量上限 */
    STRUCTURE,

    /** Layer3 语义约束：元素类型专有规则（枚举非空、边界值…） */
    SEMANTIC,
}
