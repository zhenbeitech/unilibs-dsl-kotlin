package tech.zhenbei.unilibs.dsl.core

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class DslVersionServiceTest {

    private fun newService() = DslVersionService(InMemoryDslDocumentStore())

    @Test
    fun `publish freezes draft and advances pointer`() {
        val service = newService()
        service.saveDraft("""{"v":1}""")

        val version = service.publish(label = "first")

        assertEquals(1L, version.id)
        assertEquals("""{"v":1}""", service.published()?.content)
        assertFalse(service.isDraftDirty())
    }

    @Test
    fun `publish on empty document fails`() {
        val service = newService()
        assertThrows(IllegalStateException::class.java) { service.publish() }
        assertNull(service.published())
    }

    @Test
    fun `draft edit after publish marks dirty`() {
        val service = newService()
        service.saveDraft("""{"v":1}""")
        service.publish()

        service.saveDraft("""{"v":2}""")

        assertTrue(service.isDraftDirty())
        // 发布内容仍是冻结版，草稿只影响编辑器视图
        assertEquals("""{"v":1}""", service.published()?.content)
        assertEquals("""{"v":2}""", service.draftOrPublished())
    }

    @Test
    fun `no draft means not dirty`() {
        val service = newService()
        assertFalse(service.isDraftDirty())
        service.saveDraft("""{"v":1}""")
        service.publish()
        // 发布后草稿保留且与发布一致 → not dirty
        assertFalse(service.isDraftDirty())
    }

    @Test
    fun `draft without publish is not dirty`() {
        val service = newService()
        service.saveDraft("""{"v":1}""")
        // 从未发布：草稿存在也不算 dirty（未发布 ≠ 已发布又改过）
        assertFalse(service.isDraftDirty())
    }

    @Test
    fun `unpublish clears pointer and keeps history`() {
        val store = InMemoryDslDocumentStore()
        val service = DslVersionService(store)
        service.saveDraft("""{"v":1}""")
        val published = service.publish()

        service.unpublish()

        assertNull(service.published())
        assertFalse(service.isDraftDirty())
        // 草稿与版本历史保留，可再次发布
        assertEquals(1, service.listVersions().size)
        val republished = service.publish(label = "again")
        assertEquals("""{"v":1}""", republished.content)
        assertTrue(republished.id > published.id)
    }

    @Test
    fun `rollback republishes old content as a NEW version`() {
        val service = newService()
        service.saveDraft("""{"v":1}""")
        service.publish()
        service.saveDraft("""{"v":2}""")
        service.publish()
        val v2 = service.published()!!

        val rolled = service.rollback(v2.id - 1)

        // 旧行不可变：回滚产物是新 id，内容等于旧版
        assertEquals("""{"v":1}""", rolled.content)
        assertTrue(rolled.id > v2.id)
        assertEquals("rollback:${v2.id - 1}", rolled.label)
        assertEquals(rolled.id, service.published()?.id)
        // 版本行只增：三行历史全在
        assertEquals(3, service.listVersions().size)
    }

    @Test
    fun `rollback unknown version throws`() {
        val service = newService()
        service.saveDraft("""{"v":1}""")
        service.publish()
        assertThrows(NoSuchElementException::class.java) { service.rollback(999L) }
    }

    @Test
    fun `publish without draft republishes current published content`() {
        // 先正常发布一版
        val base = InMemoryDslDocumentStore()
        val seeded = DslVersionService(base)
        seeded.saveDraft("""{"a":1}""")
        seeded.publish()

        // 草稿丢失/从未落草稿的读取面：loadDraft 恒 null，其余委托原 store
        val service = DslVersionService(object : DslDocumentStore by base {
            override fun loadDraft(): String? = null
        })

        val republished = service.publish(label = "snap")

        assertEquals("""{"a":1}""", republished.content)
        assertFalse(service.isDraftDirty())
    }

    @Test
    fun `save blank draft rejected`() {
        val service = newService()
        assertThrows(IllegalArgumentException::class.java) { service.saveDraft("  ") }
    }
}
