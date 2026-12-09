package tech.zhenbei.unilibs.dsl.core.service.validate

import tech.zhenbei.unilibs.rest.problem.ProblemException

import org.junit.jupiter.api.Test

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy

/**
 * 服务端 Page JSON 结构校验拒绝矩阵（原方案 §34：服务端权威校验）。
 */
class DslPageJsonValidatorTest {

    @Test
    fun 合法页通过并返回根节点() {
        val root = DslPageJsonValidator.parseValid(VALID_PAGE)
        assertThat(root.path("page").path("root").path("type").asText()).isEqualTo("page")
    }

    @Test
    fun 空白与超限与坏JSON拒绝() {
        assertThatThrownBy { DslPageJsonValidator.parseValid(null) }
                .isInstanceOf(ProblemException::class.java)
        assertThatThrownBy { DslPageJsonValidator.parseValid("  ") }
                .isInstanceOf(ProblemException::class.java)
        assertThatThrownBy { DslPageJsonValidator.parseValid("x".repeat(DslPageJsonValidator.MAX_JSON_LENGTH + 1)) }
                .isInstanceOf(ProblemException::class.java)
        assertThatThrownBy { DslPageJsonValidator.parseValid("{\"schemaVersion\":") }
                .isInstanceOf(ProblemException::class.java)
    }

    @Test
    fun schemaVersion非目标版本拒绝() {
        val page = VALID_PAGE.replace("\"1.0\"", "\"2.0\"")
        assertThatThrownBy { DslPageJsonValidator.parseValid(page) }
                .isInstanceOf(ProblemException::class.java)
                .hasMessageContaining("Migrator")
    }

    @Test
    fun 节点id重复拒绝() {
        val page = VALID_PAGE.replace("\"grid-1-img-1\"", "\"banner-1\"")
        assertThatThrownBy { DslPageJsonValidator.parseValid(page) }
                .isInstanceOf(ProblemException::class.java)
                .hasMessageContaining("重复")
    }

    @Test
    fun 节点type大写拒绝() {
        val page = VALID_PAGE.replace("\"banner\"", "\"Banner\"")
        assertThatThrownBy { DslPageJsonValidator.parseValid(page) }
                .isInstanceOf(ProblemException::class.java)
                .hasMessageContaining("type")
    }

    @Test
    fun children非数组拒绝() {
        val page = VALID_PAGE.replace("\"children\": [", "\"children\": \"oops\",\"x\": [")
        assertThatThrownBy { DslPageJsonValidator.parseValid(page) }
                .isInstanceOf(ProblemException::class.java)
    }

    @Test
    fun 空页编解码往返合法() {
        val empty = DslPageJsonValidator.emptyPageJson("活动页")
        assertThat(DslPageJsonValidator.parseValid(empty)).isNotNull()
        assertThat(empty).contains("\"portal-page\"").contains("\"root\"").contains("\"page\"")
    }

    // ---------- M5 Data/Action 权威校验 ----------

    @Test
    fun M5数据源与绑定合法通过() {
        var page = VALID_PAGE.replace("\"dataSources\": {}", """
                "dataSources": {"contentFeed": {"type": "contentFeed", "limit": 10, "catalogUuid": null}}
                """)
        page = page.replace("{\"id\": \"banner-1\", \"type\": \"banner\", \"props\": {\"items\": []}}", FEED_NODE)
        assertThat(DslPageJsonValidator.parseValid(page)).isNotNull()
    }

