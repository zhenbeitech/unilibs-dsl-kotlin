package tech.zhenbei.unilibs.dsl.api.domain.req

import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Positive

/**
 * 回滚到历史版本：取该版本内容重新走发布，生成「新版本」（发布快照不可变，
 * 指针前移；原方案 §78）。
 */
@JvmRecord
data class DslPageVersionRollbackReq(
    @field:NotNull(message = "version 不能为空")
    @field:Positive(message = "version 必须为正整数")
    val version: Int?,
)
