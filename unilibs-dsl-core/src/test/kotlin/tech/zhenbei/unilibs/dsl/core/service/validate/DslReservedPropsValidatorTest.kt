package tech.zhenbei.unilibs.dsl.core.service.validate

import tech.zhenbei.unilibs.rest.problem.ProblemException

import org.junit.jupiter.api.Test
import tools.jackson.databind.json.JsonMapper

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatCode
import org.assertj.core.api.Assertions.assertThatThrownBy

/**
 * `product-list` 保留物料 props 封闭校验矩阵（spec v2 2026-09-16 §2.1/§2.2：
 * 与前端 AJV schema 同构，服务端权威校验）。
 */
class DslReservedPropsValidatorTest {

    private fun defaults(): tools.jackson.databind.JsonNode {
        return JSON.readTree(DslReservedPropsValidator.defaultPropsJson())
    }

    @Test
    fun 默认props全物化且自洽通过() {
        val props = defaults()
        // 缺省值全量物化（console inspector 直接编辑，spec §2.4）
        assertThat(props.path("source").path("catalogUuid").isNull).isTrue()
        assertThat(props.path("search").path("enabled").asBoolean()).isTrue()
        assertThat(props.path("search").path("placeholder").asText()).isEqualTo("搜索")
        assertThat(props.path("card").path("layout").asText()).isEqualTo("horizontal")
        assertThat(props.path("card").path("showPrice").asBoolean()).isTrue()
        assertThat(props.path("card").path("showSummary").asBoolean()).isFalse()
        assertThat(props.path("sort").path("default").asText()).isEqualTo("latest")
        assertThat(props.path("pagination").path("mode").asText()).isEqualTo("load_more")
        assertThat(props.path("pagination").path("pageSize").asInt()).isEqualTo(10)
        assertThat(props.path("emptyState").path("text").asText()).isEqualTo("暂无产品")
        assertThat(props.path("itemAction").path("type").asText()).isEqualTo("content_detail")

        assertThatCode { DslReservedPropsValidator.checkProductListProps(props) }.doesNotThrowAnyException()
        assertThat(DslReservedPropsValidator.checkProductListProps(props)).isSameAs(props)
    }

    @Test
    fun props缺失或非对象拒绝() {
        assertThatThrownBy { DslReservedPropsValidator.checkProductListProps(null) }
                .isInstanceOf(ProblemException::class.java)
                .hasMessageContaining("product-list props 缺失或非对象")
        assertThatThrownBy { DslReservedPropsValidator.checkProductListProps(JSON.createObjectNode().path("props")) }
                .hasMessageContaining("product-list props 缺失或非对象")
        assertThatThrownBy { DslReservedPropsValidator.checkProductListProps(JSON.createArrayNode()) }
                .hasMessageContaining("product-list props 缺失或非对象")
        assertThatThrownBy { DslReservedPropsValidator.checkProductListProps(JSON.readTree("\"text\"")) }
                .hasMessageContaining("product-list props 缺失或非对象")
    }

    @Test
    fun 未知段与段内未知键拒绝() {
        val base = DslReservedPropsValidator.defaultPropsJson()
        val unknownSection = base.replace("{\"source\":", "{\"alien\":{},\"source\":")
        assertThatThrownBy { DslReservedPropsValidator.checkProductListProps(JSON.readTree(unknownSection)) }
                .isInstanceOf(ProblemException::class.java)
                .hasMessageContaining("product-list props 段不可识别: alien")
        val unknownKey = base.replace("\"card\":{\"layout\"", "\"card\":{\"hack\":1,\"layout\"")
        assertThatThrownBy { DslReservedPropsValidator.checkProductListProps(JSON.readTree(unknownKey)) }
                .hasMessageContaining("product-list card 字段不可识别: hack")
    }

    @Test
    fun 坏枚举拒绝() {
        val base = DslReservedPropsValidator.defaultPropsJson()
        assertThatThrownBy {
            DslReservedPropsValidator.checkProductListProps(
                    JSON.readTree(base.replace("\"layout\":\"horizontal\"", "\"layout\":\"waterfall\"")))
        }
                .isInstanceOf(ProblemException::class.java)
                .hasMessageContaining("product-list card.layout 不可识别: waterfall")
        assertThatThrownBy {
            DslReservedPropsValidator.checkProductListProps(
                    JSON.readTree(base.replace("\"default\":\"latest\"", "\"default\":\"price\"")))
        }
                .hasMessageContaining("product-list sort.default 不可识别: price（latest | title | price_asc | price_desc）")
        assertThatThrownBy {
            DslReservedPropsValidator.checkProductListProps(
                    JSON.readTree(base.replace("\"mode\":\"load_more\"", "\"mode\":\"pages\"")))
        }
                .hasMessageContaining("product-list pagination.mode 不可识别: pages")
        assertThatThrownBy {
            DslReservedPropsValidator.checkProductListProps(
                    JSON.readTree(base.replace("\"type\":\"content_detail\"", "\"type\":\"buy\"")))
        }
                .hasMessageContaining("product-list itemAction.type 不可识别: buy")
    }

