package tech.zhenbei.unilibs.dsl.api.domain.req

import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size

/**
 * 新建 DVML 页面。pageKey 为 C 端路由键（门户首页约定 home）；
 * 初始草稿由服务端写入默认空页 Page JSON。
 *
 * @param catalogUuid 内容分类 uuid（content_catalogs，可空透传；分类语义归 content）
 */
@JvmRecord
data class DslPageCreateReq(
    @field:NotBlank(message = "pageKey 不能为空")
    @field:Pattern(regexp = "^[a-z][a-z0-9-]{0,62}[a-z0-9]$", message = "pageKey 只允许小写字母/数字/中划线")
    val pageKey: String?,
    @field:NotBlank(message = "页面名称不能为空")
    @field:Size(max = 64, message = "页面名称最长 64 字")
    val name: String?,
    @field:Size(max = 64, message = "分类标识最长 64 字")
    val catalogUuid: String?,
)
