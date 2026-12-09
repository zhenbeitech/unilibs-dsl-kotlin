package tech.zhenbei.unilibs.dsl.core.service

import tech.zhenbei.unilibs.dsl.api.domain.req.DslFormCreateReq
import tech.zhenbei.unilibs.dsl.api.domain.req.DslFormDraftSaveReq
import tech.zhenbei.unilibs.dsl.api.domain.req.DslFormSubmitReq
import tech.zhenbei.unilibs.dsl.core.entity.DslFormSubmissionEntity
import tech.zhenbei.unilibs.dsl.core.repository.InMemoryDslFormRepository
import tech.zhenbei.unilibs.dsl.core.repository.InMemoryDslFormSubmissionRepository
import tech.zhenbei.unilibs.dsl.core.repository.InMemoryDslFormVersionRepository

import org.junit.jupiter.api.Test

import java.time.LocalDateTime

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy

class FsmlHistoryTest {
    private val forms = InMemoryDslFormRepository()
    private val versions = InMemoryDslFormVersionRepository()
    private val rows = InMemoryDslFormSubmissionRepository()
    private val service = DefaultDslFormService(forms, versions, rows)

    private fun document(label: String, optionLabel: String): String {
        return """
                {"schemaVersion":"1.0","form":{"id":"f","formKey":"history","name":"History"},
                "pages":[{"id":"p","elements":[{"id":"answer","type":"single-choice","label":"%s",
                "options":[{"value":"a","label":"%s"}]}]}]}
                """.format(label, optionLabel)
    }

    private fun create(): String {
        val id = service.createForm(1L, DslFormCreateReq("history", "History", null))
        service.saveDraft(1L, id, DslFormDraftSaveReq(document("Old question", "Old option"), null))
        service.publishForm(1L, id)
        return id
    }

    private fun insert(uuid: String, version: Int) {
        val row = DslFormSubmissionEntity()
        row.enterpriseId = 1L
        row.formId = forms.findByUuid(uuid).orElseThrow().id
        row.formKey = "history"
        row.version = version
        row.answersJson = "{\"answer\":\"a\"}"
        row.submittedAt = LocalDateTime.now()
        rows.save(row)
    }

    @Test
    fun statisticsAndExportIncludeRowsBeyondPreviousCeilings() {
        val uuid = create()
        for (i in 0 until 5101) insert(uuid, 1)
        assertThat(service.submissionStats(1L, uuid).total).isEqualTo(5101)
        // Java String.lines() 语义（行终止符不计入尾行）：用 BufferedReader.lines 保持原断言口径
        assertThat(
            java.io.BufferedReader(
                java.io.StringReader(service.exportSubmissionsCsv(1L, uuid))
            ).lines().count()
        ).isEqualTo(5102)
    }

    @Test
    fun immutableVersionsDefineHistoricalStatisticsAndExport() {
        val uuid = create()
        insert(uuid, 1)
        service.saveDraft(1L, uuid, DslFormDraftSaveReq(document("New question", "New option"), null))
        service.publishForm(1L, uuid)
        insert(uuid, 2)
        insert(uuid, 2)
        assertThat(service.submissionStats(1L, uuid).total).isEqualTo(2)
        val old = service.submissionStats(1L, uuid, 1)
        assertThat(old.total).isEqualTo(1)
        assertThat(old.elements.first().label).isEqualTo("Old question")
        assertThat(old.elements.first().distribution!!.first().label).isEqualTo("Old option")
        assertThat(service.formVersion(1L, uuid, 1).formJson).contains("Old question")
        val csv = service.exportSubmissionsCsv(1L, uuid)
        assertThat(csv).contains("v1:Old question", "v2:New question", "Old option", "New option")
    }

    @Test
    fun deleteCannotOrphanFactsAndVersionDefinitions() {
        val uuid = create()
        insert(uuid, 1)
        assertThatThrownBy { service.deleteForm(1L, uuid) }.hasMessageContaining("已有提交")
        service.unpublishForm(1L, uuid)
        assertThat(service.formVersion(1L, uuid, 1).version).isEqualTo(1)
        assertThat(service.findSubmissions(1L, uuid, service.listSubmissions(1L, uuid, 10).stream().map { r -> r.uuid }.toList())).hasSize(1)
    }

    @Test
    fun genuinelyEmptyFormsCanBeDeleted() {
        val uuid = create()
        service.deleteForm(1L, uuid)
        assertThat(forms.findByUuid(uuid)).isEmpty
    }

    @Test
    fun numberStatisticsPreserveFractionalAnswers() {
        val uuid = service.createForm(1L, DslFormCreateReq("numbers", "Numbers", null))
        service.saveDraft(1L, uuid, DslFormDraftSaveReq("""
                {"schemaVersion":"1.0","form":{"id":"f","formKey":"numbers","name":"Numbers"},
                "pages":[{"id":"p","elements":[{"id":"n","type":"number","label":"Number"}]}]}
                """, null))
        service.publishForm(1L, uuid)
        val runtime = DefaultDslFormPublicService(forms, versions, rows, null, null, null)
        val json = tools.jackson.databind.json.JsonMapper()
        runtime.submit(1L, "numbers", DslFormSubmitReq(json.createObjectNode().put("n", 1.5), 1))
        runtime.submit(1L, "numbers", DslFormSubmitReq(json.createObjectNode().put("n", 2.5), 1))
        val stat = service.submissionStats(1L, uuid).elements.first()
        assertThat(stat.minimum).isEqualTo(1.5)
        assertThat(stat.maximum).isEqualTo(2.5)
        assertThat(stat.average).isEqualTo(2.0)
    }
}
