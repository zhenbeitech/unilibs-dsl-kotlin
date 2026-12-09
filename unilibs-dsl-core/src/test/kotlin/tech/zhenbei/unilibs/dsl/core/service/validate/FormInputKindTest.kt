package tech.zhenbei.unilibs.dsl.core.service.validate

import org.junit.jupiter.api.Test
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy

/**
 * FSML input 元素 inputKind 是宿主定义的语义标记；通用引擎只校验形状和位置。
 */
class FormInputKindTest {

    private fun formWithInputKind(inputKind: String?): String {
        val kindProp = if (inputKind == null) "" else ", \"inputKind\": \"$inputKind\""
        return """
                {"schemaVersion":"1.0","form":{"id":"m","formKey":"signup","name":"报名"},
                 "pages":[{"id":"p1","elements":[
                   {"id":"phone-field","type":"input","label":"手机号","required":true%s},
                   {"id":"name-field","type":"input","label":"姓名"}
                 ]}]}
                """.format(kindProp)
    }

    private fun answers(phone: String?, name: String?): JsonNode {
        val sb = StringBuilder("{")
        if (phone != null) {
            sb.append("\"phone-field\":\"").append(phone).append("\"")
        }
        if (name != null) {
            if (sb.length > 1) {
                sb.append(',')
            }
            sb.append("\"name-field\":\"").append(name).append("\"")
        }
        sb.append('}')
        return JSON.readTree(sb.toString())
    }

    // ----- DSL 结构校验 ------------------------------------------------------

    @Test
    fun dslAcceptsHostDefinedKinds() {
        DslFormJsonValidator.parseValid(formWithInputKind("phone"))
        DslFormJsonValidator.parseValid(formWithInputKind("crm.contact.phone"))
        DslFormJsonValidator.parseValid(formWithInputKind(null))
    }

    @Test
    fun dslRejectsMalformedKindAndNonInputKind() {
        assertThatThrownBy { DslFormJsonValidator.parseValid(formWithInputKind("CRM Contact")) }
                .isInstanceOf(tech.zhenbei.unilibs.rest.problem.ProblemException::class.java)
        val textareaKind = """
                {"schemaVersion":"1.0","form":{"id":"m","formKey":"signup","name":"报名"},
                 "pages":[{"id":"p1","elements":[
                   {"id":"t","type":"textarea","label":"留言","inputKind":"phone"}
                 ]}]}
                """
        assertThatThrownBy { DslFormJsonValidator.parseValid(textareaKind) }
                .isInstanceOf(tech.zhenbei.unilibs.rest.problem.ProblemException::class.java)
    }

    // ----- 提交值校验 --------------------------------------------------------

    @Test
    fun submissionDoesNotInterpretHostDefinedKinds() {
        val form = DslFormJsonValidator.parseValid(formWithInputKind("phone"))

        assertThat(FormSubmissionValidator.validate(form, answers("138-0000-0001", null))).isEmpty()
        assertThat(FormSubmissionValidator.validate(form, answers("13800000001", null))).isEmpty()
        assertThat(FormSubmissionValidator.validate(form, answers("not-a-phone", null))).isEmpty()

        // 无 inputKind 的 input 不做手机号校验
        val plainForm = DslFormJsonValidator.parseValid(formWithInputKind(null))
        assertThat(FormSubmissionValidator.validate(plainForm, answers("not-a-phone", null))).isEmpty()
    }

    companion object {
        private val JSON = JsonMapper.builder().findAndAddModules().build()
    }
}
