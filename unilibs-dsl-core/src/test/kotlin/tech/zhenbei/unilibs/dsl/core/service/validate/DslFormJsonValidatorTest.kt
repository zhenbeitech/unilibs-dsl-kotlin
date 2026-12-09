package tech.zhenbei.unilibs.dsl.core.service.validate

import tech.zhenbei.unilibs.rest.problem.ProblemException

import org.junit.jupiter.api.Test
import org.springframework.http.HttpStatus
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import tools.jackson.databind.node.ObjectNode

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatCode
import org.assertj.core.api.Assertions.assertThatThrownBy

/**
 * FSML V2 协议（spec 2026-09-17 §一）服务端校验：file-upload / matrix /
 * image-choice / setValue / labelI18n——与 @unilibs/form-schema
 * validator.test.ts「FSML V2 协议」describe 镜像（双端同构）。
 * schemaVersion 仍 '1.0'，全部为可选字段/新元素，既有 8 元素零削弱。
 */
class DslFormJsonValidatorTest {

    /**
     * 结构非法 → 400 reason 文案；合法 → null
     */
    private fun invalidReason(formJson: String): String? {
        return try {
            DslFormJsonValidator.parseValid(formJson)
            null
        } catch (exception: ProblemException) {
            assertThat(exception.code).isEqualTo("bad_request")
            exception.message
        }
    }

    /**
     * 替换 V2 表单第一个元素（receipt/file-upload）的字段
     */
    private fun withReceiptProp(name: String, value: JsonNode): String {
        val form = readTree(v2FormJson())
        (form.path("pages")[0].path("elements")[0] as ObjectNode).set(name, value)
        return form.toString()
    }

    private fun withMatrixProps(name: String, value: JsonNode): String {
        val form = readTree(v2FormJson())
        (form.path("pages")[0].path("elements")[1] as ObjectNode).set(name, value)
        return form.toString()
    }

    private fun withCoverOptions(options: JsonNode): String {
        val form = readTree(v2FormJson())
        (form.path("pages")[0].path("elements")[2] as ObjectNode).set("options", options)
        return form.toString()
    }

    private fun withLogicSetValue(setValue: JsonNode): String {
        val form = readTree(v2FormJson())
        (form.path("logic")[0] as ObjectNode).set("setValue", setValue)
        return form.toString()
    }

    // ----- 全层校验 ----------------------------------------------------------

    @Test
    fun v2FormPassesAllLayersAndLegacyTypesUnweakened() {
        assertThat(invalidReason(v2FormJson())).isNull()

        // 既有 8 元素（input/textarea/number/single/multi/dropdown/date/rating）零削弱
        val legacy = """
                {"schemaVersion":"1.0","form":{"id":"legacy","formKey":"legacy","name":"旧元素"},
                 "pages":[{"id":"p1","elements":[
                   {"id":"name","type":"input","label":"称呼","maxLength":20},
                   {"id":"bio","type":"textarea","label":"简介","maxLength":500},
                   {"id":"age","type":"number","label":"年龄","minimum":0,"maximum":120},
                   {"id":"channel","type":"single-choice","label":"渠道","options":[{"value":"app","label":"App"}]},
                   {"id":"tags","type":"multi-choice","label":"标签","options":[{"value":"a","label":"A"}]},
                   {"id":"source","type":"dropdown","label":"来源","options":[{"value":"ad","label":"广告"}]},
                   {"id":"day","type":"date","label":"日期"},
                   {"id":"score","type":"rating","label":"评分","maximum":5}
                 ]}]}
                """
        assertThat(invalidReason(legacy)).isNull()
    }

    // ----- file-upload props 边界 ---------------------------------------------

