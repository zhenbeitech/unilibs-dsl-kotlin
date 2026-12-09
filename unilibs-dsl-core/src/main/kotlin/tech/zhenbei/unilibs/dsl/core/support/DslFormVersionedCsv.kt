package tech.zhenbei.unilibs.dsl.core.support

import tech.zhenbei.unilibs.dsl.core.entity.DslFormSubmissionEntity

import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper

import java.io.IOException
import java.io.UncheckedIOException
import java.io.Writer

/**
 * Columns retain their version's labels/options; no historical answer is reinterpreted using a new definition.
 */
class DslFormVersionedCsv(
    private val writer: Writer,
    definitions: Map<Int, JsonNode>,
) {
    private val columns = ArrayList<Column>()
    private val versions: Set<Int>

    init {
        this.versions = java.util.Set.copyOf(definitions.keys)
        val headers = ArrayList(listOf("提交时间", "提交者", "版本"))
        definitions.entries.sortedBy { obj -> obj.key }.forEach { entry ->
            for (page in entry.value!!) {
                for (element in page.path("elements")) {
                    columns.add(Column(entry.key, element))
                    headers.add((if (definitions.size > 1) "v" + entry.key + ":" else "") + element.path("label").asText())
                }
            }
        }
        write("\uFEFF")
        row(headers)
    }

    fun append(batch: List<DslFormSubmissionEntity>) {
        for (submission in batch) {
            if (!versions.contains(submission.version))
                throw IllegalStateException("FSML submission version missing: " + submission.version)
            val answers = JSON.readTree(submission.answersJson)
            val cells = ArrayList<String?>()
            cells.add(submission.submittedAt?.toString() ?: "")
            cells.add(submission.submitterRef)
            cells.add(submission.version.toString())
            for (column in columns) {
                cells.add(if (column.version == submission.version)
                        display(column.element, answers.path(column.element.path("id").asText())) else "")
            }
            row(cells)
        }
    }

    private data class Column(val version: Int, val element: JsonNode)

    companion object {
        private val JSON: JsonMapper = JsonMapper.builder().build()

        private fun display(element: JsonNode, value: JsonNode): String {
            if (value.isMissingNode || value.isNull) return ""
            if (value.isArray) {
                val values = ArrayList<String>()
                for (item in value) values.add(display(element, item))
                return values.joinToString("、")
            }
            if (!value.isValueNode) return value.toString()
            for (option in element.path("options")) {
                if (option.path("value").asText() == value.asText()) return option.path("label").asText()
            }
            return value.asText()
        }

        private fun escape(value: String?): String {
            if (value == null) return ""
            if (value.contains(",") || value.contains("\"") || value.contains("\n") || value.contains("\r"))
                return "\"" + value.replace("\"", "\"\"") + "\""
            return value
        }
    }

    private fun row(cells: List<String?>) {
        write(cells.stream().map { value: String? -> escape(value) }.collect(java.util.stream.Collectors.joining(",")) + "\r\n")
    }

    private fun write(text: String) {
        try {
            writer.write(text)
        } catch (error: IOException) {
            throw UncheckedIOException(error)
        }
    }
}
