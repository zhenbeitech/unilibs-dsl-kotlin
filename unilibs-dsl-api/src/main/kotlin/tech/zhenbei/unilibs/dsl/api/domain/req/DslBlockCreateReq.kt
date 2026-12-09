package tech.zhenbei.unilibs.dsl.api.domain.req

import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size

/**
 * 新建 Block（多节点可复用组合，原方案 §31）。blockJson 为单个根节点子树
 * （Node DSL 片段，非完整 Page JSON）。
 */
@JvmRecord
data class DslBlockCreateReq(
    @field:NotBlank
    @field:Size(max = 64)
    val name: String?,
    @field:NotBlank
    val blockJson: String?,
)