    @Test
    fun fileUploadPropBoundaries() {
        // accept 1-10 项非空字符串
        assertThat(invalidReason(withReceiptProp("accept", readTree(arrayJson(11, "\"image/*\"")))))
                .contains("file-upload 元素 receipt accept 须为 1-10 项的非空字符串")
        assertThat(invalidReason(withReceiptProp("accept", readTree("[\"\"]"))))
                .contains("file-upload 元素 receipt accept 须为 1-10 项的非空字符串")
        // maxSizeMb 1-50
        assertThat(invalidReason(withReceiptProp("maxSizeMb", readTree("51"))))
                .contains("file-upload 元素 receipt maxSizeMb 须为 1-50")
        assertThat(invalidReason(withReceiptProp("maxSizeMb", readTree("0.5"))))
                .contains("file-upload 元素 receipt maxSizeMb 须为 1-50")
        // maxCount 1-5 整数
        assertThat(invalidReason(withReceiptProp("maxCount", readTree("6"))))
                .contains("file-upload 元素 receipt maxCount 须为 1-5")
        assertThat(invalidReason(withReceiptProp("maxCount", readTree("0"))))
                .contains("file-upload 元素 receipt maxCount 须为 1-5")
        // 合法边界放行
        assertThat(invalidReason(withReceiptProp("maxSizeMb", readTree("50")))).isNull()
        assertThat(invalidReason(withReceiptProp("maxCount", readTree("5")))).isNull()
    }

    // ----- matrix props 边界 ---------------------------------------------------

    @Test
    fun matrixPropBoundaries() {
        assertThat(invalidReason(matrixWithout("rows"))).contains("matrix 元素 grid 缺少 rows")
        assertThat(invalidReason(matrixWithout("columns"))).contains("matrix 元素 grid 缺少 columns")
        assertThat(invalidReason(withMatrixProps("rows", readTree("[]"))))
                .contains("matrix 元素 grid rows 须为 1-20 项、每项 1-32 字")
        assertThat(invalidReason(withMatrixProps("rows", readTree(arrayJson(21, "\"r\"")))))
                .contains("matrix 元素 grid rows 须为 1-20 项、每项 1-32 字")
        assertThat(invalidReason(withMatrixProps("rows", readTree("[\"" + "字".repeat(33) + "\"]"))))
                .contains("matrix 元素 grid rows 须为 1-20 项、每项 1-32 字")
        assertThat(invalidReason(withMatrixProps("columns", readTree("[]"))))
                .contains("matrix 元素 grid columns 须为 1-10 项、每项 1-32 字")
        assertThat(invalidReason(withMatrixProps("columns", readTree(arrayJson(11, "\"c\"")))))
                .contains("matrix 元素 grid columns 须为 1-10 项、每项 1-32 字")
        assertThat(invalidReason(withMatrixProps("columns", readTree("[\"" + "字".repeat(33) + "\"]"))))
                .contains("matrix 元素 grid columns 须为 1-10 项、每项 1-32 字")
        // 边界值放行：rows 20 项、columns 10 项、32 字
        assertThat(invalidReason(withMatrixProps("rows", readTree(arrayJson(20, "\"r\""))))).isNull()
        assertThat(invalidReason(withMatrixProps("columns", readTree(arrayJson(10, "\"c\""))))).isNull()
    }

    private fun matrixWithout(field: String): String {
        val form = readTree(v2FormJson())
        (form.path("pages")[0].path("elements")[1] as ObjectNode).remove(field)
        return form.toString()
    }

    // ----- image-choice 与 option.imageUrl --------------------------------------

    @Test
    fun imageChoiceOptionsAndImageUrlBoundaries() {
        // 选项 1-20
        assertThat(invalidReason(withCoverOptions(readTree("[]")))).contains("image-choice 元素 cover 须有 1-20 个 options")
        assertThat(invalidReason(withCoverOptions(readTree(optionsJson(21))))).contains("image-choice 元素 cover 须有 1-20 个 options")
        assertThat(invalidReason(withCoverOptions(readTree(optionsJson(20))))).isNull()
        // imageUrl 可选，http/https ≤256
        assertThat(invalidReason(withCoverOptions(readTree(
                "[{\"value\":\"a\",\"label\":\"A\",\"imageUrl\":\"ftp://cdn.example.com/x.png\"}]"))))
                .contains("选择类元素 cover option imageUrl 须为 http/https 且不超过 256 字")
        assertThat(invalidReason(withCoverOptions(readTree(
                "[{\"value\":\"a\",\"label\":\"A\",\"imageUrl\":\"https://cdn.example.com/" + "a".repeat(300) + "\"}]"))))
                .contains("选择类元素 cover option imageUrl 须为 http/https 且不超过 256 字")
        // 既有 8 元素之一的 single-choice 选项带 imageUrl：合法且无害（渲染器对非 image-choice 忽略）
        assertThat(invalidReason(withCoverOptions(readTree(
                "[{\"value\":\"a\",\"label\":\"A\",\"imageUrl\":\"https://cdn.example.com/x.png\"}]")))).isNull()
    }

