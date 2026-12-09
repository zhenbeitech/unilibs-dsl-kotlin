package tech.zhenbei.unilibs.dsl.core.repository

import tech.zhenbei.unilibs.dsl.core.entity.DslPageEntity

import org.junit.jupiter.api.Test

import java.time.LocalDateTime

import java.util.function.Function

import org.assertj.core.api.Assertions.assertThat

/**
 * 内存仓储 query 排序语义：与 MyBatis 版（updatedAt desc, id desc）一致；
 * updatedAt 可能为 null（实体手工构建/历史行），nullsLast 处理。
 */
class InMemoryDslPageRepositoryTest {

    @Test
    fun query排序与Mybatis版一致_updatedAtDesc再IdDesc_nullsLast() {
        val repository = InMemoryDslPageRepository()
        val base = LocalDateTime.now()
        // id 序与 updatedAt 序刻意错开：排序完全由 (updatedAt desc, id desc) 决定
        repository.save(page(1L, "旧页", base.minusMinutes(30)))
        repository.save(page(2L, "新页", base.minusMinutes(10)))
        repository.save(page(3L, "中页", base.minusMinutes(20)))
        // 同一 updatedAt：id 大者在前
        repository.save(page(6L, "同刻早id", base.minusMinutes(10)))
        repository.save(page(7L, "同刻晚id", base.minusMinutes(10)))
        // updatedAt 为 null：恒排最后（彼此之间仍按 id desc）
        repository.save(page(4L, "无时间甲", null))
        repository.save(page(5L, "无时间乙", null))

        val result = repository.query(ENTERPRISE, null)

        // 「新页」与两个「同刻」条目 updatedAt 相同（base-10min）：id desc 平局裁决 → 7, 6, 2
        assertThat(result).extracting(Function { obj: DslPageEntity -> obj.name }).containsExactly(
                "同刻晚id",   // updatedAt 最新，同刻 id 大者在前
                "同刻早id",
                "新页",
                "中页",
                "旧页",
                "无时间乙",   // null updatedAt → nullsLast，id desc
                "无时间甲")
    }

    @Test
    fun query过滤与租户隔离不受排序改造影响() {
        val repository = InMemoryDslPageRepository()
        repository.save(page(1L, "门户首页", LocalDateTime.now()))
        val other = page(2L, "别家首页", LocalDateTime.now())
        other.enterpriseId = 200L
        repository.save(other)

        assertThat(repository.query(ENTERPRISE, "首页"))
                .extracting(Function { obj: DslPageEntity -> obj.name }).containsExactly("门户首页")
        assertThat(repository.query(ENTERPRISE, null)).hasSize(1)
        assertThat(repository.query(200L, null)).hasSize(1)
    }

    companion object {
        private val ENTERPRISE = 100L

        private fun page(id: Long, name: String, updatedAt: LocalDateTime?): DslPageEntity {
            val entity = DslPageEntity()
            entity.id = id
            entity.enterpriseId = ENTERPRISE
            entity.pageKey = "page-$id"
            entity.name = name
            entity.updatedAt = updatedAt
            return entity
        }
    }
}