    @Test
    fun sort默认四值枚举_price排序合法() {
        val base = DslReservedPropsValidator.defaultPropsJson()
        // 结构化价格扩展：price_asc / price_desc 合法（与 productFeed 数据源 sort 同枚举）
        assertThatCode {
            DslReservedPropsValidator.checkProductListProps(
                    JSON.readTree(base.replace("\"default\":\"latest\"", "\"default\":\"price_asc\"")))
        }
                .doesNotThrowAnyException()
        assertThatCode {
            DslReservedPropsValidator.checkProductListProps(
                    JSON.readTree(base.replace("\"default\":\"latest\"", "\"default\":\"price_desc\"")))
        }
                .doesNotThrowAnyException()
    }

    @Test
    fun 字符串字段非文本标量拒绝_须为字符串() {
        val base = DslReservedPropsValidator.defaultPropsJson()
        // 数字标量拒（catalogUuid 可空但不可为非字符串）
        assertThatThrownBy {
            DslReservedPropsValidator.checkProductListProps(
                    JSON.readTree(base.replace("\"catalogUuid\":null", "\"catalogUuid\":42")))
        }
                .hasMessageContaining("product-list source.catalogUuid 须为字符串")
        // 布尔标量拒
        assertThatThrownBy {
            DslReservedPropsValidator.checkProductListProps(
                    JSON.readTree(base.replace("\"placeholder\":\"搜索\"", "\"placeholder\":true")))
        }
                .hasMessageContaining("product-list search.placeholder 须为字符串")
        assertThatThrownBy {
            DslReservedPropsValidator.checkProductListProps(
                    JSON.readTree(base.replace("\"text\":\"暂无产品\"", "\"text\":1")))
        }
                .hasMessageContaining("product-list emptyState.text 须为字符串")
        assertThatThrownBy {
            DslReservedPropsValidator.checkProductListProps(
                    JSON.readTree(base.replace("{\"type\":\"content_detail\"}",
                            "{\"type\":\"product_detail\",\"pageKey\":42}")))
        }
                .hasMessageContaining("product-list itemAction.pageKey 须为字符串")
        // product-detail 同族：emptyState.text 非文本拒
        assertThatThrownBy {
            DslReservedPropsValidator.checkProductDetailProps(
                    JSON.readTree("{\"emptyState\":{\"text\":true}}"))
        }
                .hasMessageContaining("product-detail emptyState.text 须为字符串")
        // null 仍按各字段可空语义放行
        assertThatCode {
            DslReservedPropsValidator.checkProductListProps(
                    JSON.readTree(base.replace("\"placeholder\":\"搜索\"", "\"placeholder\":null")))
        }
                .doesNotThrowAnyException()
        assertThatCode {
            DslReservedPropsValidator.checkProductDetailProps(
                    JSON.readTree("{\"emptyState\":{\"text\":null}}"))
        }
                .doesNotThrowAnyException()
    }

    @Test
    fun 边界越界拒绝() {
        val base = DslReservedPropsValidator.defaultPropsJson()
        assertThatThrownBy {
            DslReservedPropsValidator.checkProductListProps(
                    JSON.readTree(base.replace("\"pageSize\":10", "\"pageSize\":99")))
        }
                .isInstanceOf(ProblemException::class.java)
                .hasMessageContaining("product-list pagination.pageSize 须为 1-50")
        assertThatThrownBy {
            DslReservedPropsValidator.checkProductListProps(
                    JSON.readTree(base.replace("\"pageSize\":10", "\"pageSize\":0")))
        }
                .hasMessageContaining("product-list pagination.pageSize 须为 1-50")
        assertThatThrownBy {
            DslReservedPropsValidator.checkProductListProps(
                    JSON.readTree(base.replace("\"placeholder\":\"搜索\"", "\"placeholder\":\"" + "长".repeat(33) + "\"")))
        }
                .hasMessageContaining("product-list search.placeholder 最长 32 字")
    }

