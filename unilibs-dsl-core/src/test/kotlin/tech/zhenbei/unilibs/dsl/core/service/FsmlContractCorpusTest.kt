package tech.zhenbei.unilibs.dsl.core.service

import tech.zhenbei.unilibs.dsl.core.service.validate.DslFormJsonValidator
import tech.zhenbei.unilibs.dsl.core.service.validate.FormSubmissionValidator

import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.TestFactory
import tools.jackson.databind.json.JsonMapper

import org.assertj.core.api.Assertions.assertThat

class FsmlContractCorpusTest {
    @TestFactory
    fun sharedAnswerContract(): List<DynamicTest> {
        val json = JsonMapper.builder().build()
        javaClass.getResourceAsStream("/fsml/contract-corpus.json").use { stream ->
            val tests = ArrayList<DynamicTest>()
            for (sample in json.readTree(stream!!)) {
                tests.add(DynamicTest.dynamicTest(sample.path("name").asText()) {
                    val form = json.createObjectNode()
                    form.put("schemaVersion", "1.0")
                    form.putObject("form").put("id", "f").put("formKey", "form").put("name", "Form")
                    form.putArray("pages").addObject().put("id", "p").putArray("elements").add(sample.path("element"))
                    val validated = DslFormJsonValidator.parseValid(form.toString())
                    val answers = json.createObjectNode().set("answer", sample.path("answer"))
                    assertThat(FormSubmissionValidator.validate(validated, answers).isEmpty()).isEqualTo(sample.path("valid").asBoolean())
                })
            }
            return tests
        }
    }
}
