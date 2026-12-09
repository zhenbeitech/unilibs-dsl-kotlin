package tech.zhenbei.unilibs.dsl.validate

/**
 * 协议探针（Java 友好 SAM）：解析文档原文并提取封套头部。实现只需一行
 * readTree + 顶层/版本取值；解析失败的异常消息（含方言细节）原样穿透。
 */
fun interface DslJsonProbe {
    fun probe(content: String?): DslDocumentHead
}
