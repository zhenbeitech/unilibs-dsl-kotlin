package tech.zhenbei.unilibs.dsl.core.support

import tech.zhenbei.unilibs.rest.pagination.PageResult

/**
 * 分页信封构造与参数钳制（引擎自持副本，源自宿主 common.Pages）。
 * 对外统一共享类型 [PageResult]（{data, pagination{total,size,current,pages}}）；
 * 配套 query：page（1-based）+ size，size 上限 100。
 */
object DslPages {

    const val DEFAULT_PAGE = 1
    const val DEFAULT_SIZE = 20
    const val MAX_SIZE = 100

    @JvmStatic
    fun <T> of(data: List<T>, total: Long, current: Long, size: Long): PageResult<T> {
        return PageResult.of(data, total, current, size)
    }

    @JvmStatic
    fun <T> empty(current: Long, size: Long): PageResult<T> {
        return PageResult.of(emptyList<T>(), 0, current, size)
    }

    /**
     * 字典/父资源子列表等不分页集合的信封包裹：data 即固定大小 page。
     */
    @JvmStatic
    fun <T> all(data: List<T>): PageResult<T> {
        return PageResult.of(data, data.size.toLong(), DEFAULT_PAGE.toLong(), data.size.toLong())
    }

    /**
     * 内存切片分页（全量取回后切片，适合配置集/聚合查询等量级可控场景）。
     */
    @JvmStatic
    fun <T> slice(data: List<T>, page: Int?, size: Int?): PageResult<T> {
        val p = clampPage(page)
        val sz = clampSize(size)
        val from = Math.min((p - 1) * sz, data.size)
        val to = Math.min(from + sz, data.size)
        return PageResult.of(data.subList(from, to), data.size.toLong(), p.toLong(), sz.toLong())
    }

    /**
     * 钳制分页参数到合法区间（page&lt;1 → 1，size&lt;1 → 默认，size&gt;100 → 100）。
     */
    @JvmStatic
    fun clampPage(page: Int?): Int {
        return if (page == null || page < 1) DEFAULT_PAGE else page
    }

    @JvmStatic
    fun clampSize(size: Int?): Int {
        if (size == null || size < 1) {
            return DEFAULT_SIZE
        }
        return Math.min(size, MAX_SIZE)
    }
}
