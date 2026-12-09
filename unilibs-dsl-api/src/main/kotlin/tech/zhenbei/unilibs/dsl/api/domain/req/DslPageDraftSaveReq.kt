package tech.zhenbei.unilibs.dsl.api.domain.req

import jakarta.validation.constraints.NotBlank

/**
 * 保存草稿：完整 Page JSON 工作副本（可含改名）。服务端强制再校验（原方案 §39：
 * 永远不能信任前端验证）；已发布页保存草稿不动发布指针，C 端不受影响。
 *
 * @param name 可选同步改名
 */
@JvmRecord
data class DslPageDraftSaveReq(
    @field:NotBlank(message = "页面草稿 JSON 不能为空")
    val draftJson: String?,
    val name: String?,
)