    @Test
    fun request数据源合法通过_非法url与方法拒绝() {
        // 合法：http(s) 绝对地址 / 根相对路径，GET（method 缺省 GET）
        val absolute = VALID_PAGE.replace("\"dataSources\": {}", """
                "dataSources": {"remote": {"type": "request", "method": "GET", "url": "https://api.example.com/recommend"}}
                """)
        assertThat(DslPageJsonValidator.parseValid(absolute)).isNotNull()
        val relative = VALID_PAGE.replace("\"dataSources\": {}", """
                "dataSources": {"local": {"type": "request", "url": "/api/v1/public/widgets"}}
                """)
        assertThat(DslPageJsonValidator.parseValid(relative)).isNotNull()

        // 非法：非 http(s)、非 GET、缺 url、超长 url
        val badPages = arrayOf(
                VALID_PAGE.replace("\"dataSources\": {}", """
                        "dataSources": {"bad": {"type": "request", "url": "ftp://x/y"}}
                        """),
                VALID_PAGE.replace("\"dataSources\": {}", """
                        "dataSources": {"bad": {"type": "request", "method": "POST", "url": "https://api.example.com/x"}}
                        """),
                VALID_PAGE.replace("\"dataSources\": {}", """
                        "dataSources": {"bad": {"type": "request"}}
                        """),
                VALID_PAGE.replace("\"dataSources\": {}", """
                        "dataSources": {"bad": {"type": "request", "url": "https://example.com/%s"}}
                        """.format("x".repeat(600))),
        )
        for (page in badPages) {
            assertThatThrownBy { DslPageJsonValidator.parseValid(page) }
                    .isInstanceOf(ProblemException::class.java)
                    .hasMessageContaining("数据源 bad")
        }
    }

    @Test
    fun request数据源未知字段拒绝_白名单镜像前端() {
        // 镜像 @unilibs/dvml-schema dataSourceSchemaJson oneOf 的 request 分支
        // （additionalProperties: false，字段仅 type/method/url）：未知键 → 400
        val page = VALID_PAGE.replace("\"dataSources\": {}", """
                "dataSources": {"bad": {"type": "request", "url": "/x", "foo": 1}}
                """)
        assertThatThrownBy { DslPageJsonValidator.parseValid(page) }
                .isInstanceOf(ProblemException::class.java)
                .hasMessageContaining("request 数据源")
                .hasMessageContaining("foo")
        // 白名单内全字段仍合法
        val full = VALID_PAGE.replace("\"dataSources\": {}", """
                "dataSources": {"ok": {"type": "request", "method": "GET", "url": "https://api.example.com/x"}}
                """)
        assertThat(DslPageJsonValidator.parseValid(full)).isNotNull()
    }

    @Test
    fun 数据源类型未知拒绝() {
        val page = VALID_PAGE.replace("\"dataSources\": {}", """
                "dataSources": {"evil": {"type": "graphql", "url": "http://intranet.local"}}
                """)
        assertThatThrownBy { DslPageJsonValidator.parseValid(page) }
                .isInstanceOf(ProblemException::class.java)
                .hasMessageContaining("类型不可识别")
    }

    @Test
    fun 数据源limit越界拒绝() {
        val page = VALID_PAGE.replace("\"dataSources\": {}", """
                "dataSources": {"contentFeed": {"type": "contentFeed", "limit": 99}}
                """)
        assertThatThrownBy { DslPageJsonValidator.parseValid(page) }
                .isInstanceOf(ProblemException::class.java)
                .hasMessageContaining("limit")
    }

    // ---------- productFeed 数据源（镜像 @unilibs/dvml-schema dataSourceSchemaJson oneOf） ----------

    @Test
    fun productFeed数据源合法通过() {
        val full = VALID_PAGE.replace("\"dataSources\": {}", """
                "dataSources": {"goodsFeed": {"type": "productFeed", "limit": 20, "catalogUuid": "cat-1", "keyword": "衬衫", "sort": "title"}}
                """)
        assertThat(DslPageJsonValidator.parseValid(full)).isNotNull()
        // 全字段可缺省：仅 type 也合法（其余走运行时缺省）
        val minimal = VALID_PAGE.replace("\"dataSources\": {}", """
                "dataSources": {"goodsFeed": {"type": "productFeed"}}
                """)
        assertThat(DslPageJsonValidator.parseValid(minimal)).isNotNull()
        // 节点 data.source 绑定照常工作
        val bound = full.replace("{\"id\": \"banner-1\", \"type\": \"banner\", \"props\": {\"items\": []}}",
                "{\"id\": \"goods-1\", \"type\": \"goods-list\", \"props\": {}, \"data\": {\"source\": \"goodsFeed\"}}")
        assertThat(DslPageJsonValidator.parseValid(bound)).isNotNull()
    }

