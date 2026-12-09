package tech.zhenbei.unilibs.dsl.api.domain.req

import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size

/**
 * 把页面当前草稿存为模板（借鉴原 diy 模板库概念）：快照页面草稿 JSON，与源页面解耦。
 */
@JvmRecord
data class DslTemplateCreateReq(
    @field:NotBlank(message = "pageUuid 不能为空")
    val pageUuid: String?,
    @field:NotBlank(message = "模板名称不能为空")
    @field:Size(max = 64, message = "模板名称最长 64 字")
    val title: String?,
)
