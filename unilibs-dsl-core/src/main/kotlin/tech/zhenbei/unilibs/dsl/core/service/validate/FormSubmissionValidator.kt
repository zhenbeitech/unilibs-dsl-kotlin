package tech.zhenbei.unilibs.dsl.core.service.validate

import tools.jackson.databind.JsonNode

import java.util.ArrayList
import java.util.HashSet

/**
 * FSML 提交校验：answers vs 表单 DSL（与 @unilibs/form-schema validateSubmission
 * 同语义的 walker）。真相收敛：未知字段拒绝与顶层必填判定由
 * [FormAnswerSchemaCompiler] 的编译契约驱动（内核 DslContractCompiler
 * 的产物即服务端权威契约）；walker 保留标准 Schema 无法表达的语义——
 * 错误文案、条件元素 visibleWhen 求值后必填。
 *
 * required 边界：条件可见元素不进顶层必填（服务端不可见运行时可见性），
 * 出现时仍按类型/枚举校验；逻辑目标元素在其条件满足时强制必填。
 */
object FormSubmissionValidator {

    /**
     * 返回违规文案列表；空列表 = 通过
     */
    @JvmStatic
    fun validate(form: JsonNode, answers: JsonNode?): List<String> {
        return validate(form, answers, FsmlFieldRegistry.DEFAULT)
    }

    @JvmStatic
    fun validate(form: JsonNode, answers: JsonNode?, registry: FsmlFieldRegistry): List<String> {
        val issues = ArrayList<String>()
        if (answers == null || !answers.isObject) {
            issues.add("answers 必须是对象")
            return issues
        }
        val logic = form.path("logic")
        val contract = FormAnswerSchemaCompiler.compileNode(form, registry)
        val contractRequired = HashSet<String>()
        contract.path("required").forEach { id -> contractRequired.add(id.asText()) }

        // 未知字段拒绝（契约 additionalProperties: false 驱动）
        val known = HashSet<String>()
        contract.path("properties").propertyNames().forEach(known::add)
        val fieldNames = answers.propertyNames().iterator()
        while (fieldNames.hasNext()) {
            val key = fieldNames.next()
            if (!known.contains(key)) {
                issues.add("未知答案字段: $key")
            }
        }

        for (page in form.path("pages")) {
            for (element in page.path("elements")) {
                val id = element.path("id").asText()
                val value = answers.get(id)
                val present = value != null && !value.isNull
                        && !(value.isTextual && value.asText().isEmpty())
                val required = element.path("required").asBoolean(false)
                // 契约顶层 required = required 且无条件（条件可见元素不进契约）
                val contractTopRequired = contractRequired.contains(id)
                val conditional = required && !contractTopRequired

                if (contractTopRequired && !present) {
                    issues.add("「" + element.path("label").asText(id) + "」必填")
                    continue
                }
                if (conditional && visible(logic, id, answers) && !present) {
                    issues.add("「" + element.path("label").asText(id) + "」必填")
                    continue
                }
                if (!present) {
                    continue
                }
                issues.addAll(registry.validateAnswer(element, value))
            }
        }
        return issues
    }

