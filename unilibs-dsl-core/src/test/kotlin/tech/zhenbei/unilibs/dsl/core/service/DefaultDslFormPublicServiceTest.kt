package tech.zhenbei.unilibs.dsl.core.service

import tech.zhenbei.unilibs.dsl.api.domain.req.DslFormCreateReq
import tech.zhenbei.unilibs.dsl.api.domain.req.DslFormDraftSaveReq
import tech.zhenbei.unilibs.dsl.api.domain.req.DslFormSubmitReq
import tech.zhenbei.unilibs.dsl.api.port.DslContextPort
import tech.zhenbei.unilibs.dsl.api.port.DslTenantPort
import tech.zhenbei.unilibs.dsl.core.repository.InMemoryDslFormRepository
import tech.zhenbei.unilibs.dsl.core.repository.InMemoryDslFormSubmissionRepository
import tech.zhenbei.unilibs.dsl.core.repository.InMemoryDslFormVersionRepository
import tech.zhenbei.unilibs.dsl.port.DslEventPort

import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import tools.jackson.databind.json.JsonMapper

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.mockito.ArgumentCaptor
import org.mockito.Mockito.`when`
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify

class DefaultDslFormPublicServiceTest {
    private val json = JsonMapper.builder().build()
    private val forms = InMemoryDslFormRepository()
    private val versions = InMemoryDslFormVersionRepository()
    private val rows = InMemoryDslFormSubmissionRepository()
    private val events = mock(DslEventPort::class.java)
    private val context = mock(DslContextPort::class.java)
    private val tenants = mock(DslTenantPort::class.java)
    private lateinit var admin: DefaultDslFormService
    private lateinit var runtime: DefaultDslFormPublicService
    private lateinit var uuid: String

    @BeforeEach
    fun setup() {
        `when`(tenants.resolveEnterpriseId("tenant")).thenReturn(1L)
        admin = DefaultDslFormService(forms, versions, rows)
        runtime = DefaultDslFormPublicService(forms, versions, rows, tenants, context, events)
        uuid = admin.createForm(1L, DslFormCreateReq("survey", "Survey", null))
        admin.saveDraft(1L, uuid, DslFormDraftSaveReq(DOCUMENT, null))
        admin.publishForm(1L, uuid)
    }

    @Test
    fun submissionStoresVersionActorAndOpaqueContextAndEmitsExactSnapshot() {
        `when`(context.currentUserUuidOrNull()).thenReturn("actor")
        val id = runtime.submit("tenant", "survey", DslFormSubmitReq(json.readTree("{\"answer\":\"a\"}"), 1, mapOf("source" to "host")))
        val row = rows.listByForm(1L, forms.findByUuid(uuid).orElseThrow().id, 10).first()
        assertThat(row.version).isEqualTo(1)
        assertThat(row.submitterRef).isEqualTo("actor")
        assertThat(row.context).containsEntry("source", "host")
        val capture = ArgumentCaptor.forClass(tech.zhenbei.unilibs.dsl.api.domain.event.DslFormSubmittedEvent::class.java)
        val dummy = object : tech.zhenbei.unilibs.dsl.port.DslEngineEvent {}
        verify(events).publish(capture.capture() ?: dummy)
        assertThat(capture.value.submissionUuid).isEqualTo(id)
        assertThat(json.readTree(capture.value.formJson)).isEqualTo(json.readTree(versions.find(row.formId, 1).orElseThrow().formJson))
        assertThat(capture.value.context).containsEntry("source", "host")
    }

    @Test
    fun businessRepeatPolicyIsNotImposedByLibrary() {
        `when`(context.currentUserUuidOrNull()).thenReturn("actor")
        for (i in 0 until 2) runtime.submit(1L, "survey", DslFormSubmitReq(json.readTree("{}"), 1))
        assertThat(admin.listSubmissions(1L, uuid, 100)).hasSize(2)
    }

    @Test
    fun staleVersionCannotSilentlySubmitAgainstNewRules() {
        admin.saveDraft(1L, uuid, DslFormDraftSaveReq(DOCUMENT.replace("Answer", "Changed"), null))
        admin.publishForm(1L, uuid)
        assertThatThrownBy { runtime.submit(1L, "survey", DslFormSubmitReq(json.readTree("{}"), 1)) }
                .hasMessageContaining("版本已更新")
        assertThat(admin.listSubmissions(1L, uuid, 100)).isEmpty()
    }

    @Test
    fun publicReadUsesFrozenVersionWhileDraftChanges() {
        admin.saveDraft(1L, uuid, DslFormDraftSaveReq(DOCUMENT.replace("Answer", "Draft"), null))
        assertThat(runtime.publishedForm("tenant", "survey").formJson).doesNotContain("Draft")
        assertThat(runtime.publishedFormEnterpriseId("tenant", "survey")).isEqualTo(1L)
    }

    @Test
    fun unpublishedAndUnknownFormsAreNotPublic() {
        admin.unpublishForm(1L, uuid)
        assertThatThrownBy { runtime.publishedForm("tenant", "survey") }.isInstanceOf(java.util.NoSuchElementException::class.java)
        assertThatThrownBy { runtime.publishedFormEnterpriseId("tenant", "missing") }.isInstanceOf(java.util.NoSuchElementException::class.java)
    }

    @Test
    fun tenantIsMandatory() {
        assertThatThrownBy { runtime.publishedForm("unknown", "survey") }.isInstanceOf(java.util.NoSuchElementException::class.java)
    }

    @Test
    fun publicStatsHaveExplicitVersion() {
        runtime.submit(1L, "survey", DslFormSubmitReq(json.readTree("{\"answer\":\"a\"}"), 1))
        val stats = runtime.stats("tenant", "survey")
        assertThat(stats.version).isEqualTo(1)
        assertThat(stats.total).isEqualTo(1)
    }

    companion object {
        private val DOCUMENT = """
            {"schemaVersion":"1.0","form":{"id":"f","formKey":"survey","name":"Survey"},
            "pages":[{"id":"p","elements":[{"id":"answer","type":"input","label":"Answer"}]}]}
            """
    }
}
