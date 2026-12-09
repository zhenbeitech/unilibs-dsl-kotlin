package tech.zhenbei.unilibs.dsl.core.service

import tech.zhenbei.unilibs.rest.problem.ProblemException
import tech.zhenbei.unilibs.dsl.api.domain.req.DslFormCreateReq
import tech.zhenbei.unilibs.dsl.api.domain.req.DslFormDraftSaveReq
import tech.zhenbei.unilibs.dsl.api.domain.req.DslFormSubmitReq
import tech.zhenbei.unilibs.dsl.api.domain.resp.DslFormResp
import tech.zhenbei.unilibs.dsl.api.domain.resp.DslFormSummaryResp
import tech.zhenbei.unilibs.dsl.api.port.DslTenantPort
import tech.zhenbei.unilibs.dsl.core.entity.DslFormSubmissionEntity
import tech.zhenbei.unilibs.dsl.core.repository.InMemoryDslFormRepository
import tech.zhenbei.unilibs.dsl.core.repository.InMemoryDslFormSubmissionRepository
import tech.zhenbei.unilibs.dsl.core.repository.InMemoryDslFormVersionRepository
import tech.zhenbei.unilibs.dsl.core.service.validate.FormSubmissionValidator

import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.http.HttpStatus
import tools.jackson.databind.json.JsonMapper

import java.nio.charset.StandardCharsets

