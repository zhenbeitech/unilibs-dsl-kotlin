package tech.zhenbei.unilibs.dsl.core.service.validate

import tech.zhenbei.unilibs.rest.problem.ProblemException
import tech.zhenbei.unilibs.dsl.api.support.DslExceptions
import tech.zhenbei.unilibs.dsl.validate.DslDocumentHead
import tech.zhenbei.unilibs.dsl.validate.DslJsonProtocolRule
import tech.zhenbei.unilibs.dsl.validate.DslLayeredValidator
import tech.zhenbei.unilibs.dsl.validate.DslValidationLayer
import tech.zhenbei.unilibs.dsl.validate.FailFastDslRule

import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper

import java.util.HashSet
import java.util.regex.Pattern

/**
 * FSML v1.0 服务端结构校验（权威，Layer1/2/3；与 @unilibs/form-schema validateFormDsl
 * 同语义，原方案 §39「永远不能信任前端验证」）。错误一律 400 中文 reason。
 *
 * 设计标准见 docs/superpowers/specs/2026-09-12-form-engine-design.md：
 * 提交数据契约 = 编译产物为标准 JSON Schema 2020-12（TS 侧 compileAnswerSchema）。
 */
object DslFormJsonValidator {

    const val SCHEMA_VERSION = "1.0"
    const val MAX_PAGES = 10
    const val MAX_ELEMENTS_PER_PAGE = 50
    const val MAX_JSON_LENGTH = 128 * 1024
    private const val MAX_NAME = 64
    private val NODE_ID: Pattern = Pattern.compile("^(?:[a-z][a-z0-9-]{0,62}|[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12})$")
    private val CHOICE_TYPES: Set<String> = setOf("single-choice", "multi-choice", "dropdown", "image-choice")
    private val LOGIC_OPS: Set<String> = setOf("eq", "ne", "in", "notIn")

    /**
     * input 元素语义标记白名单（联系方式抽取用，fsml-lead-capture）
     */
    private val INPUT_KIND: Pattern = Pattern.compile("^[a-z][a-z0-9._-]{0,63}$")

    /**
     * FSML V2 边界（spec 2026-09-17 §一）
     */
    private val URL_PREFIX: Pattern = Pattern.compile("^https?://")
    private val LOCALE_KEY: Pattern = Pattern.compile("^[a-z]{2,8}(-[A-Za-z0-9]{2,8})?$")

