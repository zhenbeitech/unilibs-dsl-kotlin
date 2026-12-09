package tech.zhenbei.unilibs.dsl.api.domain.req

import jakarta.validation.constraints.NotBlank

/**
 * 保存表单草稿。formJson 为完整 FSML JSON；服务端强制再校验。
 */
@JvmRecord
data class DslFormDraftSaveReq(
    @field:NotBlank(message = "formJson 不能为空")
    val formJson: String?,
    val name: String?,
)
