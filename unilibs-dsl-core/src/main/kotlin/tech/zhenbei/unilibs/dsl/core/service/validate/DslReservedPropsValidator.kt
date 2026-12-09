package tech.zhenbei.unilibs.dsl.core.service.validate

import tech.zhenbei.unilibs.rest.problem.ProblemException
import tech.zhenbei.unilibs.dsl.api.support.DslExceptions

import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import tools.jackson.databind.node.ObjectNode

/**
 * 保留物料 props 校验器（spec v2 2026-09-16，权威校验）：`product-list`（§2.1/§2.2）
 * 与 `product-detail`（2026-09-16 product-detail spec §二/§四）两个保留物家族成员。
 * 由 v1 `ListPageJsonValidator` 改造：去 LSML 文档封套，只校验物料 props 对象。
 * 封闭世界：段白名单 + 枚举 + 边界 + itemAction 跨字段约束，未知键一律拒绝
 * （配置小集合全量自有，无物料白名单问题）。经 [DslPageJsonValidator]
 * SEMANTIC 定向规则调用；前端 Material Registry AJV schema 与之同构（双端校验）。
 */
object DslReservedPropsValidator {

    private const val MAX_CATALOG = 64
    private const val MAX_PAGE_KEY = 64
    private const val MAX_PLACEHOLDER = 32
    private const val MAX_EMPTY_TEXT = 64
    private val LAYOUTS: Set<String> = setOf("horizontal", "grid_two", "large")

    /**
     * 结构化价格扩展后与 productFeed 数据源 sort 同枚举（console 价格排序页面可保存）
     */
    private val SORTS: Set<String> = setOf("latest", "title", "price_asc", "price_desc")
    private val PAGINATION_MODES: Set<String> = setOf("load_more", "infinite")
    private val ITEM_ACTIONS: Set<String> = setOf("content_detail", "product_detail")

