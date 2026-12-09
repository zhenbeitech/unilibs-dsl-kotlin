package tech.zhenbei.unilibs.dsl.core.service.validate

import tech.zhenbei.unilibs.rest.problem.ProblemException
import tech.zhenbei.unilibs.dsl.api.support.DslExceptions
import tech.zhenbei.unilibs.dsl.validate.DslDocumentHead
import tech.zhenbei.unilibs.dsl.validate.DslJsonProtocolRule
import tech.zhenbei.unilibs.dsl.validate.DslLayeredValidator
import tech.zhenbei.unilibs.dsl.validate.DslValidationLayer
import tech.zhenbei.unilibs.dsl.validate.FailFastDslRule

import org.springframework.web.server.ResponseStatusException
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import tools.jackson.databind.node.ObjectNode

import java.util.regex.Pattern

/**
 * 服务端 Page JSON 结构校验（权威校验，原方案 §39「永远不能信任前端验证」）。
 *
 * 覆盖 Layer1 的协议骨架（schemaVersion/page/root、节点形状）、Layer2 的
 * 结构规则（id 唯一、深度/节点数上限）与 Layer3 的定向语义规则（保留物料
 * product-list 与 product-detail 的 props 封闭校验，spec v2 2026-09-16 §2.2 与
 * product-detail spec §四）。物料白名单整体仍属前端
 * Material Registry（AJV）把守，服务端不维护通用物料清单——只认协议不认物料，
 * 唯一定向例外是保留物料 product-list 与 product-detail（服务端权威校验保留）。
 *
 * 校验错误一律 [ResponseStatusException] 400（中文 reason 直达编辑器）。
 */
object DslPageJsonValidator {

    const val SCHEMA_VERSION = "1.0"

    /**
     * 单页节点上限（原方案 §60）
     */
    const val MAX_NODES = 500
    internal const val MAX_DEPTH = 32
    const val MAX_JSON_LENGTH = 256 * 1024
    internal const val MAX_NAME = 64
    private val NODE_ID: Pattern = Pattern.compile("^[a-z0-9][a-z0-9-]{0,63}$")
    private val NODE_TYPE: Pattern = Pattern.compile("^[a-z][a-z0-9-]*$")

    /**
     * 数据源键：小写开头 camelCase/kebab-case
     */
    private val DATA_SOURCE_KEY: Pattern = Pattern.compile("^[a-z][a-zA-Z0-9-]{0,63}$")

    /**
     * 路由注册表（与 @unilibs/dvml-schema DVML_ROUTE_PATTERN 同语义）
     */
    private val ROUTE_DVML: Pattern = Pattern.compile("^dvml:[a-z][a-z0-9-]{0,62}$")
    private val ROUTE_APP: Pattern = Pattern.compile("^app:/pages/[a-z0-9/-]+(\\?\\S*)?$")
    private val ROUTE_HTTP: Pattern = Pattern.compile("^https?://\\S+$")
    private val ACTION_TYPES: Set<String> = setOf("navigate", "back", "openUrl", "toast", "share")
    private const val MAX_TARGET_LENGTH = 512

    /**
     * contentFeed/productFeed/request 数据源字段集与枚举（镜像 @unilibs/dvml-schema dataSourceSchemaJson oneOf）
     */
    private val CONTENT_FEED_FIELDS: Set<String> = setOf("type", "limit", "catalogUuid", "keyword")
    private val PRODUCT_FEED_FIELDS: Set<String> = setOf("type", "limit", "catalogUuid", "keyword", "sort")
    private val REQUEST_FIELDS: Set<String> = setOf("type", "method", "url")
    private val PRODUCT_FEED_SORTS: Set<String> = setOf("latest", "title", "price_asc", "price_desc")
    private const val MAX_CATALOG_UUID = 64

    /**
     * 保留物 type → 校验器显式注册表（spec 2026-09-17 定稿 §1.2/R4）：新增保留物
     * = 注册一项，不再 if/else；双端镜像纪律要求键集与前端
     * `RESERVED_MATERIALS` 对照测试保持一致。
     */
    private val RESERVED_VALIDATORS: Map<String, (JsonNode) -> Unit> = mapOf(
            "product-list" to { props: JsonNode -> DslReservedPropsValidator.checkProductListProps(props) },
            "product-detail" to { props: JsonNode -> DslReservedPropsValidator.checkProductDetailProps(props) })