    // ----- setValue -------------------------------------------------------------

    @Test
    fun setValueTargetMustExistAndValueRequired() {
        assertThat(invalidReason(withLogicSetValue(readTree("{\"elementId\":\"ghost\",\"value\":\"x\"}"))))
                .contains("setValue 目标元素不存在: ghost")
        assertThat(invalidReason(withLogicSetValue(readTree("{\"elementId\":\"nickname\"}"))))
                .contains("logic promo setValue.value 缺失")
        assertThat(invalidReason(withLogicSetValue(readTree("\"nope\""))))
                .contains("logic promo setValue 须为对象")
        assertThat(invalidReason(withLogicSetValue(readTree("{\"elementId\":\"nickname\",\"value\":null}")))).isNull()
    }

    // ----- labelI18n --------------------------------------------------------------

    @Test
    fun labelI18nBoundaries() {
        val nickname = readTree(v2FormJson()).path("pages")[0].path("elements")[3]
        val withI18n = nickname as ObjectNode

        val nineEntries = withI18n.deepCopy() as ObjectNode
        nineEntries.set("labelI18n", i18n(9, "值"))
        assertThat(invalidReason(wrapElement(nineEntries.toString()))).contains("labelI18n 最多 8 条")

        val badKey = withI18n.deepCopy() as ObjectNode
        badKey.set("labelI18n", i18n(1, "值").put("EN-us", "Name"))
        assertThat(invalidReason(wrapElement(badKey.toString()))).contains("labelI18n locale 键非法: EN-us")

        val shortKey = withI18n.deepCopy() as ObjectNode
        shortKey.set("labelI18n", i18n(1, "值").put("e", "Name"))
        assertThat(invalidReason(wrapElement(shortKey.toString()))).contains("labelI18n locale 键非法: e")

        val emptyValue = withI18n.deepCopy() as ObjectNode
        emptyValue.set("labelI18n", i18n(1, "值").put("en", ""))
        assertThat(invalidReason(wrapElement(emptyValue.toString()))).contains("labelI18n 值须为 1-50 字的非空字符串: en")

        val longValue = withI18n.deepCopy() as ObjectNode
        longValue.set("labelI18n", i18n(1, "值").put("en", "字".repeat(51)))
        assertThat(invalidReason(wrapElement(longValue.toString()))).contains("labelI18n 值须为 1-50 字的非空字符串: en")
    }

    // ----- 提交值校验（FormSubmissionValidator 镜像） -----------------------------

    @Test
    fun submissionAcceptsValidV2Answers() {
        val form = DslFormJsonValidator.parseValid(v2FormJson())
        val answers = JSON.readTree("""
                {"receipt":[{"name":"a.png","url":"https://cdn.example.com/a.png"}],
                 "grid":{"价格":"满意","服务":"一般"},
                 "cover":"light","nickname":"小明","promo":"SPRING"}
                """)
        assertThat(FormSubmissionValidator.validate(form, answers)).isEmpty()

        // http（非 https）同为合法 scheme
        val httpAnswers = JSON.readTree("""
                {"receipt":[{"name":"a.png","url":"http://cdn.example.com/a.png"}],
                 "grid":{"价格":"满意","服务":"一般"},
                 "cover":"light","nickname":"小明"}
                """)
        assertThat(FormSubmissionValidator.validate(form, httpAnswers)).isEmpty()
    }