    @Test
    fun productFeed数据源坏字段拒绝_文案含productFeed数据源() {
        val badSources = arrayOf(
                "\"dataSources\": {\"goods\": {\"type\": \"productFeed\", \"limit\": 0}}",
                "\"dataSources\": {\"goods\": {\"type\": \"productFeed\", \"limit\": 99}}",
                "\"dataSources\": {\"goods\": {\"type\": \"productFeed\", \"sort\": \"price\"}}",
                "\"dataSources\": {\"goods\": {\"type\": \"productFeed\", \"catalogUuid\": 42}}",
                "\"dataSources\": {\"goods\": {\"type\": \"productFeed\", \"catalogUuid\": \"" + "c".repeat(65) + "\"}}",
                "\"dataSources\": {\"goods\": {\"type\": \"productFeed\", \"keyword\": 42}}",
                "\"dataSources\": {\"goods\": {\"type\": \"productFeed\", \"alien\": 1}}",
        )
        for (dataSource in badSources) {
            val page = VALID_PAGE.replace("\"dataSources\": {}", dataSource)
            assertThatThrownBy { DslPageJsonValidator.parseValid(page) }
                    .isInstanceOf(ProblemException::class.java)
                    .hasMessageContaining("productFeed 数据源")
        }
    }

    @Test
    fun contentFeed数据源可空与边界合法通过() {
        // keyword / catalogUuid 均可空（镜像前端 ['string', 'null']）
        val nullable = VALID_PAGE.replace("\"dataSources\": {}", """
                "dataSources": {"feed": {"type": "contentFeed", "keyword": null, "catalogUuid": null}}
                """)
        assertThat(DslPageJsonValidator.parseValid(nullable)).isNotNull()
        // 边界 64 字合法（镜像前端 maxLength: 64，无 minLength）
        val edge = VALID_PAGE.replace("\"dataSources\": {}", """
                "dataSources": {"feed": {"type": "contentFeed", "catalogUuid": "%s", "keyword": "%s"}}
                """.format("c".repeat(64), "k".repeat(64)))
        assertThat(DslPageJsonValidator.parseValid(edge)).isNotNull()
    }

    @Test
    fun contentFeed数据源坏字段拒绝_文案含contentFeed数据源() {
        val badSources = arrayOf(
                "\"dataSources\": {\"feed\": {\"type\": \"contentFeed\", \"alien\": 1}}",
                "\"dataSources\": {\"feed\": {\"type\": \"contentFeed\", \"catalogUuid\": \"" + "c".repeat(65) + "\"}}",
                "\"dataSources\": {\"feed\": {\"type\": \"contentFeed\", \"keyword\": \"" + "k".repeat(65) + "\"}}",
                "\"dataSources\": {\"feed\": {\"type\": \"contentFeed\", \"keyword\": 42}}",
                "\"dataSources\": {\"feed\": {\"type\": \"contentFeed\", \"catalogUuid\": 42}}",
        )
        for (dataSource in badSources) {
            val page = VALID_PAGE.replace("\"dataSources\": {}", dataSource)
            assertThatThrownBy { DslPageJsonValidator.parseValid(page) }
                    .isInstanceOf(ProblemException::class.java)
                    .hasMessageContaining("contentFeed 数据源")
        }
    }

    @Test
    fun productFeed数据源keyword可空通过() {
        val page = VALID_PAGE.replace("\"dataSources\": {}", """
                "dataSources": {"goodsFeed": {"type": "productFeed", "keyword": null, "catalogUuid": null}}
                """)
        assertThat(DslPageJsonValidator.parseValid(page)).isNotNull()
    }

