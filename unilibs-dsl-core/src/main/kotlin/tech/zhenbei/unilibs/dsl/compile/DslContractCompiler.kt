package tech.zhenbei.unilibs.dsl.compile

/**
 * 契约编译器（DSL → 标准契约）：第一个落地实现是 FSML 的
 * compileAnswerSchema（表单 DSL → 提交数据 JSON Schema 2020-12）。
 * 输入输出均为文档原文（JSON 字符串），内核不感知 schema 方言。
 */
fun interface DslContractCompiler {
    fun compile(content: String): String
}