    private val JSON: JsonMapper = JsonMapper.builder()
            .findAndAddModules()
            .enable(tools.jackson.databind.DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .build()

    /**
     * 结构校验并返回根节点；非法即 400。分层编排走 unilibs-dsl 内核：
     * Layer1 协议封套走内核 [DslJsonProtocolRule]（非空/大小/顶层对象/
     * schemaVersion，文案模板由内核逐字保真）失败即短路，Layer2 结构/语义
     * （[checkStructure]，单遍 fail-fast 保持首错顺序，物料级语义拆分
     * 留待多遍化再分层）。首条错误原文直达用户，与历史行为逐字一致。
     */
    @JvmStatic
    fun parseValid(formJson: String?): JsonNode {
        return parseValid(formJson, FsmlFieldRegistry.DEFAULT)
    }

    @JvmStatic
    fun parseValid(formJson: String?, registry: FsmlFieldRegistry): JsonNode {
        val rootRef = arrayOfNulls<JsonNode>(1)
        val result = DslLayeredValidator(
                listOf(
                        DslJsonProtocolRule(
                                "表单", MAX_JSON_LENGTH, SCHEMA_VERSION, "",
                        ) { json: String? ->
                                rootRef[0] = readTree(json!!)
                                DslDocumentHead(
                                        rootRef[0]!!.isObject,
                                        rootRef[0]!!.path("schemaVersion").asText(null))
                        },
                        FailFastDslRule(DslValidationLayer.STRUCTURE) { json: String? -> checkStructure(json!!, registry) },
                ),
        ).validate(formJson)
        if (!result.isValid) {
            throw badRequest(result.errors[0].message)
        }
        return rootRef[0]!!
    }

    /**
     * Layer2 结构规则：form 骨架 + 页/元素结构与类型语义 + logic 引用（单遍 fail-fast）。
     */
    @JvmStatic
    internal fun checkStructure(formJson: String, registry: FsmlFieldRegistry) {
        val root = readTree(formJson)
        val form = root.path("form")
        if (!form.isObject || form.path("id").asText("").isBlank() || form.path("formKey").asText("").isBlank()) {
            throw badRequest("form.id / form.formKey 缺失")
        }
        val name = form.path("name").asText("")
        if (name.isBlank() || name.length > MAX_NAME) {
            throw badRequest("form.name 须为 1-" + MAX_NAME + " 字")
        }
        val pages = root.path("pages")
        if (!pages.isArray || pages.isEmpty || pages.size() > MAX_PAGES) {
            throw badRequest("pages 须为 1-" + MAX_PAGES + " 页")
        }
        val seenElementIds = HashSet<String>()
        val choiceElementIds = HashSet<String>()
        val allElementIds = HashSet<String>()
        for (page in pages) {
            if (!page.isObject || page.path("id").asText("").isBlank()) {
                throw badRequest("page.id 缺失")
            }
            val elements = page.path("elements")
            if (!elements.isArray || elements.isEmpty || elements.size() > MAX_ELEMENTS_PER_PAGE) {
                throw badRequest("每页 elements 须为 1-" + MAX_ELEMENTS_PER_PAGE + " 个")
            }
            for (element in elements) {
                validateElement(element, seenElementIds, choiceElementIds, allElementIds, registry)
            }
        }
        validateLogic(root.path("logic"), allElementIds, choiceElementIds)
        // Identical envelope constraints in Java and TypeScript, including custom fields.
        DslFormJsonValidator::class.java.getResourceAsStream("/fsml/form-dsl.schema.json").use { stream ->
            val issues = FsmlJsonSchema.validate(JSON.readTree(stream), root)
            if (issues.isNotEmpty()) throw badRequest(issues.joinToString("; "))
        }
    }

    /**
     * 默认空表单（与前端 normalize 产物同形）
     */
    @JvmStatic
    fun emptyFormJson(name: String): String {
        val root = JSON.createObjectNode()
        root.put("schemaVersion", SCHEMA_VERSION)
        val form = root.putObject("form")
        form.put("id", "form")
        form.put("formKey", "form")
        form.put("name", name)
        val page = root.putArray("pages").addObject()
        page.put("id", "page-1")
        page.putArray("elements")
        return root.toString()
    }

    private fun validateElement(element: JsonNode, seenElementIds: MutableSet<String>,
                                choiceElementIds: MutableSet<String>, allElementIds: MutableSet<String>, registry: FsmlFieldRegistry) {
        val id = element.path("id").asText(null)
        if (id == null || !NODE_ID.matcher(id).matches()) {
            throw badRequest("元素 id 非法（小写字母/数字/中划线）: " + element.path("id").asText(""))
        }
        if (!seenElementIds.add(id)) {
            throw badRequest("元素 id 重复: $id")
        }
        allElementIds.add(id)
        val type = element.path("type").asText(null)
        registry.require(element)
        if (element.has("config") && !element.path("config").isObject) throw badRequest("config 须为对象")
        if (element.path("label").asText("").isBlank()) {
            throw badRequest("元素 $id label 缺失")
        }
        if (CHOICE_TYPES.contains(type)) choiceElementIds.add(id)
        try {
            registry.validateElement(element)
        } catch (failure: IllegalArgumentException) {
            throw badRequest("元素 $id: " + failure.message)
        }
    }

    @JvmStatic
    internal fun validateBuiltinElement(element: JsonNode) {
        val id = element.path("id").asText()
        val type = element.path("type").asText()
        if (element.has("config") && !element.path("config").isEmpty)
            throw badRequest("内置字段不接受 config 扩展属性")
        if (CHOICE_TYPES.contains(type)) {
            val options = element.path("options")
            if ("image-choice" == type) {
                if (!options.isArray || options.isEmpty || options.size() > 20) {
                    throw badRequest("image-choice 元素 $id 须有 1-20 个 options")
                }
            } else if (!options.isArray || options.isEmpty || options.size() > 50) {
                throw badRequest("选择类元素 $id 须有 1-50 个 options")
            }
            val values = HashSet<String>()
            for (option in options) {
                val value = option.path("value").asText("")
                if (value.isBlank() || !values.add(value)) {
                    throw badRequest("选择类元素 $id options value 空或重复")
                }
                // V2 option.imageUrl：可选，http/https ≤256（image-choice 主用；既有选择类放行）
                val imageUrl = option.path("imageUrl")
                if (!imageUrl.isMissingNode && !imageUrl.isNull
                        && (!imageUrl.isTextual || imageUrl.asText().length > 256
                                || !URL_PREFIX.matcher(imageUrl.asText()).find())) {
                    throw badRequest("选择类元素 $id option imageUrl 须为 http/https 且不超过 256 字")
                }
            }
        }
        if ("file-upload" == type) {
            val accept = element.path("accept")
            if (!accept.isMissingNode && !accept.isNull
                    && (!accept.isArray || accept.isEmpty || accept.size() > 10 || !textItemsWithin(accept, -1))) {
                throw badRequest("file-upload 元素 $id accept 须为 1-10 项的非空字符串")
            }
            val maxSizeMb = element.path("maxSizeMb")
            if (!maxSizeMb.isMissingNode && !maxSizeMb.isNull
                    && (!maxSizeMb.isNumber || maxSizeMb.asDouble() < 1 || maxSizeMb.asDouble() > 50)) {
                throw badRequest("file-upload 元素 $id maxSizeMb 须为 1-50")
            }
            val maxCount = element.path("maxCount")
            if (!maxCount.isMissingNode && !maxCount.isNull
                    && ((!maxCount.isNumber || maxCount.asDouble() != maxCount.asInt().toDouble()) || maxCount.asInt() < 1 || maxCount.asInt() > 5)) {
                throw badRequest("file-upload 元素 $id maxCount 须为 1-5")
            }
        }
        if ("matrix" == type) {
            val rows = element.path("rows")
            if (rows.isMissingNode || rows.isNull) {
                throw badRequest("matrix 元素 $id 缺少 rows")
            }
            if (!rows.isArray || rows.isEmpty || rows.size() > 20 || !textItemsWithin(rows, 32)) {
                throw badRequest("matrix 元素 $id rows 须为 1-20 项、每项 1-32 字")
            }
            val columns = element.path("columns")
            if (columns.isMissingNode || columns.isNull) {
                throw badRequest("matrix 元素 $id 缺少 columns")
            }
            if (!columns.isArray || columns.isEmpty || columns.size() > 10 || !textItemsWithin(columns, 32)) {
                throw badRequest("matrix 元素 $id columns 须为 1-10 项、每项 1-32 字")
            }
        }
        // V2 多语言：元素级 labelI18n（键 locale pattern、值 1-50 非空、≤8 条；label 兜底语义不变）
        val labelI18n = element.path("labelI18n")
        if (!labelI18n.isMissingNode && !labelI18n.isNull) {
            if (!labelI18n.isObject) {
                throw badRequest("元素 $id labelI18n 须为对象")
            }
            if (labelI18n.size() > 8) {
                throw badRequest("元素 $id labelI18n 最多 8 条")
            }
            val locales = labelI18n.propertyNames().iterator()
            while (locales.hasNext()) {
                val locale = locales.next()
                if (!LOCALE_KEY.matcher(locale).matches()) {
                    throw badRequest("元素 $id labelI18n locale 键非法: $locale")
                }
                val text = labelI18n.get(locale)
                if (!text.isTextual || text.asText().isEmpty() || text.asText().length > 50) {
                    throw badRequest("元素 $id labelI18n 值须为 1-50 字的非空字符串: $locale")
                }
            }
        }
        if ("input" == type && !element.path("maxLength").isMissingNode && element.path("maxLength").asInt() > 100) {
            throw badRequest("input 元素 $id maxLength 上限 100")
        }
        if (element.has("inputKind")) {
            // inputKind is a host-owned semantic marker; only its shape is generic.
            if ("input" != type) {
                throw badRequest("元素 $id inputKind 仅 input 类型可用")
            }
            val inputKind = element.path("inputKind").asText("")
            if (!INPUT_KIND.matcher(inputKind).matches()) {
                throw badRequest("input 元素 $id inputKind 须为 1-64 位小写语义标记")
            }
        }
        if ("textarea" == type && !element.path("maxLength").isMissingNode && element.path("maxLength").asInt() > 1000) {
            throw badRequest("textarea 元素 $id maxLength 上限 1000")
        }
        if ("number" == type && element.path("minimum").asDouble(0.0) > element.path("maximum").asDouble(Double.MAX_VALUE)) {
            throw badRequest("number 元素 $id minimum > maximum")
        }
        if ("rating" == type) {
            val maximum = element.path("maximum").asInt(5)
            if (maximum < 1 || maximum > 10) {
                throw badRequest("rating 元素 $id maximum 须为 1-10")
            }
        }
    }

    private fun validateLogic(logic: JsonNode, allElementIds: Set<String>, choiceElementIds: Set<String>) {
        if (logic.isMissingNode || logic.isNull) {
            return
        }
        if (!logic.isArray || logic.size() > 50) {
            throw badRequest("logic 须为不超过 50 条的数组")
        }
        for (rule in logic) {
            val target = rule.path("target").asText(null)
            if (target == null || !allElementIds.contains(target)) {
                throw badRequest("逻辑目标元素不存在: $target")
            }
            val `when` = rule.path("visibleWhen")
            val conditionId = `when`.path("elementId").asText(null)
            if (conditionId == null || !allElementIds.contains(conditionId)) {
                throw badRequest("逻辑条件元素不存在: $conditionId")
            }
            if (!choiceElementIds.contains(conditionId)) {
                throw badRequest("逻辑条件元素须为选择类: $conditionId")
            }
            val op = `when`.path("op").asText(null)
            if (op == null || !LOGIC_OPS.contains(op)) {
                throw badRequest("逻辑 op 非法: $op")
            }
            // V2 值联动：setValue 目标必须存在于表单（编译契约中被排除出 required）
            val setValue = rule.path("setValue")
            if (!setValue.isMissingNode && !setValue.isNull) {
                if (!setValue.isObject) {
                    throw badRequest("logic $target setValue 须为对象")
                }
                val setValueTarget = setValue.path("elementId").asText(null)
                if (setValueTarget == null || !allElementIds.contains(setValueTarget)) {
                    throw badRequest("setValue 目标元素不存在: $setValueTarget")
                }
                if (!setValue.has("value")) {
                    throw badRequest("logic $target setValue.value 缺失")
                }
            }
        }
    }

    /**
     * 字符串数组项校验：全部为 textual 且非空；maxLength > 0 时额外限长（-1 = 不限）
     */
    private fun textItemsWithin(array: JsonNode, maxLength: Int): Boolean {
        for (item in array) {
            if (!item.isTextual || item.asText().isEmpty() || (maxLength > 0 && item.asText().length > maxLength)) {
                return false
            }
        }
        return true
    }

    private fun readTree(json: String): JsonNode {
        return try {
            JSON.readTree(json)
        } catch (exception: Exception) {
            throw badRequest("表单 JSON 解析失败: " + exception.message)
        }
    }

    @JvmStatic
    internal fun badRequest(message: String): ProblemException {
        return DslExceptions.badRequest(message)
    }
}
