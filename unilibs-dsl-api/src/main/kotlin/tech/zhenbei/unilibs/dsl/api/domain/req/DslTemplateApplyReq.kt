package tech.zhenbei.unilibs.dsl.api.domain.req

import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size

/**
 * 从模板新建页面：模板 JSON 成为新页草稿。pageKey 为 C 端路由键（必填，
 * 企业内唯一——这是相对原 diy 的差异，DVML 页面身份即 pageKey）；
 * name 缺省沿用模板标题。
 */
@JvmRecord
data class DslTemplateApplyReq(
    @field:NotBlank(message = "pageKey 不能为空")
    @field:Pattern(regexp = "^[a-z][a-z0-9-]{0,62}[a-z0-9]$", message = "pageKey 只允许小写字母/数字/中划线")
    val pageKey: String?,
    @field:Size(max = 64, message = "页面名称最长 64 字")
    val name: String?,
)
