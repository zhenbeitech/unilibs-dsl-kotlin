package tech.zhenbei.unilibs.dsl.core

/**
 * 版本三件套编排器：草稿工作副本 / 不可变版本行 / 发布指针。
 *
 * 与 DVML/FSML 引擎现行语义一一对应：
 * - 发布 = 草稿（无草稿则现发布内容）冻结为版本行 + 指针前移；
 * - draftDirty = 草稿与发布内容逐字符串比较（空白差异也算 dirty，归一化归 profile）；
 * - 回滚 = 指定旧版本的内容作为**新版本**发布（版本行不可变，不复活旧行）；
 * - 公开读取只走指针行（见 [published]），草稿仅供编辑器。
 */
class DslVersionService(private val store: DslDocumentStore) {

    /** 覆盖保存草稿工作副本（内容非空由 profile 先行校验，此处仅防御） */
    fun saveDraft(content: String) {
        require(content.isNotBlank()) { "draft content must not be blank" }
        store.saveDraft(content)
    }

    fun draft(): String? = store.loadDraft()

    /** 编辑器默认视图：草稿优先，从未编辑过则回退已发布内容 */
    fun draftOrPublished(): String? = store.loadDraft() ?: store.loadPublishedContent()

    fun published(): DslVersionMeta? = store.publishedVersionId()?.let(store::loadVersion)

    fun loadVersion(versionId: Long): DslVersionMeta? = store.loadVersion(versionId)

    fun listVersions(): List<DslVersionMeta> = store.listVersions()

    /**
     * 草稿是否偏离已发布内容。dirty 特指「已发布又改过」：
     * 无草稿（从未编辑）或从未发布（无指针）都恒 false——未发布不是 dirty。
     */
    fun isDraftDirty(): Boolean {
        val draft = store.loadDraft() ?: return false
        val published = store.loadPublishedContent() ?: return false
        return draft != published
    }

    /**
     * 发布：冻结草稿（无草稿时重发当前发布内容，等价于打快照标签）。
     *
     * @throws IllegalStateException 文档既无草稿也无已发布版本（无可发布内容）
     */
    fun publish(label: String? = null): DslVersionMeta {
        val content = store.loadDraft() ?: store.loadPublishedContent()
        ?: throw IllegalStateException("nothing to publish: no draft and no published version")
        return freeze(content, label)
    }

    /**
     * 回滚：将 [toVersionId] 的内容作为新版本发布，指针前移到新行。
     *
     * @throws NoSuchElementException 版本不存在
     */
    fun rollback(toVersionId: Long): DslVersionMeta {
        val version = store.loadVersion(toVersionId)
            ?: throw NoSuchElementException("unknown version: $toVersionId")
        return freeze(version.content, "rollback:$toVersionId")
    }

    /**
     * 撤发：指针清空，文档回到未发布态（草稿与版本历史保留）。
     * 无已发布版本时幂等。是否提供该操作由宿主 API 决定，内核只保证语义。
     */
    fun unpublish() {
        store.movePublishedPointer(null)
    }

    private fun freeze(content: String, label: String?): DslVersionMeta {
        val version = store.createVersion(content, label)
        store.movePublishedPointer(version.id)
        return version
    }
}
