package tech.zhenbei.unilibs.dsl.core.service.validate

import tech.zhenbei.unilibs.dsl.api.domain.req.DslPagePatchReq

import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import tools.jackson.databind.node.ArrayNode
import tools.jackson.databind.node.ObjectNode

import java.util.ArrayList

/**
 * Patch applier（原方案 §43/§44：AI 第一阶段只允许 add/remove/replace/move）。
 * 指针白名单参数化（spec 2026-09-15 收尾账本④）：页面策略限定 /page/root 子树
 * 与 /theme——身份字段（schemaVersion/page.id/page.name）不可被 AI 触碰；
 * 其他 DSL（如表单线 patch）传自己的白名单复用同一机制，不用复制本类。
 * 应用后仍须过对应 profile 的 parseValid。
 */
object DslPagePatchApplier {

    private val JSON: JsonMapper = JsonMapper.builder().findAndAddModules().build()

    private const val MAX_OPS = 100
    private val ALLOWED_PREFIXES: List<String> = listOf("/page/root", "/theme")

    /**
     * 页面默认策略：就地应用（指针限定 /page/root 子树与 /theme，文案与历史逐字一致）
     */
    @JvmStatic
    fun apply(document: ObjectNode, ops: List<DslPagePatchReq.PatchOpReq>?): List<String> {
        return apply(document, ops, ALLOWED_PREFIXES, "仅允许 /page/root 子树与 /theme")
    }

    /**
     * 白名单参数化的就地应用；任一 op 失败即中止（前面的 op 已生效，
     * 调用方失败时弃用本次文档即可）。
     *
     * @param allowedPrefixes 允许的指针前缀（页面协议语义归调用方，机制不感知）
     * @param scopeLabel      越权提示文案中的范围描述
     */
    @JvmStatic
    fun apply(document: ObjectNode, ops: List<DslPagePatchReq.PatchOpReq>?,
              allowedPrefixes: List<String>, scopeLabel: String): List<String> {
        val errors = ArrayList<String>()
        if (ops == null || ops.isEmpty()) {
            errors.add("Patch 缺少 ops 或为空")
            return errors
        }
        if (ops.size > MAX_OPS) {
            errors.add("单次 Patch 操作数超过 $MAX_OPS")
            return errors
        }
        for (index in ops.indices) {
            val operation = ops[index]
            val tag = "ops[$index]"
            if (operation == null || operation.path == null || operation.path!!.isBlank()) {
                errors.add("$tag: 缺少 path")
                continue
            }
            if (!pointerAllowed(operation.path!!, allowedPrefixes)) {
                errors.add("$tag: 指针越权（$scopeLabel）: " + operation.path)
                continue
            }
            if (operation.to != null && !pointerAllowed(operation.to!!, allowedPrefixes)) {
                errors.add("$tag: 目标指针越权: " + operation.to)
                continue
            }
            val op = operation.op ?: ""
            when (op) {
                "add" -> applyAdd(document, tag, asNode(operation), errors)
                "replace" -> applyReplace(document, tag, asNode(operation), errors)
                "remove" -> applyRemove(document, tag, operation, errors)
                "move" -> applyMove(document, tag, operation, errors)
                else -> errors.add("$tag: op 不在白名单（add/remove/replace/move）: $op")
            }
        }
        return errors
    }

    /**
     * HTTP 层 value 是 Object（Map/原始值），统一转成 jackson-2 JsonNode
     */
    private fun asNode(operation: DslPagePatchReq.PatchOpReq): DslPagePatchReq.PatchOpReq {
        if (operation.value == null) {
            return DslPagePatchReq.PatchOpReq(operation.op, operation.path, null, operation.to)
        }
        return DslPagePatchReq.PatchOpReq(operation.op, operation.path, JSON.valueToTree(operation.value), operation.to)
    }

    private fun pointerAllowed(path: String, allowedPrefixes: List<String>): Boolean {
        return allowedPrefixes.stream().anyMatch { prefix -> path == prefix || path.startsWith(prefix + "/") }
    }

    private fun unescape(segment: String): String {
        return segment.replace("~1", "/").replace("~0", "~")
    }

    /**
     * 定位父容器；add 时 missingChildren 允许创建缺失的中间对象（限定叶子级新增）
     */
    private fun navigate(root: JsonNode, pointer: String, segments: MutableList<String>, errors: MutableList<String>,
                         tag: String, createMissingObjects: Boolean): JsonNode? {
        var cursor: JsonNode = root
        var i = 1
        while (i < pointer.length) {
            val end = pointer.indexOf('/', i)
            val raw = if (end == -1) pointer.substring(i) else pointer.substring(i, end)
            val segment = unescape(raw)
            segments.add(segment)
            i = if (end == -1) pointer.length else end + 1
            if (i >= pointer.length) {
                break // 最后一段交给操作语义处理
            }
            cursor = descend(cursor, segment, tag, errors, createMissingObjects) ?: return null
        }
        return cursor
    }

