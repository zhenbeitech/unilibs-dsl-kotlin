package tech.zhenbei.unilibs.dsl.core.service.validate

import tech.zhenbei.unilibs.dsl.compile.DslContractCompiler

import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import tools.jackson.databind.node.ArrayNode
import tools.jackson.databind.node.ObjectNode

import java.util.HashSet

/**
 * FSML 提交契约编译器：表单 DSL → 标准 JSON Schema 2020-12 答案契约
 * （设计标准 §3.3；与 @unilibs/form-schema compileAnswerSchema 同形——
 * 不带 $schema 字段，multi-choice 用 uniqueItems）。required 边界：
 * 条件可见（logic 中有 target 指向）的元素不进顶层 required。
 *
 * 内核 [DslContractCompiler] 的第一个真实实现：编译产物是可导出的
 * 对外契约（任何标准校验器可直接消费）；提交校验
 * （[FormSubmissionValidator]）的未知字段拒绝与顶层必填判定由本产物驱动。
 */
class FormAnswerSchemaCompiler(private val registry: FsmlFieldRegistry) : DslContractCompiler {

    override fun compile(content: String): String {
        return compileNode(DslFormJsonValidator.parseValid(content, registry), registry).toString()
    }

    companion object {
        @JvmField
        val INSTANCE: FormAnswerSchemaCompiler = FormAnswerSchemaCompiler(FsmlFieldRegistry.DEFAULT)

        private val JSON: JsonMapper = JsonMapper.builder().findAndAddModules().build()

        /**
         * 表单 DSL → 提交契约（type/properties/required/additionalProperties，与 TS 同形）
         */
        @JvmStatic
        fun compileNode(form: JsonNode): ObjectNode {
            return compileNode(form, FsmlFieldRegistry.DEFAULT)
        }

        @JvmStatic
        fun compileNode(form: JsonNode, registry: FsmlFieldRegistry): ObjectNode {
            val contract = JSON.createObjectNode()
            contract.put("type", "object")
            val properties = contract.putObject("properties")
            val required = contract.putArray("required")

            val conditionalTargets = HashSet<String>()
            val logic = form.path("logic")
            if (logic.isArray) {
                for (rule in logic) {
                    conditionalTargets.add(rule.path("target").asText())
                    // V2：setValue 目标与 visibleWhen 目标同样排除出顶层 required
                    val setValue = rule.path("setValue")
                    if (setValue.isObject) {
                        conditionalTargets.add(setValue.path("elementId").asText())
                    }
                }
            }
            for (page in form.path("pages")) {
                for (element in page.path("elements")) {
                    val id = element.path("id").asText()
                    properties.set(id, registry.compileAnswerProperty(element))
                    if (element.path("required").asBoolean(false) && !conditionalTargets.contains(id)) {
                        required.add(id)
                    }
                }
            }
            contract.put("additionalProperties", false)
            return contract
        }

        /**
         * 元素 id → 契约属性（标准 JSON Schema 关键字，与 TS elementToAnswerProperty 同表）
         */
        @JvmStatic
        internal fun builtinProperty(element: JsonNode): JsonNode {
            val type = element.path("type").asText()
            return when (type) {
                "input", "textarea" -> {
                    val property = JSON.createObjectNode()
                    property.put("type", "string")
                    if (element.hasNonNull("maxLength")) {
                        property.put("maxLength", element.path("maxLength").asInt())
                    }
                    property
                }
                "number" -> {
                    val property = JSON.createObjectNode()
                    property.put("type", "number")
                    if (element.hasNonNull("minimum")) {
                        property.put("minimum", element.path("minimum").asDouble())
                    }
                    if (element.hasNonNull("maximum")) {
                        property.put("maximum", element.path("maximum").asDouble())
                    }
                    property
                }
                "single-choice", "dropdown", "image-choice" -> {
                    val property = JSON.createObjectNode()
                    property.put("type", "string")
                    property.set("enum", optionValues(element))
                    property
                }
                "multi-choice" -> {
                    val property = JSON.createObjectNode()
                    property.put("type", "array")
                    val items = property.putObject("items")
                    items.put("type", "string")
                    items.set("enum", optionValues(element))
                    property.put("uniqueItems", true)
                    property
                }
                "date" -> {
                    val property = JSON.createObjectNode()
                    property.put("type", "string")
                    property
                }
                "rating" -> {
                    val property = JSON.createObjectNode()
                    property.put("type", "integer")
                    property.put("minimum", 1)
                    property.put("maximum", element.path("maximum").asInt(5))
                    property
                }
                "file-upload" -> {
                    // V2：array of object（name/url 必填、additionalProperties false）；required 时 minItems 1
                    val fileItems = JSON.createObjectNode()
                    fileItems.put("type", "object")
                    val fileProperties = fileItems.putObject("properties")
                    fileProperties.putObject("name").put("type", "string").put("maxLength", 128)
                    val url = fileProperties.putObject("url")
                    url.put("type", "string")
                    url.put("maxLength", 256)
                    url.put("pattern", "^https?://")
                    val itemRequired = fileItems.putArray("required")
                    itemRequired.add("name")
                    itemRequired.add("url")
                    fileItems.put("additionalProperties", false)
                    val upload = JSON.createObjectNode()
                    upload.put("type", "array")
                    upload.set("items", fileItems)
                    upload.put("maxItems", element.path("maxCount").asInt(1))
                    if (element.path("required").asBoolean(false)) {
                        upload.put("minItems", 1)
                    }
                    upload
                }
                "matrix" -> {
                    // V2：object with row properties（row→columns 枚举；required 时全部 row 必答）
                    val matrix = JSON.createObjectNode()
                    matrix.put("type", "object")
                    val rowProperties = matrix.putObject("properties")
                    val columns = textArrayValues(element.path("columns"))
                    for (row in element.path("rows")) {
                        val rowProperty = rowProperties.putObject(row.asText())
                        rowProperty.put("type", "string")
                        rowProperty.set("enum", columns.deepCopy())
                    }
                    matrix.put("additionalProperties", false)
                    if (element.path("required").asBoolean(false)) {
                        val requiredRows = matrix.putArray("required")
                        for (row in element.path("rows")) {
                            requiredRows.add(row.asText())
                        }
                    }
                    matrix
                }
                else -> throw IllegalArgumentException("Unknown FSML field: $type")
            }
        }

        private fun textArrayValues(array: JsonNode): ArrayNode {
            val values = JSON.createArrayNode()
            for (entry in array) {
                values.add(entry.asText())
            }
            return values
        }

        private fun optionValues(element: JsonNode): ArrayNode {
            val values = JSON.createArrayNode()
            for (option in element.path("options")) {
                values.add(option.path("value").asText())
            }
            return values
        }
    }
}
