package tech.zhenbei.unilibs.dsl.core.service.validate

import tech.zhenbei.unilibs.dsl.api.domain.req.DslPagePatchReq

import org.junit.jupiter.api.Test
import tools.jackson.databind.json.JsonMapper
import tools.jackson.databind.node.ObjectNode

import org.assertj.core.api.Assertions.assertThat

/**
 * Patch applier 拒绝矩阵与应用语义（原方案 §43/§44）。
 */
class DslPagePatchApplierTest {

    private fun doc(): ObjectNode {
        return JSON.readTree(BASE) as ObjectNode
    }

    @Test
    fun add到数组末尾并replace文案() {
        val document = doc()
        val errors = DslPagePatchApplier.apply(document, listOf(
                DslPagePatchReq.PatchOpReq("add", "/page/root/children/-",
                        JSON.readTree("{\"id\":\"sp-2\",\"type\":\"spacer\",\"props\":{\"height\":12}}"), null),
                DslPagePatchReq.PatchOpReq("replace", "/page/root/children/0/props/text",
                        JSON.readTree("\"新标题\""), null)))
        assertThat(errors).isEmpty()
        assertThat(document.at("/page/root/children").size()).isEqualTo(3)
        assertThat(document.at("/page/root/children/0/props/text").asText()).isEqualTo("新标题")
    }

    @Test
    fun remove与move生效() {
        val document = doc()
        val errors = DslPagePatchApplier.apply(document, listOf(
                DslPagePatchReq.PatchOpReq("remove", "/page/root/children/1", null, null),
                DslPagePatchReq.PatchOpReq("move", "/theme/colors/primary", null, "/theme/colors/brand")))
        assertThat(errors).isEmpty()
        assertThat(document.at("/page/root/children").size()).isEqualTo(1)
        assertThat(document.at("/theme/colors/brand").asText()).isEqualTo("#1677ff")
        assertThat(document.at("/theme/colors/primary").isMissingNode).isTrue()
    }

    @Test
    fun 指针越权拒绝身份字段() {
        val document = doc()
        val errors = DslPagePatchApplier.apply(document, listOf(
                DslPagePatchReq.PatchOpReq("replace", "/schemaVersion", JSON.readTree("\"9.9\""), null)))
        assertThat(errors).anyMatch { message -> message.contains("越权") }

        val pageNameErrors = DslPagePatchApplier.apply(document, listOf(
                DslPagePatchReq.PatchOpReq("replace", "/page/name", JSON.readTree("\"改名\""), null)))
        assertThat(pageNameErrors).anyMatch { message -> message.contains("越权") }
    }

    @Test
    fun 白名单外op与空ops拒绝() {
        assertThat(DslPagePatchApplier.apply(doc(), listOf(
                DslPagePatchReq.PatchOpReq("call", "/page/root", null, null))))
                .anyMatch { message -> message.contains("白名单") }
        assertThat(DslPagePatchApplier.apply(doc(), listOf())).isNotEmpty()
        assertThat(DslPagePatchApplier.apply(doc(), null)).isNotEmpty()
    }

    @Test
    fun 应用产物仍过页面权威校验() {
        val document = doc()
        val errors = DslPagePatchApplier.apply(document, listOf(
                DslPagePatchReq.PatchOpReq("add", "/page/root/children/-",
                        JSON.readTree("{\"id\":\"bad\",\"type\":\"Banner\"}"), null)))
        assertThat(errors).isEmpty()
        val patched = document.toString()
        org.assertj.core.api.Assertions.assertThatThrownBy { DslPageJsonValidator.parseValid(patched) }
                .isInstanceOf(tech.zhenbei.unilibs.rest.problem.ProblemException::class.java)
    }

    @Test
    fun 白名单参数化供其他DSL复用() {
        val document = doc()
        // 其他 DSL 场景（假设）：白名单收窄为 /page 顶层（不含 /page/root），传自己的文案
        val errors = DslPagePatchApplier.apply(document, listOf(
                        DslPagePatchReq.PatchOpReq("replace", "/page/name",
                                JSON.readTree("\"新名\""), null)),
                listOf("/page/name"), "仅允许 /page/name")
        assertThat(errors).isEmpty()
        assertThat(document.at("/page/name").asText()).isEqualTo("新名")

        // 策略语义归调用方：/theme 在该白名单下即越权，文案随调用方
        val rejected = DslPagePatchApplier.apply(doc(), listOf(
                        DslPagePatchReq.PatchOpReq("replace", "/theme/colors/primary",
                                JSON.readTree("\"#000\""), null)),
                listOf("/page/name"), "仅允许 /page/name")
        assertThat(rejected).singleElement()
                .asString().contains("指针越权（仅允许 /page/name）")
    }

    companion object {
        private val JSON = JsonMapper.builder().build()

        private val BASE = """
            {"schemaVersion":"1.0","page":{"id":"p","name":"页","root":{
              "id":"root","type":"page","props":{},"children":[
                {"id":"title-1","type":"text","props":{"text":"旧标题"}},
                {"id":"sp-1","type":"spacer","props":{"height":8}}
              ]}},"theme":{"colors":{"primary":"#1677ff"}}}
            """
    }
}