    @Test
    fun productFeed数据源sort扩展四值通过() {
        // 前端 14a0be8 扩展 price_asc/price_desc，服务端镜像同枚举
        val asc = VALID_PAGE.replace("\"dataSources\": {}", """
                "dataSources": {"goodsFeed": {"type": "productFeed", "sort": "price_asc"}}
                """)
        assertThat(DslPageJsonValidator.parseValid(asc)).isNotNull()
        val desc = VALID_PAGE.replace("\"dataSources\": {}", """
                "dataSources": {"goodsFeed": {"type": "productFeed", "sort": "price_desc"}}
                """)
        assertThat(DslPageJsonValidator.parseValid(desc)).isNotNull()
    }

    @Test
    fun 绑定未声明数据源拒绝() {
        val page = VALID_PAGE.replace("{\"id\": \"banner-1\", \"type\": \"banner\", \"props\": {\"items\": []}}",
                "{\"id\": \"banner-1\", \"type\": \"banner\", \"data\": {\"source\": \"nope\"}}")
        assertThatThrownBy { DslPageJsonValidator.parseValid(page) }
                .isInstanceOf(ProblemException::class.java)
                .hasMessageContaining("未定义的数据源")
    }

    @Test
    fun navigate目标不在路由注册表拒绝() {
        val page = VALID_PAGE.replace("{\"id\": \"banner-1\", \"type\": \"banner\", \"props\": {\"items\": []}}",
                "{\"id\": \"banner-1\", \"type\": \"banner\", \"events\": {\"tap\": {\"type\": \"navigate\", \"target\": \"javascript:alert(1)\"}}}")
        assertThatThrownBy { DslPageJsonValidator.parseValid(page) }
                .isInstanceOf(ProblemException::class.java)
                .hasMessageContaining("路由注册表")
    }

    @Test
    fun openUrl非http拒绝() {
        val page = VALID_PAGE.replace("{\"id\": \"banner-1\", \"type\": \"banner\", \"props\": {\"items\": []}}",
                "{\"id\": \"banner-1\", \"type\": \"banner\", \"events\": {\"tap\": {\"type\": \"openUrl\", \"url\": \"ftp://x\"}}}")
        assertThatThrownBy { DslPageJsonValidator.parseValid(page) }
                .isInstanceOf(ProblemException::class.java)
                .hasMessageContaining("http")
    }

    @Test
    fun 动作未知字段拒绝() {
        val page = VALID_PAGE.replace("{\"id\": \"banner-1\", \"type\": \"banner\", \"props\": {\"items\": []}}",
                "{\"id\": \"banner-1\", \"type\": \"banner\", \"events\": {\"tap\": {\"type\": \"back\", \"url\": \"https://x\"}}}")
        assertThatThrownBy { DslPageJsonValidator.parseValid(page) }
                .isInstanceOf(ProblemException::class.java)
                .hasMessageContaining("未知字段")
    }

    @Test
    fun 全部五动作合法通过() {
        val replacements = """
                {"id": "n-1", "type": "banner", "events": {"tap": {"type": "navigate", "target": "dvml:about"}}},
                    {"id": "n-2", "type": "banner", "events": {"tap": {"type": "back"}}},
                    {"id": "n-3", "type": "banner", "events": {"tap": {"type": "openUrl", "url": "https://example.com"}}},
                    {"id": "n-4", "type": "banner", "events": {"tap": {"type": "toast", "text": "你好"}}},
                    {"id": "n-5", "type": "banner", "events": {"tap": {"type": "share", "title": "分享"}}},
                    {"id": "grid-1", "type": "grid", "props": {"columns": 2}, "children": [
                      {"id": "grid-1-img-1", "type": "image", "props": {"src": "https://cdn.example.com/1.png"}}
                    ]}
                """
        val page = VALID_PAGE.replace("""
                {"id": "banner-1", "type": "banner", "props": {"items": []}},
                    {"id": "grid-1", "type": "grid", "props": {"columns": 2}, "children": [
                      {"id": "grid-1-img-1", "type": "image", "props": {"src": "https://cdn.example.com/1.png"}}
                    ]}
                """, replacements)
        assertThat(DslPageJsonValidator.parseValid(page)).isNotNull()
    }

    // ---------- P1 product-list 保留物料 SEMANTIC 定向校验（spec v2 §2.2） ----------

