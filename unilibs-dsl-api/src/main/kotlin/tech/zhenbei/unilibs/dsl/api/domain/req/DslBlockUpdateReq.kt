package tech.zhenbei.unilibs.dsl.api.domain.req

import jakarta.validation.constraints.Size

/**
 * 更新 Block；null 字段不修改。
 */
@JvmRecord
data class DslBlockUpdateReq(
    @field:Size(max = 64)
    val name: String?,
    val blockJson: String?,
)
