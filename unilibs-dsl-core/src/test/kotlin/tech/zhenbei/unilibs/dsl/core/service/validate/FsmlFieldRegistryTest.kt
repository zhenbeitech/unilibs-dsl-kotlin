package tech.zhenbei.unilibs.dsl.core.service.validate

import tech.zhenbei.unilibs.dsl.api.form.FsmlFieldType

import org.junit.jupiter.api.Test
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy

class FsmlFieldRegistryTest {
    private val code: FsmlFieldType = object : FsmlFieldType {
        override fun type(): String {
            return "test-code"
        }

        override fun version(): Int {
            return 1
        }

        override fun descriptor(): JsonNode {
            val descriptor = JSON.createObjectNode().put("label", "代码").put("answerType", "string")
            descriptor.putObject("configSchema").put("type", "object")
            descriptor.putObject("scaffold").putObject("config").put("prefix", "X")
            descriptor.putArray("designerProperties").addObject().put("name", "prefix").put("label", "前缀").put("type", "string")
            descriptor.putArray("targets").add("dom")
            return descriptor
        }

        override fun validateElement(element: JsonNode) {
            if (!element.path("config").path("prefix").isTextual)
                throw IllegalArgumentException("prefix required")
        }

        override fun compileAnswerSchema(element: JsonNode): JsonNode {
            return JSON.createObjectNode().put("type", "string").put("pattern", "^" + element.path("config").path("prefix").asText())
        }

        override fun validateAnswer(element: JsonNode, answer: JsonNode): List<String> {
            return if (answer.isTextual && answer.asText().startsWith(element.path("config").path("prefix").asText()))
                listOf() else listOf("invalid code")
        }
    }

    private fun form(version: Int, config: String): String {
        return """
                {"schemaVersion":"1.0","form":{"id":"f","formKey":"form","name":"表单"},
                 "pages":[{"id":"p","elements":[{"id":"code","type":"test-code","fieldVersion":%d,
                 "label":"代码","required":true,"config":%s}]}]}
                """.format(version, config)
    }

    @Test
    fun extensionParticipatesInDocumentCompilationAndAnswerValidation() {
        val registry = FsmlFieldRegistry(listOf(code))
        val root = DslFormJsonValidator.parseValid(form(1, "{\"prefix\":\"X\"}"), registry)
        assertThat(FormAnswerSchemaCompiler.compileNode(root, registry).path("properties").path("code").path("pattern").asText()).isEqualTo("^X")
        assertThat(FormSubmissionValidator.validate(root, JSON.readTree("{\"code\":\"X12\"}"), registry)).isEmpty()
        assertThat(FormSubmissionValidator.validate(root, JSON.readTree("{\"code\":12}"), registry)).isNotEmpty()
        assertThat(FormSubmissionValidator.validate(root, JSON.readTree("{}"), registry)).isNotEmpty()
    }

    @Test
    fun unknownVersionInvalidConfigAndDuplicateRegistrationFailClosed() {
        val registry = FsmlFieldRegistry(listOf(code))
        assertThatThrownBy { DslFormJsonValidator.parseValid(form(2, "{}"), registry) }.hasMessageContaining("test-code")
        assertThatThrownBy { DslFormJsonValidator.parseValid(form(1, "{}"), registry) }.hasMessageContaining("prefix")
        assertThatThrownBy { DslFormJsonValidator.parseValid(form(1, "{}")) }.hasMessageContaining("test-code")
        assertThatThrownBy { FsmlFieldRegistry(listOf(code, code)) }.isInstanceOf(IllegalArgumentException::class.java)
    }

    @Test
    fun injectedRegistryIsUsedAcrossSavePublishAndSubmit() {
        val forms = tech.zhenbei.unilibs.dsl.core.repository.InMemoryDslFormRepository()
        val versions = tech.zhenbei.unilibs.dsl.core.repository.InMemoryDslFormVersionRepository()
        val submissions = tech.zhenbei.unilibs.dsl.core.repository.InMemoryDslFormSubmissionRepository()
        val fields = FsmlFieldRegistry(listOf(code))
        val work = tech.zhenbei.unilibs.dsl.core.service.DirectDslFormUnitOfWork()
        val service = tech.zhenbei.unilibs.dsl.core.service.DefaultDslFormService(forms, versions, submissions, fields, work)
        val uuid = service.createForm(1L, tech.zhenbei.unilibs.dsl.api.domain.req.DslFormCreateReq("form", "表单", null))
        service.saveDraft(1L, uuid, tech.zhenbei.unilibs.dsl.api.domain.req.DslFormDraftSaveReq(form(1, "{\"prefix\":\"X\"}"), null))
        service.publishForm(1L, uuid)
        val publicService = tech.zhenbei.unilibs.dsl.core.service.DefaultDslFormPublicService(forms, versions, submissions, null, null, null, fields, work)
        assertThatThrownBy {
            publicService.submit(1L, "form", tech.zhenbei.unilibs.dsl.api.domain.req.DslFormSubmitReq(JSON.readTree("{\"code\":12}"), null))
        }
                .hasMessageContaining("invalid code")
        assertThat(submissions.countByForm(1L, forms.findByUuid(uuid).orElseThrow().id)).isZero()
        val submission = publicService.submit(1L, "form", tech.zhenbei.unilibs.dsl.api.domain.req.DslFormSubmitReq(JSON.readTree("{\"code\":\"X12\"}"), null))
        assertThat(service.findSubmissions(1L, uuid, listOf(submission))).hasSize(1)
        assertThatThrownBy { service.findSubmissions(2L, uuid, listOf(submission)) }.isInstanceOf(java.util.NoSuchElementException::class.java)
    }

    @Test
    fun sharedLanguageConformanceCorpus() {
        javaClass.getResourceAsStream("/fsml/field-conformance.json").use { stream ->
            val fixture = JSON.readTree(stream)
            val fields = FsmlFieldRegistry(listOf(code))
            val form = DslFormJsonValidator.parseValid(fixture.path("form").toString(), fields)
            assertThat(FormAnswerSchemaCompiler.compileNode(form, fields)).isEqualTo(fixture.path("answerSchema"))
            for (sample in fixture.path("cases")) {
                assertThat(FormSubmissionValidator.validate(form, sample.path("answers"), fields).isEmpty()).isEqualTo(sample.path("valid").asBoolean())
            }
        }
    }

    companion object {
        private val JSON = JsonMapper.builder().build()
    }
}
