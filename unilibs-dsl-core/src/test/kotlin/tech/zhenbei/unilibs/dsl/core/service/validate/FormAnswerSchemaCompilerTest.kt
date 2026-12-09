package tech.zhenbei.unilibs.dsl.core.service.validate

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper

/**
 * 提交契约编译器测试：与 @unilibs/form-schema compileAnswerSchema 同形
 * （设计标准 §3.3；spec 2026-09-15-remaining-work §二）。
 */
class FormAnswerSchemaCompilerTest {

    private fun compile(formJson: String): JsonNode {
        return FormAnswerSchemaCompiler.compileNode(JSON.readTree(formJson))
    }

    @Test
    fun elementTypeMappingsFollowTsContract() {
        val contract = compile("""
                {"schemaVersion":"1.0",
                 "form":{"id":"f","formKey":"f","name":"n"},
                 "pages":[{"id":"p1","elements":[
                    {"id":"name","type":"input","label":"称呼","maxLength":20},
                    {"id":"bio","type":"textarea","label":"简介"},
                    {"id":"age","type":"number","label":"年龄","minimum":0,"maximum":120},
                    {"id":"channel","type":"single-choice","label":"渠道","options":[{"value":"app","label":"App"},{"value":"ad","label":"广告"}]},
                    {"id":"tags","type":"multi-choice","label":"标签","options":[{"value":"a","label":"A"}]},
                    {"id":"day","type":"date","label":"日期"},
                    {"id":"score","type":"rating","label":"评分"},
                    {"id":"star","type":"rating","label":"评分","maximum":10}
                 ]}]}
                """)

        val properties = contract.path("properties")
        assertEquals("string", properties.path("name").path("type").asText())
        assertEquals(20, properties.path("name").path("maxLength").asInt())
        assertEquals("string", properties.path("bio").path("type").asText())
        assertTrue(properties.path("bio").path("maxLength").isMissingNode)

        assertEquals("number", properties.path("age").path("type").asText())
        assertEquals(0.0, properties.path("age").path("minimum").asDouble())
        assertEquals(120.0, properties.path("age").path("maximum").asDouble())

        assertEquals("string", properties.path("channel").path("type").asText())
        assertEquals(2, properties.path("channel").path("enum").size())
        assertEquals("app", properties.path("channel").path("enum")[0].asText())

        assertEquals("array", properties.path("tags").path("type").asText())
        assertEquals("string", properties.path("tags").path("items").path("type").asText())
        assertEquals("a", properties.path("tags").path("items").path("enum")[0].asText())
        assertTrue(properties.path("tags").path("uniqueItems").asBoolean())

        assertEquals("string", properties.path("day").path("type").asText())

        assertEquals("integer", properties.path("score").path("type").asText())
        assertEquals(1, properties.path("score").path("minimum").asInt())
        assertEquals(5, properties.path("score").path("maximum").asInt())
        assertEquals(10, properties.path("star").path("maximum").asInt())

        assertTrue(contract.path("additionalProperties").isBoolean)
        assertFalse(contract.path("additionalProperties").asBoolean())
        // 与 TS 同形：不带 $schema 字段
        assertTrue(contract.path("\$schema").isMissingNode)
    }

    @Test
    fun requiredBoundaryExcludesConditionalElements() {
        val contract = compile("""
                {"schemaVersion":"1.0",
                 "form":{"id":"f","formKey":"f","name":"n"},
                 "pages":[{"id":"p1","elements":[
                    {"id":"channel","type":"single-choice","label":"渠道","required":true,
                     "options":[{"value":"other","label":"其他"},{"value":"app","label":"App"}]},
                    {"id":"detail","type":"textarea","label":"说明","required":true}
                 ]}],
                 "logic":[{"target":"detail","visibleWhen":{"elementId":"channel","op":"eq","value":"other"}}]
                }
                """)

        // 条件可见的 detail 不进顶层 required；channel 进
        assertEquals(1, contract.path("required").size())
        assertEquals("channel", contract.path("required")[0].asText())
    }

    @Test
    fun compileThroughKernelContractInterfaceProducesSchemaString() {
        val formJson = """
                {"schemaVersion":"1.0","form":{"id":"f","formKey":"f","name":"n"},
                 "pages":[{"id":"p1","elements":[{"id":"name","type":"input","label":"称呼","required":true}]}]}
                """
        val schema = FormAnswerSchemaCompiler.INSTANCE.compile(formJson)
        assertTrue(schema.contains("\"type\":\"object\""))
        assertTrue(schema.contains("\"required\":[\"name\"]"))
        assertTrue(schema.contains("\"additionalProperties\":false"))
    }

    // ----- FSML V2（spec 2026-09-17 §一，与 TS compileAnswerSchema 镜像） ----------