    @Test
    fun card与itemAction段级必填缺失拒绝() {
        // 对齐前端 AJV required：card / itemAction 段缺失一律 400（其余段仍可缺省）
        val noCard = DslReservedPropsValidator.defaultPropsJson()
                .replace("\"card\":{\"layout\":\"horizontal\",\"showPrice\":true,\"showSummary\":false},", "")
        assertThatThrownBy { DslReservedPropsValidator.checkProductListProps(JSON.readTree(noCard)) }
                .isInstanceOf(ProblemException::class.java)
                .hasMessageContaining("product-list card 段缺失")
        val noItemAction = DslReservedPropsValidator.defaultPropsJson()
                .replace(",\"itemAction\":{\"type\":\"content_detail\"}", "")
        assertThatThrownBy { DslReservedPropsValidator.checkProductListProps(JSON.readTree(noItemAction)) }
                .isInstanceOf(ProblemException::class.java)
                .hasMessageContaining("product-list itemAction 段缺失")
        // 空 props {} 此前「段在场才校验」可过，新契约下同样拒绝
        assertThatThrownBy { DslReservedPropsValidator.checkProductListProps(JSON.createObjectNode()) }
                .isInstanceOf(ProblemException::class.java)
                .hasMessageContaining("product-list card 段缺失")
    }

    @Test
    fun 必填字段缺失拒绝() {
        val noLayout = DslReservedPropsValidator.defaultPropsJson()
                .replace("\"layout\":\"horizontal\",", "")
        assertThatThrownBy { DslReservedPropsValidator.checkProductListProps(JSON.readTree(noLayout)) }
                .isInstanceOf(ProblemException::class.java)
                .hasMessageContaining("product-list card.layout 不可识别: null")
        val noItemAction = DslReservedPropsValidator.defaultPropsJson()
                .replace("{\"type\":\"content_detail\"}", "{}")
        assertThatThrownBy { DslReservedPropsValidator.checkProductListProps(JSON.readTree(noItemAction)) }
                .hasMessageContaining("product-list itemAction.type")
    }

    @Test
    fun itemActionProductDetail跨字段必填pageKey() {
        val base = DslReservedPropsValidator.defaultPropsJson()
        // type=product_detail 时 pageKey 必填：缺失拒绝
        val noPageKey = base.replace("{\"type\":\"content_detail\"}", "{\"type\":\"product_detail\"}")
        assertThatThrownBy { DslReservedPropsValidator.checkProductListProps(JSON.readTree(noPageKey)) }
                .isInstanceOf(ProblemException::class.java)
                .hasMessageContaining("product-list itemAction.pageKey 必填")
        // 空白 pageKey 同样拒绝
        val blankPageKey = base.replace("{\"type\":\"content_detail\"}",
                "{\"type\":\"product_detail\",\"pageKey\":\" \"}")
        assertThatThrownBy { DslReservedPropsValidator.checkProductListProps(JSON.readTree(blankPageKey)) }
                .hasMessageContaining("product-list itemAction.pageKey 必填")
        // 带 pageKey 通过
        val withPageKey = base.replace("{\"type\":\"content_detail\"}",
                "{\"type\":\"product_detail\",\"pageKey\":\"product-detail-main\"}")
        assertThatCode { DslReservedPropsValidator.checkProductListProps(JSON.readTree(withPageKey)) }
                .doesNotThrowAnyException()
        // 超长拒绝（文案与既有边界类一致：最长 64 字）
        val longPageKey = base.replace("{\"type\":\"content_detail\"}",
                "{\"type\":\"product_detail\",\"pageKey\":\"" + "k".repeat(65) + "\"}")
        assertThatThrownBy { DslReservedPropsValidator.checkProductListProps(JSON.readTree(longPageKey)) }
                .hasMessageContaining("product-list itemAction.pageKey 最长 64 字")
    }

    @Test
    fun itemActionContentDetail行为不变() {
        // content_detail 不要求 pageKey，既有页面零改动
        assertThatCode { DslReservedPropsValidator.checkProductListProps(defaults()) }
                .doesNotThrowAnyException()
        // type 枚举两值：product_detail 在集内（缺 pageKey 报必填而非枚举不可识别）
        val base = DslReservedPropsValidator.defaultPropsJson()
        assertThatThrownBy {
            DslReservedPropsValidator.checkProductListProps(JSON.readTree(
                    base.replace("{\"type\":\"content_detail\"}", "{\"type\":\"product_detail\"}")))
        }
                .hasMessageNotContaining("不可识别")
    }