    private fun withProductList(propsJson: String): String {
        return VALID_PAGE.replace("{\"id\": \"banner-1\", \"type\": \"banner\", \"props\": {\"items\": []}}",
                "{\"id\": \"product-list-1\", \"type\": \"product-list\", \"props\": " + propsJson + "}")
    }

    @Test
    fun 含合法productList节点的页面通过() {
        assertThat(DslPageJsonValidator.parseValid(withProductList(DslReservedPropsValidator.defaultPropsJson())))
                .isNotNull()
    }

    @Test
    fun 嵌套在children中的productList同样受校验且合法通过() {
        val page = VALID_PAGE.replace(
                "{\"id\": \"grid-1-img-1\", \"type\": \"image\", \"props\": {\"src\": \"https://cdn.example.com/1.png\"}}",
                "{\"id\": \"grid-1-pl-1\", \"type\": \"product-list\", \"props\": "
                        + DslReservedPropsValidator.defaultPropsJson() + "}")
        assertThat(DslPageJsonValidator.parseValid(page)).isNotNull()
    }

    @Test
    fun productListProps非法拒绝_文案含productList() {
        val badProps = DslReservedPropsValidator.defaultPropsJson()
                .replace("\"layout\":\"horizontal\"", "\"layout\":\"waterfall\"")
        assertThatThrownBy { DslPageJsonValidator.parseValid(withProductList(badProps)) }
                .isInstanceOf(ProblemException::class.java)
                .hasMessageContaining("product-list")
    }

    @Test
    fun productListProps缺失拒绝() {
        val page = VALID_PAGE.replace("{\"id\": \"banner-1\", \"type\": \"banner\", \"props\": {\"items\": []}}",
                "{\"id\": \"product-list-1\", \"type\": \"product-list\"}")
        assertThatThrownBy { DslPageJsonValidator.parseValid(page) }
                .isInstanceOf(ProblemException::class.java)
                .hasMessageContaining("product-list props 缺失或非对象")
    }

    @Test
    fun 无productList物料的既有页面零影响() {
        // VALID_PAGE（banner/grid/image 自由物料，无 product-list 节点）：SEMANTIC 规则不改变既有校验行为
        assertThat(DslPageJsonValidator.parseValid(VALID_PAGE)).isNotNull()
        assertThat(DslPageJsonValidator.parseValid(DslPageJsonValidator.emptyPageJson("活动页"))).isNotNull()
    }

    // ---------- P2 product-detail 保留物料 SEMANTIC 定向校验（spec 2026-09-16 §四） ----------

    private fun withProductDetail(propsJson: String): String {
        return VALID_PAGE.replace("{\"id\": \"banner-1\", \"type\": \"banner\", \"props\": {\"items\": []}}",
                "{\"id\": \"product-detail-1\", \"type\": \"product-detail\", \"props\": " + propsJson + "}")
    }

    @Test
    fun 含合法productDetail节点的页面通过() {
        assertThat(DslPageJsonValidator.parseValid(withProductDetail(
                "{\"gallery\":{\"enabled\":true},\"showPrice\":true,\"showSummary\":true,\"showDetail\":true,"
                        + "\"emptyState\":{\"text\":\"暂无产品\"}}"))).isNotNull()
        // 纯展示型无必填段：props 整体缺省同样合法（缺省列全量回落）
        assertThat(DslPageJsonValidator.parseValid(VALID_PAGE.replace(
                "{\"id\": \"banner-1\", \"type\": \"banner\", \"props\": {\"items\": []}}",
                "{\"id\": \"product-detail-1\", \"type\": \"product-detail\"}"))).isNotNull()
    }

    @Test
    fun productDetailProps未知键拒绝_文案含productDetail() {
        assertThatThrownBy { DslPageJsonValidator.parseValid(withProductDetail("{\"alien\":{}}")) }
                .isInstanceOf(ProblemException::class.java)
                .hasMessageContaining("product-detail props 段不可识别: alien")
        assertThatThrownBy { DslPageJsonValidator.parseValid(withProductDetail("{\"showDetail\":\"yes\"}")) }
                .hasMessageContaining("product-detail showDetail 须为布尔")
    }