    @Test
    fun fileUploadContractIsArrayOfObjectsWithNameUrl() {
        val contract = compile("""
                {"schemaVersion":"1.0","form":{"id":"f","formKey":"f","name":"n"},
                 "pages":[{"id":"p1","elements":[
                   {"id":"receipt","type":"file-upload","label":"回执","required":true,"maxCount":3},
                   {"id":"optional-file","type":"file-upload","label":"选传"}
                 ]}]}
                """)
        val receipt = contract.path("properties").path("receipt")
        assertEquals("array", receipt.path("type").asText())
        assertEquals(1, receipt.path("minItems").asInt())
        assertEquals(3, receipt.path("maxItems").asInt())
        val items = receipt.path("items")
        assertEquals("object", items.path("type").asText())
        assertEquals("name", items.path("required")[0].asText())
        assertEquals("url", items.path("required")[1].asText())
        assertFalse(items.path("additionalProperties").asBoolean())
        assertEquals("string", items.path("properties").path("name").path("type").asText())
        assertEquals(128, items.path("properties").path("name").path("maxLength").asInt())
        assertEquals("string", items.path("properties").path("url").path("type").asText())
        assertEquals(256, items.path("properties").path("url").path("maxLength").asInt())
        assertEquals("^https?://", items.path("properties").path("url").path("pattern").asText())
        // 非必填文件：无 minItems，缺省 maxCount=1
        val optionalFile = contract.path("properties").path("optional-file")
        assertEquals(1, optionalFile.path("maxItems").asInt())
        assertTrue(optionalFile.path("minItems").isMissingNode)
    }

    @Test
    fun matrixContractIsObjectWithRowProperties() {
        val contract = compile("""
                {"schemaVersion":"1.0","form":{"id":"f","formKey":"f","name":"n"},
                 "pages":[{"id":"p1","elements":[
                   {"id":"grid","type":"matrix","label":"矩阵","required":true,
                    "rows":["价格","服务"],"columns":["满意","一般"]},
                   {"id":"soft","type":"matrix","label":"选填矩阵","rows":["a"],"columns":["x"]}
                 ]}]}
                """)
        val grid = contract.path("properties").path("grid")
        assertEquals("object", grid.path("type").asText())
        assertFalse(grid.path("additionalProperties").asBoolean())
        assertEquals("价格", grid.path("required")[0].asText())
        assertEquals("服务", grid.path("required")[1].asText())
        assertEquals("string", grid.path("properties").path("价格").path("type").asText())
        assertEquals("满意", grid.path("properties").path("价格").path("enum")[0].asText())
        assertEquals("一般", grid.path("properties").path("价格").path("enum")[1].asText())
        // 非必填矩阵：无顶层行 required
        assertTrue(contract.path("properties").path("soft").path("required").isMissingNode)
    }

    @Test
    fun imageChoiceContractUsesValueEnumLikeSingleChoice() {
        val contract = compile("""
                {"schemaVersion":"1.0","form":{"id":"f","formKey":"f","name":"n"},
                 "pages":[{"id":"p1","elements":[
                   {"id":"cover","type":"image-choice","label":"封面","required":true,"options":[
                     {"value":"light","label":"明亮","imageUrl":"https://cdn.example.com/l.png"},
                     {"value":"dark","label":"暗色"}]}
                 ]}]}
                """)
        val cover = contract.path("properties").path("cover")
        assertEquals("string", cover.path("type").asText())
        assertEquals("light", cover.path("enum")[0].asText())
        assertEquals("dark", cover.path("enum")[1].asText())
        assertEquals("cover", contract.path("required")[0].asText())
        // imageUrl 不进提交契约（只有 value 枚举）
        assertEquals(2, cover.path("enum").size())
    }

    @Test
    fun setValueTargetExcludedFromRequiredLikeVisibleWhenTarget() {
        val contract = compile("""
                {"schemaVersion":"1.0","form":{"id":"f","formKey":"f","name":"n"},
                 "pages":[{"id":"p1","elements":[
                   {"id":"receipt","type":"file-upload","label":"回执","required":true,"maxCount":3},
                   {"id":"grid","type":"matrix","label":"矩阵","required":true,"rows":["价格"],"columns":["满意"]},
                   {"id":"cover","type":"image-choice","label":"封面","required":true,"options":[{"value":"dark","label":"暗色"}]},
                   {"id":"promo","type":"input","label":"优惠码","required":true},
                   {"id":"nickname","type":"input","label":"称呼","required":true}
                 ]}],
                 "logic":[{"target":"promo","visibleWhen":{"elementId":"cover","op":"eq","value":"dark"},
                           "setValue":{"elementId":"nickname","value":"神秘访客"}}]}
                """)
        // promo 是 visibleWhen 目标、nickname 是 setValue 目标——均 required:true 但被排除
        assertEquals(3, contract.path("required").size())
        assertEquals("receipt", contract.path("required")[0].asText())
        assertEquals("grid", contract.path("required")[1].asText())
        assertEquals("cover", contract.path("required")[2].asText())
    }

    companion object {
        private val JSON = JsonMapper.builder().build()
    }
}
