package tech.zhenbei.unilibs.dsl.core

/**
 * DSL 文档持久化 SPI：宿主/协议档案提供实现，内核只依赖本接口。
 *
 * 绑定语义：一个 store 实例 = 一份文档 × 一个租户。多租户与文档定位
 * （业务键、uuid 等）由宿主在构造 store 时闭包绑定，SPI 不携带这些维度。
 *
 * 语义契约（由 [DslVersionService] 编排，实现方只做纯存取）：
 * - 草稿是可覆盖的工作副本；版本行只增不改；
 * - `publishedVersionId` 是"当前发布"指针，只有发布/回滚可前移；
 * - `loadPublishedContent` 与指针行的 content 必须一致（无指针返回 null）。
 */
interface DslDocumentStore {

    fun loadDraft(): String?

    fun saveDraft(content: String)

    fun loadPublishedContent(): String?

    fun createVersion(content: String, label: String?): DslVersionMeta

    fun loadVersion(versionId: Long): DslVersionMeta?

    fun listVersions(): List<DslVersionMeta>

    fun publishedVersionId(): Long?

    /** @param versionId null = 撤发（指针清空，文档回到未发布态） */
    fun movePublishedPointer(versionId: Long?)
}