    private val JSON: JsonMapper = JsonMapper.builder()
            .findAndAddModules()
            .enable(tools.jackson.databind.DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .build()

    /**
     * 校验 product-list 节点的 props 对象（DslPageJsonValidator 保留物注册表的
     * product-list 入口，与 [checkProductDetailProps] 对称）：
     * 非对象/缺失 → 400「product-list props 缺失或非对象」；`card` / `itemAction`
     * 段级必填（对齐前端 AJV required）→ 400「product-list card 段缺失」等；
     * 合法返回原节点。
     */
    @JvmStatic
    fun checkProductListProps(props: JsonNode?): JsonNode {
        if (props == null || props.isMissingNode || !props.isObject) {
            throw badRequest("product-list props 缺失或非对象")
        }
        if (!props.has("card")) {
            throw badRequest("product-list card 段缺失")
        }
        if (!props.has("itemAction")) {
            throw badRequest("product-list itemAction 段缺失")
        }
        props.propertyNames().forEach { section: String ->
            when (section) {
                "source" -> checkSource(props.path(section))
                "search" -> checkSearch(props.path(section))
                "card" -> checkCard(props.path(section))
                "sort" -> checkSort(props.path(section))
                "pagination" -> checkPagination(props.path(section))
                "emptyState" -> checkEmptyState(props.path(section))
                "itemAction" -> checkItemAction(props.path(section))
                else -> throw badRequest("product-list props 段不可识别: $section")
            }
        }
        return props
    }

    private fun checkKeys(node: JsonNode, allowed: Set<String>, label: String) {
        node.propertyNames().forEach { key: String ->
            if (!allowed.contains(key)) {
                throw badRequest(label + " 字段不可识别: " + key)
            }
        }
    }

    /**
     * 字符串字段严格化：字段在场且非 textual（数字/布尔/数组/对象标量）→ 400
     * 「须为字符串」；缺席与 null 按各字段可空语义放行。
     */
    private fun requireTextualIfPresent(node: JsonNode, field: String, label: String) {
        val value = node.path(field)
        if (!value.isMissingNode && !value.isNull && !value.isTextual) {
            throw badRequest(label + " 须为字符串")
        }
    }

    private fun checkSource(node: JsonNode) {
        checkKeys(node, setOf("catalogUuid"), "product-list source")
        requireTextualIfPresent(node, "catalogUuid", "product-list source.catalogUuid")
        val catalog = node.path("catalogUuid")
        if (catalog.isTextual && catalog.asText().length > MAX_CATALOG) {
            throw badRequest("product-list source.catalogUuid 最长 " + MAX_CATALOG + " 字")
        }
    }

    private fun checkSearch(node: JsonNode) {
        checkKeys(node, setOf("enabled", "placeholder"), "product-list search")
        if (node.has("enabled") && !node.path("enabled").isBoolean) {
            throw badRequest("product-list search.enabled 须为布尔")
        }
        requireTextualIfPresent(node, "placeholder", "product-list search.placeholder")
        val placeholder = node.path("placeholder")
        if (placeholder.isTextual && placeholder.asText().length > MAX_PLACEHOLDER) {
            throw badRequest("product-list search.placeholder 最长 " + MAX_PLACEHOLDER + " 字")
        }
    }

    private fun checkCard(node: JsonNode) {
        checkKeys(node, setOf("layout", "showPrice", "showSummary"), "product-list card")
        val layout = node.path("layout").asText(null)
        if (layout == null || !LAYOUTS.contains(layout)) {
            throw badRequest("product-list card.layout 不可识别: $layout（horizontal | grid_two | large）")
        }
        if ((node.has("showPrice") && !node.path("showPrice").isBoolean)
                || (node.has("showSummary") && !node.path("showSummary").isBoolean)) {
            throw badRequest("product-list card.showPrice / card.showSummary 须为布尔")
        }
    }

    private fun checkSort(node: JsonNode) {
        checkKeys(node, setOf("default"), "product-list sort")
        val def = node.path("default").asText(null)
        if (node.has("default") && !SORTS.contains(def)) {
            throw badRequest("product-list sort.default 不可识别: $def（latest | title | price_asc | price_desc）")
        }
    }

    private fun checkPagination(node: JsonNode) {
        checkKeys(node, setOf("mode", "pageSize"), "product-list pagination")
        val mode = node.path("mode").asText(null)
        if (node.has("mode") && !PAGINATION_MODES.contains(mode)) {
            throw badRequest("product-list pagination.mode 不可识别: $mode（load_more | infinite）")
        }
        if (node.has("pageSize") && (!node.path("pageSize").isInt
                        || node.path("pageSize").asInt() < 1 || node.path("pageSize").asInt() > 50)) {
            throw badRequest("product-list pagination.pageSize 须为 1-50")
        }
    }

    private fun checkEmptyState(node: JsonNode) {
        checkKeys(node, setOf("text"), "product-list emptyState")
        requireTextualIfPresent(node, "text", "product-list emptyState.text")
        val text = node.path("text")
        if (text.isTextual && text.asText().length > MAX_EMPTY_TEXT) {
            throw badRequest("product-list emptyState.text 最长 " + MAX_EMPTY_TEXT + " 字")
        }
    }

    /**
     * itemAction：type 枚举两值（content_detail | product_detail），跨字段约束
     * （spec 2026-09-16 §一.3）：type=product_detail 时 pageKey 必填（非空、≤64，
     * 指向详情页页键，引擎不验其存在性——与 source.catalogUuid 同决策）；
     * 两分支互斥（与前端 AJV oneOf 两分支同构）：type≠product_detail 时出现
     * pageKey 键 → 400。
     */
    private fun checkItemAction(node: JsonNode) {
        checkKeys(node, setOf("type", "pageKey"), "product-list itemAction")
        val type = node.path("type").asText(null)
        if (type == null || !ITEM_ACTIONS.contains(type)) {
            throw badRequest("product-list itemAction.type 不可识别: $type（content_detail | product_detail）")
        }
        if ("product_detail" != type && node.has("pageKey")) {
            throw badRequest("product-list itemAction.content_detail 不支持 pageKey（两分支互斥）")
        }
        if ("product_detail" == type) {
            requireTextualIfPresent(node, "pageKey", "product-list itemAction.pageKey")
            val pageKey = node.path("pageKey")
            if (!pageKey.isTextual || pageKey.asText().isBlank()) {
                throw badRequest("product-list itemAction.pageKey 必填（type=product_detail 时）")
            }
            if (pageKey.asText().length > MAX_PAGE_KEY) {
                throw badRequest("product-list itemAction.pageKey 最长 " + MAX_PAGE_KEY + " 字")
            }
        }
    }

    /**
     * 校验 `product-detail` 保留物料的 props 对象（spec 2026-09-16 §二/§四，封闭世界）：
     * 纯展示型无必填段——全部段可缺省（缺省=默认值），段内字段白名单，未知键拒绝：
     * `gallery{enabled 布尔}`、`showPrice` / `showSummary` / `showDetail` 布尔、
     * `emptyState{text ≤64}`。props 缺失等同空对象（合法）；非对象 → 400。
     * 与前端 product-detail AJV propsSchema 同构（双端校验）。
     */
    @JvmStatic
    fun checkProductDetailProps(props: JsonNode?): JsonNode? {
        if (props == null || props.isMissingNode || props.isNull) {
            return props
        }
        if (!props.isObject) {
            throw badRequest("product-detail props 须为对象")
        }
        props.propertyNames().forEach { section: String ->
            when (section) {
                "gallery" -> {
                    val gallery = props.path(section)
                    checkKeys(gallery, setOf("enabled"), "product-detail gallery")
                    if (gallery.has("enabled") && !gallery.path("enabled").isBoolean) {
                        throw badRequest("product-detail gallery.enabled 须为布尔")
                    }
                }
                "showPrice", "showSummary", "showDetail" -> {
                    if (!props.path(section).isBoolean) {
                        throw badRequest("product-detail $section 须为布尔")
                    }
                }
                "emptyState" -> {
                    val emptyState = props.path(section)
                    checkKeys(emptyState, setOf("text"), "product-detail emptyState")
                    requireTextualIfPresent(emptyState, "text", "product-detail emptyState.text")
                    val text = emptyState.path("text")
                    if (text.isTextual && text.asText().length > MAX_EMPTY_TEXT) {
                        throw badRequest("product-detail emptyState.text 最长 " + MAX_EMPTY_TEXT + " 字")
                    }
                }
                else -> throw badRequest("product-detail props 段不可识别: $section")
            }
        }
        return props
    }

    /**
     * 默认 props（与 v1 emptyListPageJson 的 config 段同形；缺省值全量物化，
     * console inspector 直接编辑）。
     *
     * 跨语言镜像：权威缺省列在 dvml-schema `<code>*DefaultProps</code>`
     * （unilibs-web），双端对照测试强制（spec 2026-09-17 定稿 §1.5）。
     */
    @JvmStatic
    fun defaultPropsJson(): String {
        val props = JSON.createObjectNode()
        props.putObject("source").putNull("catalogUuid")
        val search = props.putObject("search")
        search.put("enabled", true)
        search.put("placeholder", "搜索")
        val card = props.putObject("card")
        card.put("layout", "horizontal")
        card.put("showPrice", true)
        card.put("showSummary", false)
        props.putObject("sort").put("default", "latest")
        val pagination = props.putObject("pagination")
        pagination.put("mode", "load_more")
        pagination.put("pageSize", 10)
        props.putObject("emptyState").put("text", "暂无产品")
        props.putObject("itemAction").put("type", "content_detail")
        return props.toString()
    }

    @JvmStatic
    internal fun badRequest(message: String): ProblemException {
        return DslExceptions.badRequest(message)
    }
}