    @Test
    fun submissionRejectsInvalidFileUpload() {
        val form = DslFormJsonValidator.parseValid(v2FormJson())
        val base = JSON.readTree("""
                {"grid":{"价格":"满意","服务":"一般"},"cover":"light","nickname":"小明"}
                """)
        val answers = base.deepCopy() as ObjectNode

        // 空数组 + required → 必填
        answers.set("receipt", JSON.readTree("[]"))
        assertThat(FormSubmissionValidator.validate(form, answers)).singleElement()
                .isEqualTo("「回执」必填")

        // 超过 maxCount
        answers.set("receipt", JSON.readTree("""
                [{"name":"a.png","url":"https://cdn.example.com/a.png"},
                 {"name":"b.png","url":"https://cdn.example.com/b.png"},
                 {"name":"c.png","url":"https://cdn.example.com/c.png"},
                 {"name":"d.png","url":"https://cdn.example.com/d.png"}]
                """))
        assertThat(FormSubmissionValidator.validate(form, answers))
                .singleElement().isEqualTo("「回执」最多 3 个文件")

        // url scheme / 长度
        answers.set("receipt", JSON.readTree("[{\"name\":\"a.png\",\"url\":\"ftp://cdn.example.com/a.png\"}]"))
        assertThat(FormSubmissionValidator.validate(form, answers))
                .singleElement().isEqualTo("「回执」文件项 url 须为 http/https 且不超过 256 字")
        answers.set("receipt", JSON.readTree("[{\"name\":\"a.png\",\"url\":\"https://cdn.example.com/" + "a".repeat(300) + "\"}]"))
        assertThat(FormSubmissionValidator.validate(form, answers))
                .singleElement().isEqualTo("「回执」文件项 url 须为 http/https 且不超过 256 字")

        // name 超长 / 非字符串
        answers.set("receipt", JSON.readTree("[{\"name\":\"" + "名".repeat(129) + "\",\"url\":\"https://cdn.example.com/a.png\"}]"))
        assertThat(FormSubmissionValidator.validate(form, answers))
                .singleElement().isEqualTo("「回执」文件项 name 须为不超过 128 字的字符串")
        answers.set("receipt", JSON.readTree("[{\"name\":1,\"url\":\"https://cdn.example.com/a.png\"}]"))
        assertThat(FormSubmissionValidator.validate(form, answers))
                .singleElement().isEqualTo("「回执」文件项 name 须为不超过 128 字的字符串")

        // 未知键
        answers.set("receipt", JSON.readTree("[{\"name\":\"a.png\",\"url\":\"https://cdn.example.com/a.png\",\"evil\":1}]"))
        assertThat(FormSubmissionValidator.validate(form, answers))
                .singleElement().isEqualTo("「回执」文件项字段不可识别: evil")

        // 非数组
        answers.set("receipt", JSON.readTree("\"nope\""))
        assertThat(FormSubmissionValidator.validate(form, answers))
                .singleElement().isEqualTo("「回执」须为文件列表")
    }

    @Test
    fun submissionRejectsInvalidMatrix() {
        val form = DslFormJsonValidator.parseValid(v2FormJson())
        val base = JSON.readTree("""
                {"receipt":[{"name":"a.png","url":"https://cdn.example.com/a.png"}],"cover":"light","nickname":"小明"}
                """)
        val answers = base.deepCopy() as ObjectNode

        // 缺行（required）
        answers.set("grid", JSON.readTree("{\"价格\":\"满意\"}"))
        assertThat(FormSubmissionValidator.validate(form, answers))
                .singleElement().isEqualTo("「满意度矩阵」行「服务」必答")

        // 未知行 + 列值越界
        answers.set("grid", JSON.readTree("{\"价格\":\"满意\",\"服务\":\"一般\",\"超纲\":\"满意\"}"))
        assertThat(FormSubmissionValidator.validate(form, answers))
                .contains("「满意度矩阵」行不可识别: 超纲")
        answers.set("grid", JSON.readTree("{\"价格\":\"超棒\",\"服务\":\"一般\"}"))
        assertThat(FormSubmissionValidator.validate(form, answers))
                .singleElement().isEqualTo("「满意度矩阵」行「价格」不在可选项内")

        // 非对象
        answers.set("grid", JSON.readTree("\"nope\""))
        assertThat(FormSubmissionValidator.validate(form, answers))
                .singleElement().isEqualTo("「满意度矩阵」须为对象")

        // 整体缺失 + required → 契约必填
        val missing = base.deepCopy() as ObjectNode
        assertThat(FormSubmissionValidator.validate(form, missing))
                .singleElement().isEqualTo("「满意度矩阵」必填")
    }