    @Test
    fun productDetailEmptyState超长拒绝() {
        assertThatThrownBy {
            DslPageJsonValidator.parseValid(
                    withProductDetail("{\"emptyState\":{\"text\":\"" + "长".repeat(65) + "\"}}"))
        }
                .isInstanceOf(ProblemException::class.java)
                .hasMessageContaining("product-detail emptyState.text 最长 64 字")
    }

    @Test
    fun 嵌套在children中的productDetail同样受校验() {
        val page = VALID_PAGE.replace(
                "{\"id\": \"grid-1-img-1\", \"type\": \"image\", \"props\": {\"src\": \"https://cdn.example.com/1.png\"}}",
                "{\"id\": \"grid-1-pd-1\", \"type\": \"product-detail\", \"props\": {\"alien\": 1}}")
        assertThatThrownBy { DslPageJsonValidator.parseValid(page) }
                .isInstanceOf(ProblemException::class.java)
                .hasMessageContaining("product-detail props 段不可识别: alien")
    }

    @Test
    fun 无productDetail物料的既有页面零影响() {
        // 自由物料页与 product-list 页都不受 product-detail 定向分支影响
        assertThat(DslPageJsonValidator.parseValid(VALID_PAGE)).isNotNull()
        assertThat(DslPageJsonValidator.parseValid(withProductList(DslReservedPropsValidator.defaultPropsJson())))
                .isNotNull()
    }

    // ---------- 保留物 type→校验器显式注册表分发（spec 2026-09-17 定稿 §1.2/R4） ----------

    @Test
    fun 注册表分发给各自校验器_同一未知键文案按保留物类型区分() {
        // walkReservedMaterials 经 RESERVED_VALIDATORS 注册表按 type 分发：
        // 同一未知键 alien 在两类保留物上分别命中各自校验器，拒绝文案按类型区分
        val listAlien = DslReservedPropsValidator.defaultPropsJson()
                .replace("{\"source\":", "{\"alien\":{},\"source\":")
        assertThatThrownBy { DslPageJsonValidator.parseValid(withProductList(listAlien)) }
                .isInstanceOf(ProblemException::class.java)
                .hasMessageContaining("product-list props 段不可识别: alien")
        assertThatThrownBy { DslPageJsonValidator.parseValid(withProductDetail("{\"alien\":{}}")) }
                .isInstanceOf(ProblemException::class.java)
                .hasMessageContaining("product-detail props 段不可识别: alien")
        // 注册表 miss（未知保留物类型，理论上不可达）保持既有行为：自由物料 props
        // 不进定向校验（若误路由进任一保留物校验器，「段不可识别」早已拒绝）
        assertThat(DslPageJsonValidator.parseValid(VALID_PAGE.replace(
                "{\"id\": \"banner-1\", \"type\": \"banner\", \"props\": {\"items\": []}}",
                "{\"id\": \"free-1\", \"type\": \"banner\", \"props\": {\"alien\": {}}}"))).isNotNull()
    }

    companion object {
        private val VALID_PAGE = """
            {
              "schemaVersion": "1.0",
              "page": {
                "id": "portal-home",
                "name": "门户首页",
                "root": {
                  "id": "root",
                  "type": "page",
                  "props": {"backgroundColor": "#f5f6f8"},
                  "children": [
                    {"id": "banner-1", "type": "banner", "props": {"items": []}},
                    {"id": "grid-1", "type": "grid", "props": {"columns": 2}, "children": [
                      {"id": "grid-1-img-1", "type": "image", "props": {"src": "https://cdn.example.com/1.png"}}
                    ]}
                  ]
                }
              },
              "theme": {},
              "dataSources": {}
            }
            """

        private val FEED_NODE = """
            {"id": "feed-1", "type": "content-list", "props": {"source": "contentFeed"}, "data": {"source": "contentFeed"}}
            """
    }
}
