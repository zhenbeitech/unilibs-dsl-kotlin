package tech.zhenbei.unilibs.dsl.api.domain.resp

/**
 * AI 调整结果：Patch ops（JSON Pointer 白名单已由引擎校验）。
 * patchJson 为 {"ops":[{op,path,value?,to?}…]} 字符串——客户端以 dvml-core
 * applyPatch 应用并做树级校验（dry-run → 预览）。
 *
 * @param retries 自愈重试次数（0=一次通过）
 */
@JvmRecord
data class DslAiPatchResp(
    val patchJson: String?,
    val opCount: Int,
    val retries: Int,
)
