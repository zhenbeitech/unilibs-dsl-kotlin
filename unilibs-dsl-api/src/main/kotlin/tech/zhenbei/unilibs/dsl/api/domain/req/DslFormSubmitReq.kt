package tech.zhenbei.unilibs.dsl.api.domain.req

import tools.jackson.databind.JsonNode

import jakarta.validation.constraints.NotNull

/**
 * Version is the snapshot seen by the caller. Null is retained only for legacy callers.
 */
@JvmRecord
data class DslFormSubmitReq(
    @field:NotNull
    val answers: JsonNode?,
    val version: Int?,
    val context: Map<String, String>?,
) {
    init {
        // 原 compact 构造器：context = context == null ? Map.of() : Map.copyOf(context)。
        // 防御快照赋回省略；保留 Map.copyOf 求值语句（null 键/值 → NPE 语义不变）。
        if (context != null) {
            java.util.Map.copyOf(context)
        }
    }

    constructor(answers: JsonNode, version: Int?) : this(answers, version, java.util.Map.of())
}
