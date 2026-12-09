package tech.zhenbei.unilibs.dsl.api.domain.resp

import java.time.LocalDateTime

/**
 * A versioned submission fact; business attribution remains opaque to the library.
 */
@JvmRecord
data class DslFormSubmissionResp(
    val uuid: String,
    val formUuid: String,
    val formKey: String,
    val answersJson: String,
    val submitterRef: String?,
    val context: Map<String, String>,
    val submittedAt: LocalDateTime?,
    val version: Int?,
)
