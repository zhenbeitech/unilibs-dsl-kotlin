package tech.zhenbei.unilibs.dsl.core.support

import tech.zhenbei.unilibs.dsl.api.domain.resp.DslFormSubmissionStatsResp

import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * FSML 提交聚合与 CSV 导出的共享支撑（数据引擎统计内核，纯函数）。
 * 聚合口径：元素定义取发布快照（pages[].elements[]），逐行解析 answers_json
 * （元素 id → 值）；快照中已删除的元素不计入；rating 值越界计入 filled 不进桶。
 */
object DslFormStatsSupport {

    private val MAPPER: JsonMapper = JsonMapper.builder().build()
    private val CSV_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

    /**
     * 提交行的最小视图（解耦仓储实体）
     */
    interface AnswersRow {
        fun submittedAt(): LocalDateTime?

        fun answersJson(): String?

        companion object {
            @JvmStatic
            fun of(submittedAt: LocalDateTime?, answersJson: String?): AnswersRow {
                return object : AnswersRow {
                    override fun submittedAt(): LocalDateTime? {
                        return submittedAt
                    }

                    override fun answersJson(): String? {
                        return answersJson
                    }
                }
            }
        }
    }

    /**
     * 单元素统计的可变累积器
     */
    internal class Accum {
        var id: String? = null
        var label: String? = null
        var type: String? = null
        var filled = 0L
        var sum = 0.0
        var min: Double? = null
        var max: Double? = null

        /**
         * rating：1..maximum 定长桶；选择类：按出现顺序 value→count
         */
        var buckets: MutableMap<String, Long> = LinkedHashMap()
        var bucketLabels: MutableMap<String, String> = LinkedHashMap()
        var ratingMaximum: Int? = null

        fun toStat(): DslFormSubmissionStatsResp.ElementStat {
            var average: Double? = null
            var minimum: Double? = null
            var maximum: Double? = null
            if ("rating" == type && filled > 0) {
                average = Math.round(sum / filled * 10.0) / 10.0
            }
            if ("number" == type && filled > 0) {
                average = Math.round(sum / filled * 10.0) / 10.0
                minimum = min
                maximum = max
            }
            var distribution: List<DslFormSubmissionStatsResp.Bucket>? = null
            if (buckets.isNotEmpty()) {
                distribution = buckets.entries.stream()
                        .map { entry -> DslFormSubmissionStatsResp.Bucket(
                                entry.key, bucketLabels.getOrDefault(entry.key, entry.key), entry.value) }
                        .toList()
            }
            return DslFormSubmissionStatsResp.ElementStat(id!!, label!!, type!!, filled, average, minimum, maximum, distribution)
        }
    }

    /**
     * 从快照 pages（{pages:[{elements:[...]}]}）提取统计元素定义
     */
    @JvmStatic
    internal fun statElements(pages: JsonNode): List<Accum> {
        val accums = ArrayList<Accum>()
        for (page in pages) {
            for (element in page.path("elements")) {
                val accum = Accum()
                accum.id = element.path("id").asText(null)
                accum.label = element.path("label").asText("")
                accum.type = element.path("type").asText("")
                if (accum.id == null || accum.type!!.isBlank()) {
                    continue
                }
                if ("rating" == accum.type) {
                    accum.ratingMaximum = Math.min(10, Math.max(1, element.path("maximum").asInt(5)))
                    for (value in 1..accum.ratingMaximum!!) {
                        accum.buckets[value.toString()] = 0L
                        accum.bucketLabels[value.toString()] = value.toString() + " 分"
                    }
                } else if ("single-choice" == accum.type || "multi-choice" == accum.type
                        || "dropdown" == accum.type || "image-choice" == accum.type) {
                    for (option in element.path("options")) {
                        val value = option.path("value").asText("")
                        accum.buckets[value] = 0L
                        accum.bucketLabels[value] = option.path("label").asText(value)
                    }
                }
                accums.add(accum)
            }
        }
        return accums
    }

    /**
     * 聚合：total + 每元素 filled/均值/分布
     */
    @JvmStatic
    internal fun aggregate(accums: List<Accum>, rows: List<AnswersRow>): DslFormSubmissionStatsResp {
        for (row in rows) {
            val answers = parse(row.answersJson())
            if (answers == null || !answers.isObject) {
                continue
            }
            for (accum in accums) {
                val value = answers.path(accum.id)
                if (value.isMissingNode || value.isNull) {
                    continue
                }
                when (accum.type!!) {
                    "rating" -> {
                        if (value.isNumber && value.asDouble() == value.asInt().toDouble() && value.asInt() >= 1 && value.asInt() <= accum.ratingMaximum!!) {
                            accum.filled++
                            accum.sum += value.asInt().toDouble()
                            accum.buckets.merge(value.asInt().toString(), 1L) { a: Long, b: Long -> a + b }
                        }
                    }
                    "number" -> {
                        if (value.isNumber) {
                            val number = value.asDouble()
                            accum.filled++
                            accum.sum += number
                            accum.min = if (accum.min == null) number else Math.min(accum.min!!, number)
                            accum.max = if (accum.max == null) number else Math.max(accum.max!!, number)
                        }
                    }
                    "multi-choice" -> {
                        if (value.isArray && !value.isEmpty) {
                            accum.filled++
                            for (item in value) {
                                accum.buckets.merge(item.asText(""), 1L) { a: Long, b: Long -> a + b }
                            }
                        }
                    }
                    "single-choice", "dropdown", "image-choice" -> {
                        if (value.isTextual && !value.asText().isBlank()) {
                            accum.filled++
                            accum.buckets.merge(value.asText(), 1L) { a: Long, b: Long -> a + b }
                        }
                    }
                    else -> {
                        // 文本/日期：非空即计入
                        if (value.isValueNode && !value.asText().isBlank()) {
                            accum.filled++
                        }
                    }
                }
            }
        }
        val total = rows.size.toLong()
        val stats = accums.stream().map { obj: Accum -> obj.toStat() }.toList()
        return DslFormSubmissionStatsResp(total, stats)
    }

    private fun parse(json: String?): JsonNode {
        return try {
            MAPPER.readTree(json ?: "{}")
        } catch (error: Exception) {
            throw IllegalStateException("Invalid persisted FSML answers", error)
        }
    }
}