    @Test
    fun submissionRejectsInvalidImageChoiceLikeSingleChoice() {
        val form = DslFormJsonValidator.parseValid(v2FormJson())
        val answers = JSON.readTree("""
                {"receipt":[{"name":"a.png","url":"https://cdn.example.com/a.png"}],
                 "grid":{"价格":"满意","服务":"一般"},"cover":"nope","nickname":"小明"}
                """)
        assertThat(FormSubmissionValidator.validate(form, answers))
                .singleElement().isEqualTo("「封面」不在可选项内")
    }

    @Test
    fun parseValidNeverThrowsForValidV2Form() {
        assertThatCode { v2FormJson() }.doesNotThrowAnyException()
    }

    companion object {
        private val JSON = JsonMapper.builder().findAndAddModules().build()

        /**
         * V2 全要素表单（与 TS 测试 v2Form 同形）
         */
        private fun v2FormJson(): String {
            return """
                {"schemaVersion":"1.0","form":{"id":"v2-form","formKey":"v2-form","name":"V2 表单"},
                 "pages":[{"id":"p1","elements":[
                   {"id":"receipt","type":"file-upload","label":"回执","required":true,"maxCount":3,"maxSizeMb":20,"accept":["image/*","application/pdf"]},
                   {"id":"grid","type":"matrix","label":"满意度矩阵","required":true,"rows":["价格","服务"],"columns":["满意","一般"]},
                   {"id":"cover","type":"image-choice","label":"封面","required":true,"options":[
                     {"value":"light","label":"明亮"},
                     {"value":"dark","label":"暗色","imageUrl":"https://cdn.example.com/dark.png"}]},
                   {"id":"nickname","type":"input","label":"称呼","required":true,"labelI18n":{"en":"Nickname","zh":"称呼","zh-Hans":"称呼"}},
                   {"id":"promo","type":"input","label":"优惠码","required":true}
                 ]}],
                 "logic":[{"target":"promo","visibleWhen":{"elementId":"cover","op":"eq","value":"dark"},
                           "setValue":{"elementId":"nickname","value":"神秘访客"}}]}
                """
        }

        private fun readTree(json: String): JsonNode {
            return try {
                JSON.readTree(json)
            } catch (exception: Exception) {
                throw IllegalStateException(exception)
            }
        }

        /**
         * 生成 count 个合法 locale 键（aa/bb/…）+ 指定值
         */
        private fun i18n(count: Int, value: String): ObjectNode {
            val node = JSON.createObjectNode()
            for (index in 0 until count) {
                val letter = ('a' + index).toChar()
                node.put("$letter$letter", value)
            }
            return node
        }

        /**
         * 单元素包装成最小合法表单（id 用元素自带 id）
         */
        private fun wrapElement(elementJson: String): String {
            val element = readTree(elementJson)
            val root = JSON.createObjectNode()
            root.put("schemaVersion", "1.0")
            val form = root.putObject("form")
            form.put("id", "f")
            form.put("formKey", "f")
            form.put("name", "n")
            val page = root.putArray("pages").addObject()
            page.put("id", "p1")
            page.putArray("elements").add(element)
            return root.toString()
        }

        private fun arrayJson(count: Int, itemJson: String): String {
            val sb = StringBuilder("[")
            for (index in 0 until count) {
                if (index > 0) {
                    sb.append(',')
                }
                sb.append(itemJson)
            }
            return sb.append(']').toString()
        }

        private fun optionsJson(count: Int): String {
            val sb = StringBuilder("[")
            for (index in 0 until count) {
                if (index > 0) {
                    sb.append(',')
                }
                sb.append("{\"value\":\"v").append(index).append("\",\"label\":\"选项").append(index).append("\"}")
            }
            return sb.append(']').toString()
        }
    }
}
