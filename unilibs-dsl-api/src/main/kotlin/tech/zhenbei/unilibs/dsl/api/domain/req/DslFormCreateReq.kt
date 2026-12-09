package tech.zhenbei.unilibs.dsl.api.domain.req

import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size

/**
 * 新建 FSML 表单。formKey 为 C 端路由键；初始草稿由服务端写入默认空表单。
 *
 * @param catalogUuid 内容分类 uuid（content_catalogs，可空透传；分类语义归 content）
 */
@JvmRecord
data class DslFormCreateReq(
    @field:NotBlank(message = "formKey 不能为空")
    @field:Pattern(regexp = "^[a-z][a-z0-9-]{0,62}[a-z0-9]$", message = "formKey 只允许小写字母/数字/中划线")
    val formKey: String?,
    @field:NotBlank(message = "表单名称不能为空")
    @field:Size(max = 64, message = "表单名称最长 64 字")
    val name: String?,
    @field:Size(max = 64, message = "分类标识最长 64 字")
    val catalogUuid: String?,
)
