package tech.zhenbei.unilibs.dsl.api.domain.req

/**
 * AI Patch 通道（原方案 §42-45：AI 只走 Patch）。四操作白名单，
 * 指针仅允许 /page/root 子树与 /theme；dryRun=true 只校验不落库。
 *
 * @param dryRun 缺省 false（包装类型：AI agent 漏传字段时不至于反序列化失败）
 */
@JvmRecord
data class DslPagePatchReq(
    val dryRun: Boolean?,
    val ops: List<PatchOpReq>?,
) {

    /**
     * @param op    add | replace | remove | move
     * @param path  JSON Pointer（RFC 6901）
     * @param value add/replace 的新值（Object：HTTP 层 Jackson 3 反序列化为 Map/原始值）
     * @param to    move 的目标指针
     */
    @JvmRecord
    data class PatchOpReq(
        val op: String?,
        val path: String?,
        val value: Any?,
        val to: String?,
    )
}