    private val JSON: JsonMapper = JsonMapper.builder()
            .findAndAddModules()
            .enable(tools.jackson.databind.DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .build()

    /**
     * 结构校验并返回根节点；非法即 400。分层编排走 unilibs-dsl 内核：
     * Layer1 协议封套走内核 [DslJsonProtocolRule]（非空/大小/顶层对象/
     * schemaVersion，版本后缀「协议升级须走 Migrator」为页面协议参数）失败即短路，
     * Layer2 结构遍历（[checkStructure]，树遍历 + 数据源引用单遍 fail-fast
     * 保持首错顺序），Layer3 定向语义（[checkReservedMaterialProps]，
     * 保留物料 product-list / product-detail 的 props 校验，无该类物料的页面零影响）。
     * 首条错误原文直达
     * 用户，与历史行为逐字一致。
     */
    @JvmStatic
    fun parseValid(pageJson: String?): JsonNode {
        val rootRef = arrayOfNulls<JsonNode>(1)
        val result = DslLayeredValidator(
                listOf(
                        DslJsonProtocolRule(
                                "页面", MAX_JSON_LENGTH, SCHEMA_VERSION, "（协议升级须走 Migrator）",
                        ) { json: String? ->
                                rootRef[0] = readTree(json!!)
                                DslDocumentHead(
                                        rootRef[0]!!.isObject,
                                        rootRef[0]!!.path("schemaVersion").asText(null))
                        },
                        FailFastDslRule(DslValidationLayer.STRUCTURE) { json: String? -> checkStructure(json!!) },
                        FailFastDslRule(DslValidationLayer.SEMANTIC) { json: String? -> checkReservedMaterialProps(json!!) },
                ),
        ).validate(pageJson)
        if (!result.isValid) {
            throw badRequest(result.errors[0].message)
        }
        return rootRef[0]!!
    }

    /**
     * Layer2 结构规则：page 骨架 + 节点树遍历（id/type/props/events/data/style）+ 数据源引用。
     */
    @JvmStatic
    internal fun checkStructure(pageJson: String) {
        val root = readTree(pageJson)
        val page = root.path("page")
        if (!page.isObject || page.path("id").asText("").isBlank()) {
            throw badRequest("page.id 缺失")
        }
        val name = page.path("name").asText("")
        if (name.isBlank() || name.length > MAX_NAME) {
            throw badRequest("page.name 须为 1-" + MAX_NAME + " 字")
        }
        val node = page.path("root")
        if (!node.isObject) {
            throw badRequest("page.root 缺失")
        }
        val seenIds = HashSet<String>()
        walk(node, seenIds, 0)
        val dataSourceKeys = validateDataSources(root.path("dataSources"))
        validateDataReferences(node, dataSourceKeys)
    }

    /**
     * Layer3 定向语义规则（spec v2 2026-09-16 §2.2 与 product-detail spec §四）：
     * 遍历 page.root 节点树（含 children 递归），凡保留物料节点经
     * [RESERVED_VALIDATORS] 注册表（type → 校验器）分发到
     * [DslReservedPropsValidator] 对应入口封闭校验。
     * 服务端不因此引入通用物料清单——只对注册在案的保留物料做定向校验；
     * 无该类物料的页面零影响。
     */
    @JvmStatic
    internal fun checkReservedMaterialProps(pageJson: String) {
        val node = readTree(pageJson).path("page").path("root")
        if (node.isObject) {
            walkReservedMaterials(node)
        }
    }

    private fun walkReservedMaterials(node: JsonNode) {
        // 注册表 miss（未知保留物类型，理论上不可达——物料白名单由前端 Material
        // Registry 把守）保持既有行为：跳过定向校验，不产生新 400。
        (RESERVED_VALIDATORS[node.path("type").asText(null)] ?: { _: JsonNode -> }).invoke(node.path("props"))
        val children = node.path("children")
        if (children.isArray) {
            for (child in children) {
                if (child.isObject) {
                    walkReservedMaterials(child)
                }
            }
        }
    }

    /**
     * 默认空页（与前端 @unilibs/dvml-core normalize 产物同形）。
     */
    @JvmStatic
    fun emptyPageJson(name: String): String {
        val root = JSON.createObjectNode()
        root.put("schemaVersion", SCHEMA_VERSION)
        val page = root.putObject("page")
        page.put("id", "portal-page")
        page.put("name", name)
        val rootNode = page.putObject("root")
        rootNode.put("id", "root")
        rootNode.put("type", "page")
        rootNode.putObject("props").put("backgroundColor", "#ffffff")
        rootNode.putArray("children")
        root.putObject("theme")
        root.putObject("dataSources")
        return root.toString()
    }

    private fun walk(node: JsonNode, seenIds: MutableSet<String>, depth: Int) {
        if (depth > MAX_DEPTH) {
            throw badRequest("页面嵌套超过 " + MAX_DEPTH + " 层")
        }
        val id = node.path("id").asText(null)
        if (id == null || !NODE_ID.matcher(id).matches()) {
            throw badRequest("节点 id 非法（小写字母/数字/中划线，≤64）: " + node.path("id").asText(""))
        }
        if (!seenIds.add(id)) {
            throw badRequest("节点 id 重复: $id")
        }
        val type = node.path("type").asText(null)
        if (type == null || !NODE_TYPE.matcher(type).matches()) {
            throw badRequest("节点 type 非法: " + node.path("type").asText(""))
        }
        if (seenIds.size > MAX_NODES) {
            throw badRequest("页面节点数超过上限 $MAX_NODES")
        }
        val props = node.path("props")
        if (!props.isMissingNode && !props.isObject) {
            throw badRequest("节点 props 必须是对象: $id")
        }
        validateEvents(node.path("events"), id)
        val data = node.path("data")
        if (!data.isMissingNode) {
            if (!data.isObject) {
                throw badRequest("节点 data 必须是对象: $id")
            }
            val source = data.path("source").asText(null)
            if (source == null || !DATA_SOURCE_KEY.matcher(source).matches()) {
                throw badRequest("节点 data.source 非法: $id")
            }
        }
        val style = node.path("style")
        if (!style.isMissingNode) {
            if (!style.isObject) {
                throw badRequest("节点 style 必须是对象: $id")
            }
            val fields = style.properties().iterator()
            while (fields.hasNext()) {
                val value = fields.next().value
                if (!value.isValueNode) {
                    throw badRequest("节点 style 值必须是字符串或数字: $id")
                }
            }
        }
        val children = node.path("children")
        if (!children.isMissingNode) {
            if (!children.isArray) {
                throw badRequest("节点 children 必须是数组: $id")
            }
            for (child in children) {
                if (!child.isObject) {
                    throw badRequest("children 元素必须是对象: $id")
                }
                walk(child, seenIds, depth + 1)
            }
        }
    }

    /**
     * request 数据源 url：http(s) 绝对地址或站内根相对路径（端内直连，服务端永不代请求）
     */
    private val REQUEST_URL_PATTERN: Pattern =
            Pattern.compile("^(https?://\\S+|/\\S*)$")

    /**
     * 页面级类型化数据源（contentFeed = 内置内容流；productFeed = 公开产品流，
     * goods-list 绑定；request = 通用 GET 外部数据，原方案 §84——由端内运行时
     * 直连，服务端不做代请求，不提供 SSRF 通道），返回合法键集。
     */
    private fun validateDataSources(dataSources: JsonNode): Set<String> {
        if (dataSources.isMissingNode || dataSources.isNull) {
            return setOf()
        }
        if (!dataSources.isObject) {
            throw badRequest("dataSources 必须是对象")
        }
        val keys = HashSet<String>()
        val fields = dataSources.properties().iterator()
        while (fields.hasNext()) {
            val entry = fields.next()
            val key = entry.key
            if (!DATA_SOURCE_KEY.matcher(key).matches()) {
                throw badRequest("数据源键非法: $key")
            }
            val source = entry.value
            if (!source.isObject) {
                throw badRequest("数据源 $key 必须是对象")
            }
            val type = source.path("type").asText(null)
            if ("contentFeed" == type) {
                checkContentFeedSource(key, source)
            } else if ("productFeed" == type) {
                checkProductFeedSource(key, source)
            } else if ("request" == type) {
                // 字段白名单镜像前端 request 分支（additionalProperties: false）：仅 type/method/url
                source.propertyNames().forEach { field: String ->
                    if (!REQUEST_FIELDS.contains(field)) {
                        throw badRequest("request 数据源 $key 字段不可识别: $field")
                    }
                }
                val method = source.path("method").asText("GET")
                if ("GET" != method) {
                    throw badRequest("数据源 $key request 仅支持 GET")
                }
                val url = source.path("url")
                if (!url.isTextual || url.asText().length > 512
                        || !REQUEST_URL_PATTERN.matcher(url.asText()).matches()) {
                    throw badRequest("数据源 $key url 须为 http(s) 绝对地址或根相对路径")
                }
            } else {
                throw badRequest("数据源 $key 类型不可识别（contentFeed|productFeed|request）")
            }
            keys.add(key)
        }
        return keys
    }

    /**
     * contentFeed 数据源封闭校验（镜像 @unilibs/dvml-schema dataSourceSchemaJson
     * oneOf 的 contentFeed 分支）：catalogUuid ≤64 可空、keyword ≤64 可空、
     * limit 整数 1-50 可空，未知键拒绝（前端 additionalProperties: false）。
     */
    private fun checkContentFeedSource(key: String, source: JsonNode) {
        val limit = source.path("limit")
        if (!limit.isMissingNode && (!limit.isInt || limit.asInt() < 1 || limit.asInt() > 50)) {
            throw badRequest("contentFeed 数据源 $key limit 须为 1-50")
        }
        val catalogUuid = source.path("catalogUuid")
        if (!catalogUuid.isMissingNode && !catalogUuid.isNull
                && (!catalogUuid.isTextual || catalogUuid.asText().length > MAX_CATALOG_UUID)) {
            throw badRequest("contentFeed 数据源 $key catalogUuid 须为 ≤64 字字符串或 null")
        }
        val keyword = source.path("keyword")
        if (!keyword.isMissingNode && !keyword.isNull
                && (!keyword.isTextual || keyword.asText().length > 64)) {
            throw badRequest("contentFeed 数据源 $key keyword 须为 ≤64 字字符串或 null")
        }
        source.propertyNames().forEach { field: String ->
            if (!CONTENT_FEED_FIELDS.contains(field)) {
                throw badRequest("contentFeed 数据源 $key 字段不可识别: $field")
            }
        }
    }

    /**
     * productFeed 数据源封闭校验（镜像 @unilibs/dvml-schema dataSourceSchemaJson
     * oneOf 的 productFeed 分支）：catalogUuid ≤64 可空、keyword ≤64 可空、
     * sort ∈ latest|title|price_asc|price_desc 可空、limit 整数 1-50 可空，未知键拒绝。
     */
    private fun checkProductFeedSource(key: String, source: JsonNode) {
        val limit = source.path("limit")
        if (!limit.isMissingNode && (!limit.isInt || limit.asInt() < 1 || limit.asInt() > 50)) {
            throw badRequest("productFeed 数据源 $key limit 须为 1-50")
        }
        val catalogUuid = source.path("catalogUuid")
        if (!catalogUuid.isMissingNode && !catalogUuid.isNull
                && (!catalogUuid.isTextual || catalogUuid.asText().length > MAX_CATALOG_UUID)) {
            throw badRequest("productFeed 数据源 $key catalogUuid 须为 ≤64 字字符串或 null")
        }
        val keyword = source.path("keyword")
        if (!keyword.isMissingNode && !keyword.isNull
                && (!keyword.isTextual || keyword.asText().length > 64)) {
            throw badRequest("productFeed 数据源 $key keyword 须为 ≤64 字字符串或 null")
        }
        val sort = source.path("sort")
        if (!sort.isMissingNode && !PRODUCT_FEED_SORTS.contains(sort.asText(null))) {
            throw badRequest("productFeed 数据源 $key sort 不可识别: "
                    + sort.asText() + "（latest | title | price_asc | price_desc）")
        }
        source.propertyNames().forEach { field: String ->
            if (!PRODUCT_FEED_FIELDS.contains(field)) {
                throw badRequest("productFeed 数据源 $key 字段不可识别: $field")
            }
        }
    }

    /**
     * node.data.source 必须引用已声明的数据源（原方案 §21 绑定契约）
     */
    private fun validateDataReferences(node: JsonNode, dataSourceKeys: Set<String>) {
        val data = node.path("data")
        if (data.isObject) {
            val source = data.path("source").asText("")
            if (!dataSourceKeys.contains(source)) {
                throw badRequest("节点 " + node.path("id").asText("") + " 引用了未定义的数据源: $source")
            }
        }
        val children = node.path("children")
        if (children.isArray) {
            for (child in children) {
                if (child.isObject) {
                    validateDataReferences(child, dataSourceKeys)
                }
            }
        }
    }

    /**
     * events.tap（Action DSL 五动作，逐动作字段约束与 dvml-schema action/1.0 同语义）
     */
    private fun validateEvents(events: JsonNode, nodeId: String) {
        if (events.isMissingNode || events.isNull) {
            return
        }
        if (!events.isObject) {
            throw badRequest("节点 events 必须是对象: $nodeId")
        }
        val names = events.propertyNames().iterator()
        while (names.hasNext()) {
            if ("tap" != names.next()) {
                throw badRequest("节点 events 仅支持 tap: $nodeId")
            }
        }
        val tap = events.path("tap")
        if (tap.isMissingNode || tap.isNull) {
            return
        }
        if (!tap.isObject) {
            throw badRequest("events.tap 必须是对象: $nodeId")
        }
        val type = tap.path("type").asText(null)
        if (type == null || !ACTION_TYPES.contains(type)) {
            throw badRequest("events.tap.type 非法: $nodeId")
        }
        when (type) {
            "navigate" -> validateNavigateTarget(tap.path("target"), nodeId)
            "openUrl" -> {
                val url = tap.path("url").asText("")
                if (!ROUTE_HTTP.matcher(url).matches() || url.length > MAX_TARGET_LENGTH) {
                    throw badRequest("events.tap.openUrl 仅允许 http(s): $nodeId")
                }
            }
            "toast" -> {
                val text = tap.path("text").asText("")
                if (text.isBlank() || text.length > 64) {
                    throw badRequest("events.tap.toast.text 须为 1-64 字: $nodeId")
                }
                val duration = tap.path("duration")
                if (!duration.isMissingNode && (!duration.isInt || duration.asInt() < 500 || duration.asInt() > 10000)) {
                    throw badRequest("events.tap.toast.duration 须为 500-10000ms: $nodeId")
                }
            }
            "share" -> {
                for (field in listOf("title", "path", "imageUrl")) {
                    val value = tap.path(field)
                    if (!value.isMissingNode && !value.isTextual) {
                        throw badRequest("events.tap.share.$field 须为字符串: $nodeId")
                    }
                }
            }
            else -> {
                // back：无附加字段
            }
        }
        validateActionFields(tap, type, nodeId)
    }

    private fun allowedActionFields(type: String): List<String> {
        return when (type) {
            "navigate" -> listOf("type", "target")
            "back" -> listOf("type")
            "openUrl" -> listOf("type", "url")
            "toast" -> listOf("type", "text", "duration")
            else -> listOf("type", "title", "path", "imageUrl")
        }
    }

    private fun validateActionFields(tap: JsonNode, type: String, nodeId: String) {
        val allowed: Set<String> = HashSet(allowedActionFields(type))
        val names = tap.propertyNames().iterator()
        while (names.hasNext()) {
            if (!allowed.contains(names.next())) {
                throw badRequest("events.tap.$type 存在未知字段: $nodeId")
            }
        }
    }

    private fun validateNavigateTarget(target: JsonNode, nodeId: String) {
        if (!target.isTextual || target.asText().isBlank() || target.asText().length > MAX_TARGET_LENGTH) {
            throw badRequest("events.tap.navigate.target 缺失: $nodeId")
        }
        val value = target.asText()
        val allowed = ROUTE_DVML.matcher(value).matches() ||
                ROUTE_APP.matcher(value).matches() ||
                ROUTE_HTTP.matcher(value).matches()
        if (!allowed) {
            throw badRequest("events.tap.navigate.target 不在路由注册表（dvml:{pageKey} / app:/pages/… / http(s)）: $nodeId")
        }
    }

    private fun readTree(json: String): JsonNode {
        return try {
            JSON.readTree(json)
        } catch (exception: Exception) {
            throw badRequest("页面 JSON 解析失败: " + exception.message)
        }
    }

    @JvmStatic
    internal fun badRequest(message: String): ProblemException {
        return DslExceptions.badRequest(message)
    }
}
