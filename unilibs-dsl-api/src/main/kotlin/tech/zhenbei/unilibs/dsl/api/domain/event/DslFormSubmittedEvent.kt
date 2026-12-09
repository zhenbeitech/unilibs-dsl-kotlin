package tech.zhenbei.unilibs.dsl.api.domain.event

/**
 * Immutable submission fact. The host interprets opaque context and performs business projections.
 */
@JvmRecord
data class DslFormSubmittedEvent(
    val enterpriseId: Long?,
    val formUuid: String?,
    val formKey: String?,
    val submissionUuid: String?,
    val version: Int,
    val formJson: String?,
    val answersJson: String?,
    val submitterRef: String?,
    val context: Map<String, String>?,
) : tech.zhenbei.unilibs.dsl.port.DslEngineEvent {
    init {
        // 原 compact 构造器：context = context == null ? Map.of() : Map.copyOf(context)。
        // 防御快照赋回省略；保留 Map.copyOf 求值语句（null 键/值 → NPE 语义不变）。
        if (context != null) {
            java.util.Map.copyOf(context)
        }
    }
}
