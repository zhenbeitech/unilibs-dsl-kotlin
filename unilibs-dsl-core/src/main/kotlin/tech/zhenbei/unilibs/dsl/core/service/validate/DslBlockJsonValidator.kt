package tech.zhenbei.unilibs.dsl.core.service.validate

import tools.jackson.databind.JsonNode

/**
 * Block JSON 校验（原方案 §31：Block = 多 Node 的可复用组合，本体是节点子树）。
 * 子树规则与页面完全一致，直接包一层最小 Page 壳复用 [DslPageJsonValidator]——
 * 单一权威，不为 Block 另立一套校验语义。
 */
object DslBlockJsonValidator {

    /**
     * 校验并返回子树根节点；非法即 400（与页面校验同一错误面）。
     */
    @JvmStatic
    fun parseValid(blockJson: String?): JsonNode {
        if (blockJson == null || blockJson.isBlank()) {
            throw DslPageJsonValidator.badRequest("Block JSON 不能为空")
        }
        val wrapped = "{\"schemaVersion\":\"" + DslPageJsonValidator.SCHEMA_VERSION +
                "\",\"page\":{\"id\":\"block-wrapper\",\"name\":\"block\",\"root\":" + blockJson + "}}"
        val root = DslPageJsonValidator.parseValid(wrapped)
        val subtree = root.path("page").path("root")
        if (!subtree.isObject) {
            throw DslPageJsonValidator.badRequest("Block JSON 顶层必须是节点对象")
        }
        return subtree
    }
}
