package tech.zhenbei.unilibs.dsl.validate

/**
 * 协议探针结果：文档封套头部信息。解析由探针实现自备（内核零依赖，不持 JSON 库），
 * 解析异常原样穿透、由 [DslJsonProtocolRule] 按探针自身消息收敛为协议层错误。
 */
class DslDocumentHead(val topLevelObject: Boolean, val schemaVersion: String?)
