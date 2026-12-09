package tech.zhenbei.unilibs.dsl.api.domain.resp

/**
 * Patch 应用结果（dryRun 校验报告与正式应用共用）
 *
 * @param errors applied=false 时的拒绝原因（指针越权 / 白名单外 op / 校验失败）
 */
@JvmRecord
data class DslPatchResultResp(
    val applied: Boolean,
    val errors: List<String>,
)