    private fun descend(cursor: JsonNode, segment: String, tag: String, errors: MutableList<String>,
                        createMissingObjects: Boolean): JsonNode? {
        if (cursor is ArrayNode) {
            val index = try {
                segment.toInt()
            } catch (exception: NumberFormatException) {
                errors.add("$tag: 数组下标非法: $segment")
                return null
            }
            if (index < 0 || index >= cursor.size()) {
                errors.add("$tag: 数组下标越界: $segment")
                return null
            }
            return cursor.get(index)
        }
        if (cursor is ObjectNode) {
            var next = cursor.get(segment)
            if (next == null) {
                if (createMissingObjects) {
                    next = cursor.putObject(segment)
                } else {
                    errors.add("$tag: 路径不存在: $segment")
                    return null
                }
            }
            return next
        }
        errors.add("$tag: 路径穿越非容器节点: $segment")
        return null
    }

    private fun applyAdd(root: ObjectNode, tag: String, operation: DslPagePatchReq.PatchOpReq, errors: MutableList<String>) {
        val valueNode = asNode(operation).value as? JsonNode
        if (valueNode == null || valueNode.isMissingNode) {
            errors.add("$tag: add 缺少 value")
            return
        }
        val segments = ArrayList<String>()
        val parent = navigate(root, operation.path!!, segments, errors, tag, true)
        if (parent == null) {
            return
        }
        val leaf = if (segments.isEmpty()) null else segments[segments.size - 1]
        if (parent is ArrayNode) {
            if (leaf == null || "-" == leaf) {
                parent.add(valueNode)
                return
            }
            try {
                val index = leaf.toInt()
                if (index < 0 || index > parent.size()) {
                    errors.add("$tag: 数组插入位越界: $leaf")
                    return
                }
                parent.insert(index, valueNode)
                return
            } catch (exception: NumberFormatException) {
                errors.add("$tag: 数组下标非法: $leaf")
                return
            }
        }
        if (parent is ObjectNode && leaf != null && leaf.isNotEmpty()) {
            parent.set(leaf, valueNode)
            return
        }
        errors.add("$tag: add 目标非法: " + operation.path)
    }

    private fun applyReplace(root: ObjectNode, tag: String, operation: DslPagePatchReq.PatchOpReq, errors: MutableList<String>) {
        val valueNode = asNode(operation).value as? JsonNode
        if (valueNode == null || valueNode.isMissingNode) {
            errors.add("$tag: replace 缺少 value")
            return
        }
        val segments = ArrayList<String>()
        val parent = navigate(root, operation.path!!, segments, errors, tag, false)
        if (parent == null) {
            return
        }
        val leaf = if (segments.isEmpty()) null else segments[segments.size - 1]
        if (parent is ObjectNode && leaf != null && parent.has(leaf)) {
            parent.set(leaf, valueNode)
            return
        }
        if (parent is ArrayNode && leaf != null) {
            try {
                val index = leaf.toInt()
                if (index < 0 || index >= parent.size()) {
                    errors.add("$tag: 数组下标越界: $leaf")
                    return
                }
                parent.set(index, valueNode)
                return
            } catch (exception: NumberFormatException) {
                errors.add("$tag: 数组下标非法: $leaf")
                return
            }
        }
        errors.add("$tag: replace 目标不存在: " + operation.path)
    }

    private fun applyRemove(root: ObjectNode, tag: String, operation: DslPagePatchReq.PatchOpReq, errors: MutableList<String>) {
        val segments = ArrayList<String>()
        val parent = navigate(root, operation.path!!, segments, errors, tag, false)
        if (parent == null) {
            return
        }
        val leaf = if (segments.isEmpty()) null else segments[segments.size - 1]
        if (parent is ObjectNode && leaf != null && parent.has(leaf)) {
            parent.remove(leaf)
            return
        }
        if (parent is ArrayNode && leaf != null) {
            try {
                val index = leaf.toInt()
                if (index < 0 || index >= parent.size()) {
                    errors.add("$tag: 数组下标越界: $leaf")
                    return
                }
                parent.remove(index)
                return
            } catch (exception: NumberFormatException) {
                errors.add("$tag: 数组下标非法: $leaf")
                return
            }
        }
        errors.add("$tag: remove 目标不存在: " + operation.path)
    }

    private fun applyMove(root: ObjectNode, tag: String, operation: DslPagePatchReq.PatchOpReq, errors: MutableList<String>) {
        if (operation.to == null || operation.to!!.isBlank()) {
            errors.add("$tag: move 缺少 to")
            return
        }
        val moving = root.at(operation.path)
        if (moving.isMissingNode) {
            errors.add("$tag: move 源不存在: " + operation.path)
            return
        }
        applyRemove(root, tag, operation, errors)
        applyAdd(root, tag,
                DslPagePatchReq.PatchOpReq("add", operation.to, moving, null), errors)
    }
}