import java.util.NoSuchElementException

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.assertj.core.api.Assertions.tuple
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`

/**
 * FSML 表单服务冒烟：建/存/发（版本行）/公开语义/提交校验（条件必填边界）。
 */
class DefaultDslFormServiceTest {

    private lateinit var repository: InMemoryDslFormRepository
    private lateinit var versionRepository: InMemoryDslFormVersionRepository
    private lateinit var submissionRepository: InMemoryDslFormSubmissionRepository
    private lateinit var service: DefaultDslFormService

    @BeforeEach
    fun setUp() {
        repository = InMemoryDslFormRepository()
        versionRepository = InMemoryDslFormVersionRepository()
        submissionRepository = InMemoryDslFormSubmissionRepository()
        service = DefaultDslFormService(repository, versionRepository, submissionRepository)
    }

    private fun sampleFormJson(): String {
        javaClass.getResourceAsStream("/fsml/sample-form.json").use { input ->
            return String(input!!.readAllBytes(), StandardCharsets.UTF_8)
        }
    }

    private fun createForm(): String {
        return service.createForm(ENTERPRISE, DslFormCreateReq("csat-2026", "满意度问卷", null))
    }

    private fun findUuid(): String {
        return repository.findByKey(ENTERPRISE, "csat-2026").orElseThrow().uuid!!
    }

    private fun createSavePublish(): DslFormResp {
        val uuid = findUuid()
        service.saveDraft(ENTERPRISE, uuid, DslFormDraftSaveReq(sampleFormJson(), "客户满意度问卷"))
        return service.publishForm(ENTERPRISE, uuid)
    }

    @Test
    fun formKey判存null键视同未命中而非入口NPE() {
        createForm()
        assertThat(service.findFormByKey(ENTERPRISE, "csat-2026")).isNotNull
        assertThat(service.findFormByKey(ENTERPRISE, null)).isNull()
    }

    @Test
    fun createThenDraftThenPublishWritesImmutableVersionRow() {
        val uuid = createForm()
        val published = createSavePublish()
        assertThat(published.publishedVersion).isEqualTo(1)
        assertThat(published.status).isEqualTo("published")

        // 不可变版本行存在且内容冻结
        val form = repository.findByUuid(uuid).orElseThrow()
        val versionRow = versionRepository.find(form.id, 1).orElseThrow()
        assertThat(versionRow.formJson).contains("满意度")
        // 再发布 → 版本号前移
        service.publishForm(ENTERPRISE, uuid)
        assertThat(service.getForm(ENTERPRISE, uuid).publishedVersion).isEqualTo(2)
    }

    @Test
    fun draftDirtySemantics() {
        val uuid = createForm()
        service.saveDraft(ENTERPRISE, uuid, DslFormDraftSaveReq(sampleFormJson(), null))
        service.publishForm(ENTERPRISE, uuid)
        val summary = service.listForms(ENTERPRISE, null, 1, 10).data.first()
        assertThat(summary.draftDirty).isFalse()
        // 再改草稿（内容确实变化）→ dirty
        val edited = sampleFormJson().replace("满意度", "满意度V2")
        service.saveDraft(ENTERPRISE, uuid, DslFormDraftSaveReq(edited, null))
        assertThat(service.listForms(ENTERPRISE, null, 1, 10).data.first().draftDirty).isTrue()
    }

    @Test
    fun submissionPageDoesNotUseTheLegacyFiveHundredRowCap() {
        val uuid = createForm()
        val formId = repository.findByUuid(uuid).orElseThrow().id
        for (i in 0 until 525) {
            val row = DslFormSubmissionEntity()
            row.enterpriseId = ENTERPRISE
            row.formId = formId
            row.formKey = "csat-2026"
            row.answersJson = "{}"
            row.context = java.util.Map.of()
            submissionRepository.save(row)
        }

        val page = service.listSubmissions(ENTERPRISE, uuid, 27, 20)

        assertThat(page.data).hasSize(5)
        assertThat(page.pagination.total).isEqualTo(525L)
        assertThat(page.pagination.page).isEqualTo(27L)
    }

    @Test
    fun createWithCatalogPersistsClassificationAndTrims() {
        val uuid = service.createForm(ENTERPRISE, DslFormCreateReq("csat-2026", "满意度问卷", " cat-1 "))
        assertThat(service.getForm(ENTERPRISE, uuid).catalogUuid).isEqualTo("cat-1")
        assertThat(service.listForms(ENTERPRISE, null, 1, 10).data.first().catalogUuid).isEqualTo("cat-1")
        // 两参兼容构造 = 不分类
        val plain = service.createForm(ENTERPRISE, DslFormCreateReq("signup", "报名表", null))
        assertThat(service.getForm(ENTERPRISE, plain).catalogUuid).isNull()
        assertThatThrownBy { service.createForm(ENTERPRISE, DslFormCreateReq("big", "超长分类", "x".repeat(65))) }
                .isInstanceOfSatisfying(ProblemException::class.java) { exception ->
                    assertThat(exception.code).isEqualTo("bad_request")
                }
    }

    @Test
    fun submissionStatsAggregatesRatingChoiceAndFilled() {
        val tenantPort = mock(DslTenantPort::class.java)
        `when`(tenantPort.resolveEnterpriseId(ENTERPRISE_UUID)).thenReturn(ENTERPRISE)
        val publicService = DefaultDslFormPublicService(repository,
                versionRepository, submissionRepository, tenantPort, null, null)
        createForm()
        val survey = "{\"schemaVersion\":\"1.0\",\"form\":{\"id\":\"m\",\"formKey\":\"csat-2026\",\"name\":\"满意度\"}," +
                "\"pages\":[{\"id\":\"p1\",\"elements\":[" +
                "{\"id\":\"score\",\"type\":\"rating\",\"label\":\"评分\",\"maximum\":5}," +
                "{\"id\":\"channel\",\"type\":\"single-choice\",\"label\":\"渠道\"," +
                "\"options\":[{\"value\":\"飞机\",\"label\":\"飞机\"},{\"value\":\"高铁\",\"label\":\"高铁\"}]}," +
                "{\"id\":\"extras\",\"type\":\"multi-choice\",\"label\":\"加购\"," +
                "\"options\":[{\"value\":\"保险\",\"label\":\"保险\"},{\"value\":\"接送\",\"label\":\"接送\"}]}," +
                "{\"id\":\"memo\",\"type\":\"textarea\",\"label\":\"备注\"}]}]}"
        service.saveDraft(ENTERPRISE, findUuid(), DslFormDraftSaveReq(survey, null))
        service.publishForm(ENTERPRISE, findUuid())

        val mapper = JsonMapper()
        publicService.submit(ENTERPRISE_UUID, "csat-2026",
                DslFormSubmitReq(mapper.readTree("{\"score\":5,\"channel\":\"飞机\",\"extras\":[\"保险\"],\"memo\":\"棒\"}"), null))
        publicService.submit(ENTERPRISE_UUID, "csat-2026",
                DslFormSubmitReq(mapper.readTree("{\"score\":3,\"channel\":\"高铁\",\"extras\":[\"保险\",\"接送\"]}"), null))
        publicService.submit(ENTERPRISE_UUID, "csat-2026",
                DslFormSubmitReq(mapper.readTree("{\"score\":3,\"channel\":\"飞机\"}"), null))

        val stats = service.submissionStats(ENTERPRISE, findUuid())
        assertThat(stats.total).isEqualTo(3)
        val score = stats.elements.stream().filter { e -> "score" == e.elementId }.findFirst().orElseThrow()
        assertThat(score.filled).isEqualTo(3)
        assertThat(score.average).isEqualTo(3.7)
        assertThat(score.distribution).filteredOn { b -> b.count > 0 }
                .extracting("value", "count").containsExactly(tuple("3", 2L), tuple("5", 1L))
        val channel = stats.elements.stream().filter { e -> "channel" == e.elementId }.findFirst().orElseThrow()
        assertThat(channel.distribution).filteredOn { b -> b.count > 0 }
                .extracting("label", "count").containsExactly(tuple("飞机", 2L), tuple("高铁", 1L))
        val memo = stats.elements.stream().filter { e -> "memo" == e.elementId }.findFirst().orElseThrow()
        assertThat(memo.filled).isEqualTo(1)
        assertThat(memo.average).isNull()
    }

    @Test
    fun csvExportUsesSnapshotHeadersBomAndEscaping() {
        val tenantPort = mock(DslTenantPort::class.java)
        `when`(tenantPort.resolveEnterpriseId(ENTERPRISE_UUID)).thenReturn(ENTERPRISE)
        val publicService = DefaultDslFormPublicService(repository,
                versionRepository, submissionRepository, tenantPort, null, null)
        createForm()
        val survey = "{\"schemaVersion\":\"1.0\",\"form\":{\"id\":\"m\",\"formKey\":\"csat-2026\",\"name\":\"满意度\"}," +
                "\"pages\":[{\"id\":\"p1\",\"elements\":[{\"id\":\"memo\",\"type\":\"textarea\",\"label\":\"备注,含逗号\"}]}]}"
        service.saveDraft(ENTERPRISE, findUuid(), DslFormDraftSaveReq(survey, null))
        service.publishForm(ENTERPRISE, findUuid())
        publicService.submit(ENTERPRISE_UUID, "csat-2026",
                DslFormSubmitReq(JsonMapper()
                        .readTree("{\"memo\":\"好评,\\\"继续\\\"\"}"), null))

        val csv = service.exportSubmissionsCsv(ENTERPRISE, findUuid())
        assertThat(csv).startsWith("﻿")
        assertThat(csv).contains("\"备注,含逗号\"")          // 含逗号列 → 加引号包裹
        assertThat(csv).contains("\"好评,\"\"继续\"\"\"")     // 值内引号 → 双写翻倍
    }

    @Test
    fun invalidDraftRejectedWith400() {
        createForm()
        val bad = "{\"schemaVersion\":\"0.9\"}"
        assertThatThrownBy { service.saveDraft(ENTERPRISE, findUuid(), DslFormDraftSaveReq(bad, null)) }
                .isInstanceOfSatisfying(ProblemException::class.java) { exception ->
                    assertThat(exception.code).isEqualTo("bad_request")
                }
    }

    @Test
    fun duplicateFormKeyRejected() {
        createForm()
        assertThatThrownBy { createForm() }
                .isInstanceOfSatisfying(ProblemException::class.java) { exception ->
                    assertThat(exception.code).isEqualTo("bad_request")
                }
    }

    @Test
    fun submissionValidationConditionalRequired() {
        createForm()
        service.saveDraft(ENTERPRISE, findUuid(), DslFormDraftSaveReq(sampleFormJson(), null))
        service.publishForm(ENTERPRISE, findUuid())
        val uuid = findUuid()
        val mapper = JsonMapper.builder().build()
        val form = mapper.readTree(versionRepository.find(
                repository.findByUuid(uuid).orElseThrow().id, 1).orElseThrow().formJson)

        // channel=friend（detail 不可见）→ 缺 detail 合法
        assertThat(FormSubmissionValidator.validate(form,
                mapper.readTree("{\"name\":\"小明\",\"score\":4,\"channel\":\"friend\"}"))).isEmpty()
        // channel=other（detail 可见）→ 缺 detail 报必填
        assertThat(FormSubmissionValidator.validate(form,
                mapper.readTree("{\"name\":\"小明\",\"score\":4,\"channel\":\"other\"}")))
                .anyMatch { message -> message.contains("「说明」必填") }
        // 越界 rating + 未知字段
        assertThat(FormSubmissionValidator.validate(form,
                mapper.readTree("{\"name\":\"小明\",\"score\":9,\"channel\":\"app\",\"ghost\":1}")))
                .hasSize(2)
        // 完整合法（条件元素可见且填写）
        assertThat(FormSubmissionValidator.validate(form,
                mapper.readTree("{\"name\":\"小明\",\"score\":5,\"channel\":\"other\",\"detail\":\"电梯广告\"}"))).isEmpty()
    }

    @Test
    fun crossTenantAccessRejected() {
        createForm()
        assertThatThrownBy { service.getForm(999L, findUuid()) }
                .isInstanceOf(NoSuchElementException::class.java)
    }

    companion object {
        private val ENTERPRISE = 100L
        private const val ENTERPRISE_UUID = "e-uuid"
    }
}
