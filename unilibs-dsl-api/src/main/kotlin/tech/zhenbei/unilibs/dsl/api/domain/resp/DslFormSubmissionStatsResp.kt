package tech.zhenbei.unilibs.dsl.api.domain.resp

/**
 * FSML 表单提交聚合统计（数据引擎侧聚合，管理员统计视图用）。
 * Each result describes exactly one immutable version, identified by version.
 */
@JvmRecord
data class DslFormSubmissionStatsResp(
    val total: Long,
    val elements: List<ElementStat>,
    val version: Int?,
) {

    constructor(total: Long, elements: List<ElementStat>) : this(total, elements, null)

    /**
     * 单元素统计：elementId 即 FSML 文档里的元素 id（String 自然键，非资源 uuid）；
     * filled=非空提交数；rating 带 average + 1..maximum 分布；
     * 选择类带选项分布（value+label+count）；number 带 min/avg/max；
     * 文本/日期只给 filled。
     */
    @JvmRecord
    data class ElementStat(
        val elementId: String,
        val label: String,
        val type: String,
        val filled: Long,
        val average: Double?,
        val minimum: Double?,
        val maximum: Double?,
        val distribution: List<Bucket>?,
    )

    /**
     * 分布桶：value 为提交存储值，label 为快照选项文案（未知 value 时与 value 相同）
     */
    @JvmRecord
    data class Bucket(
        val value: String,
        val label: String,
        val count: Long,
    )
}