    @Test
    fun itemActionContentDetail携带pageKey拒绝_两分支互斥() {
        // 两端语义对齐（前端 AJV oneOf 两分支互斥）：type≠product_detail 时出现 pageKey → 400
        val base = DslReservedPropsValidator.defaultPropsJson()
        val withPageKey = base.replace("{\"type\":\"content_detail\"}",
                "{\"type\":\"content_detail\",\"pageKey\":\"product-detail-main\"}")
        assertThatThrownBy { DslReservedPropsValidator.checkProductListProps(JSON.readTree(withPageKey)) }
                .isInstanceOf(ProblemException::class.java)
                .hasMessageContaining("content_detail 不支持 pageKey")
        // 反向：product_detail 带 pageKey 仍合法
        val productDetailWithPageKey = base.replace("{\"type\":\"content_detail\"}",
                "{\"type\":\"product_detail\",\"pageKey\":\"product-detail-main\"}")
        assertThatCode { DslReservedPropsValidator.checkProductListProps(JSON.readTree(productDetailWithPageKey)) }
                .doesNotThrowAnyException()
    }

    // ---------- product-detail 保留物料 props 校验（spec 2026-09-16 §二/§四） ----------

    @Test
    fun productDetailProps全段可缺省即合法() {
        // 纯展示型无必填段：{} / props 缺失都合法（缺省列全量回落，spec §二）
        assertThatCode { DslReservedPropsValidator.checkProductDetailProps(JSON.createObjectNode()) }
                .doesNotThrowAnyException()
        assertThatCode { DslReservedPropsValidator.checkProductDetailProps(null) }
                .doesNotThrowAnyException()
        assertThatCode { DslReservedPropsValidator.checkProductDetailProps(JSON.createObjectNode().path("props")) }
                .doesNotThrowAnyException()
    }

    @Test
    fun productDetailProps合法全量通过() {
        val props = JSON.readTree("""
                {"gallery":{"enabled":false},"showPrice":false,"showSummary":false,
                 "showDetail":false,"emptyState":{"text":"该产品已下架"}}""")
        assertThatCode { DslReservedPropsValidator.checkProductDetailProps(props) }
                .doesNotThrowAnyException()
        assertThat(DslReservedPropsValidator.checkProductDetailProps(props)).isSameAs(props)
    }

    @Test
    fun productDetailProps未知顶层键与段内键拒绝() {
        assertThatThrownBy {
            DslReservedPropsValidator.checkProductDetailProps(
                    JSON.readTree("{\"alien\":{}}"))
        }
                .isInstanceOf(ProblemException::class.java)
                .hasMessageContaining("product-detail props 段不可识别: alien")
        assertThatThrownBy {
            DslReservedPropsValidator.checkProductDetailProps(
                    JSON.readTree("{\"gallery\":{\"enabled\":true,\"hacked\":1}}"))
        }
                .hasMessageContaining("product-detail gallery 字段不可识别: hacked")
        assertThatThrownBy {
            DslReservedPropsValidator.checkProductDetailProps(
                    JSON.readTree("{\"emptyState\":{\"text\":\"x\",\"href\":\"y\"}}"))
        }
                .hasMessageContaining("product-detail emptyState 字段不可识别: href")
    }

    @Test
    fun productDetailProps坏类型与超长拒绝() {
        assertThatThrownBy {
            DslReservedPropsValidator.checkProductDetailProps(
                    JSON.readTree("{\"showPrice\":\"yes\"}"))
        }
                .isInstanceOf(ProblemException::class.java)
                .hasMessageContaining("product-detail showPrice 须为布尔")
        assertThatThrownBy {
            DslReservedPropsValidator.checkProductDetailProps(
                    JSON.readTree("{\"showDetail\":1}"))
        }
                .hasMessageContaining("product-detail showDetail 须为布尔")
        assertThatThrownBy {
            DslReservedPropsValidator.checkProductDetailProps(
                    JSON.readTree("{\"gallery\":{\"enabled\":1}}"))
        }
                .hasMessageContaining("product-detail gallery.enabled 须为布尔")
        assertThatThrownBy {
            DslReservedPropsValidator.checkProductDetailProps(
                    JSON.readTree("{\"emptyState\":{\"text\":\"" + "长".repeat(65) + "\"}}"))
        }
                .hasMessageContaining("product-detail emptyState.text 最长 64 字")
        // props 非对象拒绝（直调护栏；经 parseValid 时 Layer2 已先行拦截）
        assertThatThrownBy { DslReservedPropsValidator.checkProductDetailProps(JSON.readTree("\"oops\"")) }
                .hasMessageContaining("product-detail props 须为对象")
    }

    companion object {
        private val JSON = JsonMapper()
    }
}