    @JvmStatic
    internal fun checkBuiltinValue(element: JsonNode, value: JsonNode, required: Boolean, issues: MutableList<String>) {
        val id = element.path("id").asText()
        val label = element.path("label").asText(id)
        when (element.path("type").asText()) {
            "input", "textarea" -> {
                if (!value.isTextual) {
                    issues.add("「$label」须为文本")
                } else if (element.has("maxLength") && value.asText().length > element.path("maxLength").asInt()) {
                    issues.add("「$label」超过 " + element.path("maxLength").asInt() + " 字上限")
                }
            }
            "number" -> {
                if (!value.isNumber) {
                    issues.add("「$label」须为数字")
                } else {
                    val numeric = value.asDouble()
                    if (element.has("minimum") && numeric < element.path("minimum").asDouble()) {
                        issues.add("「$label」不能小于 " + element.path("minimum").asDouble())
                    }
                    if (element.has("maximum") && numeric > element.path("maximum").asDouble()) {
                        issues.add("「$label」不能大于 " + element.path("maximum").asDouble())
                    }
                }
            }
            "single-choice", "dropdown", "image-choice" -> {
                val allowed = optionValues(element)
                if (!value.isTextual || !allowed.contains(value.asText())) {
                    issues.add("「$label」不在可选项内")
                }
            }
            "multi-choice" -> {
                if (!value.isArray) {
                    issues.add("「$label」须为字符串数组")
                } else {
                    val allowedChoices = optionValues(element)
                    for (entry in value) {
                        if (!entry.isTextual || !allowedChoices.contains(entry.asText())) {
                            issues.add("「$label」含不在可选项内的值")
                            break
                        }
                    }
                }
            }
            "rating" -> {
                val maximum = element.path("maximum").asInt(5)
                if ((!value.isNumber || value.asDouble() != value.asInt().toDouble()) || value.asInt() < 1 || value.asInt() > maximum) {
                    issues.add("「$label」须为 1-$maximum 的整数")
                }
            }
            "date" -> {
                if (!value.isTextual || !isCalendarDate(value.asText())) {
                    issues.add("「$label」须为日期（YYYY-MM-DD）")
                }
            }
            "file-upload" -> {
                // V2：[{name ≤128, url ≤256 http/https}]；required 时 ≥1；maxCount 上限（缺省 1）
                if (!value.isArray) {
                    issues.add("「$label」须为文件列表")
                } else {
                    val maxCount = element.path("maxCount").asInt(1)
                    if (value.isEmpty) {
                        if (required) {
                            issues.add("「$label」必填")
                        }
                    } else {
                        if (value.size() > maxCount) {
                            issues.add("「$label」最多 $maxCount 个文件")
                        }
                        for (item in value) {
                            if (!item.isObject) {
                                issues.add("「$label」文件项格式不合法")
                                break
                            }
                            val fields = item.propertyNames().iterator()
                            while (fields.hasNext()) {
                                val field = fields.next()
                                if ("name" != field && "url" != field) {
                                    issues.add("「$label」文件项字段不可识别: $field")
                                }
                            }
                            val name = item.path("name")
                            if (!name.isTextual || name.asText().length > 128) {
                                issues.add("「$label」文件项 name 须为不超过 128 字的字符串")
                            }
                            val url = item.path("url")
                            if (!url.isTextual || url.asText().length > 256 || !URL_PATTERN.matches(url.asText())) {
                                issues.add("「$label」文件项 url 须为 http/https 且不超过 256 字")
                            }
                        }
                    }
                }
            }
            "matrix" -> {
                // V2：{row原文: column原文}；required 时全部 row 必答；键值闭合世界
                if (!value.isObject) {
                    issues.add("「$label」须为对象")
                } else {
                    val rowKeys = HashSet<String>()
                    for (row in element.path("rows")) {
                        rowKeys.add(row.asText())
                    }
                    val columnKeys = HashSet<String>()
                    for (column in element.path("columns")) {
                        columnKeys.add(column.asText())
                    }
                    val answerRows = value.propertyNames().iterator()
                    while (answerRows.hasNext()) {
                        val row = answerRows.next()
                        if (!rowKeys.contains(row)) {
                            issues.add("「$label」行不可识别: $row")
                        }
                        val cell = value.get(row)
                        if (!cell.isTextual || !columnKeys.contains(cell.asText())) {
                            issues.add("「$label」行「$row」不在可选项内")
                        }
                    }
                    if (required) {
                        for (row in rowKeys) {
                            val cell = value.get(row)
                            if (cell == null || cell.isNull || (cell.isTextual && cell.asText().isEmpty())) {
                                issues.add("「$label」行「$row」必答")
                            }
                        }
                    }
                }
            }
            else -> {
                // 未知类型在结构校验期已拒绝
            }
        }
    }

    private val URL_PATTERN = Regex("^https?://.*")
    private val CALENDAR_DATE = Regex("^\\d{4}-\\d{2}-\\d{2}$")

    private fun optionValues(element: JsonNode): Set<String> {
        val values = HashSet<String>()
        for (option in element.path("options")) {
            values.add(option.path("value").asText())
        }
        return values
    }

    private fun visible(logic: JsonNode, elementId: String, answers: JsonNode): Boolean {
        if (!logic.isArray) {
            return true
        }
        var result = true
        for (rule in logic) {
            if (elementId != rule.path("target").asText()) {
                continue
            }
            val `when` = rule.path("visibleWhen")
            val actual = answers.get(`when`.path("elementId").asText())
            val actualText = if (actual == null || actual.isNull) null else actual.asText()
            val op = `when`.path("op").asText()
            val expected = `when`.path("value")
            val pass = when (op) {
                "eq" ->
                        if (expected.isTextual) expected.asText() == actualText else actual != null && actual == expected
                "ne" ->
                        !(if (expected.isTextual) expected.asText() == actualText else actual != null && actual == expected)
                "in" -> {
                    var found = false
                    for (entry in expected) {
                        if (entry.asText() == actualText) {
                            found = true
                            break
                        }
                    }
                    found
                }
                "notIn" -> {
                    var found = false
                    for (entry in expected) {
                        if (entry.asText() == actualText) {
                            found = true
                            break
                        }
                    }
                    !found
                }
                else -> true
            }
            if (!pass) {
                result = false
            }
        }
        return result
    }

    private fun isCalendarDate(value: String): Boolean {
        if (!CALENDAR_DATE.matches(value)) return false
        return try {
            java.time.LocalDate.parse(value)
            true
        } catch (invalid: java.time.format.DateTimeParseException) {
            false
        }
    }
}
