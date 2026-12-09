package tech.zhenbei.unilibs.dsl.core.service

import tech.zhenbei.unilibs.dsl.api.domain.event.DslFormSubmittedEvent
import tech.zhenbei.unilibs.dsl.api.domain.req.DslFormSubmitReq
import tech.zhenbei.unilibs.dsl.api.port.DslContextPort
import tech.zhenbei.unilibs.dsl.api.port.DslFormUnitOfWork
import tech.zhenbei.unilibs.dsl.api.port.DslTenantPort
import tech.zhenbei.unilibs.dsl.api.support.DslExceptions
import tech.zhenbei.unilibs.dsl.core.entity.DslFormEntity
import tech.zhenbei.unilibs.dsl.core.entity.DslFormSubmissionEntity
import tech.zhenbei.unilibs.dsl.core.repository.DslDuplicateKeyException
import tech.zhenbei.unilibs.dsl.core.repository.DslFormRepository
import tech.zhenbei.unilibs.dsl.core.repository.DslFormSubmissionRepository
import tech.zhenbei.unilibs.dsl.core.repository.DslFormVersionRepository
import tech.zhenbei.unilibs.dsl.core.service.validate.FsmlFieldRegistry
import tech.zhenbei.unilibs.dsl.port.DslEventPort

import tools.jackson.databind.JsonNode

/**
 * Ready-to-use adapter. Persistent hosts pass an explicit unit of work or subclass the template.
 */
class DefaultDslFormPublicService(
    repository: DslFormRepository,
    versionRepository: DslFormVersionRepository,
    submissionRepository: DslFormSubmissionRepository,
    tenantPort: DslTenantPort?,
    contextPort: DslContextPort?,
    eventPort: DslEventPort?,
    fields: FsmlFieldRegistry,
    unitOfWork: DslFormUnitOfWork,
) : AbstractDslFormPublicService(repository, versionRepository, submissionRepository, tenantPort, contextPort, fields, unitOfWork) {

    private val events: DslEventPort? = eventPort

    constructor(
            repository: DslFormRepository,
            versionRepository: DslFormVersionRepository,
            submissionRepository: DslFormSubmissionRepository,
            tenantPort: DslTenantPort?,
            contextPort: DslContextPort?,
            eventPort: DslEventPort?,
    ) : this(repository, versionRepository, submissionRepository, tenantPort, contextPort, eventPort,
            FsmlFieldRegistry.DEFAULT, DirectDslFormUnitOfWork.forInMemory(repository, versionRepository, submissionRepository))

    override fun validateBusinessSubmission(enterpriseId: Long?, formKey: String?, form: JsonNode,
                                            answers: JsonNode?, request: DslFormSubmitReq?) {
        // This host has no additional field policy. Standard validation already ran in the final template.
    }

    override fun submissionCommitted(form: DslFormEntity,
                                     submission: DslFormSubmissionEntity,
                                     document: JsonNode, answers: JsonNode?,
                                     request: DslFormSubmitReq?) {
        if (events == null) return
        events.publish(DslFormSubmittedEvent(form.enterpriseId, form.uuid, form.formKey,
                submission.uuid, submission.version!!, document.toString(), submission.answersJson,
                submission.submitterRef, submission.context))
    }

    override fun duplicateSubmission(failure: DslDuplicateKeyException): RuntimeException {
        return DslExceptions.conflict("提交与已有数据冲突")
    }
}
