package tech.zhenbei.unilibs.dsl.core.service

import tech.zhenbei.unilibs.dsl.api.port.DslFormUnitOfWork
import tech.zhenbei.unilibs.dsl.core.repository.DslFormRepository
import tech.zhenbei.unilibs.dsl.core.repository.DslFormSubmissionRepository
import tech.zhenbei.unilibs.dsl.core.repository.DslFormVersionRepository
import tech.zhenbei.unilibs.dsl.core.service.validate.FsmlFieldRegistry

/**
 * Ready-to-use adapter. Persistent hosts pass an explicit unit of work or subclass the template.
 */
class DefaultDslFormService(
    repository: DslFormRepository,
    versionRepository: DslFormVersionRepository,
    submissionRepository: DslFormSubmissionRepository,
    fields: FsmlFieldRegistry,
    unitOfWork: DslFormUnitOfWork,
) : AbstractDslFormService(repository, versionRepository, submissionRepository, fields, unitOfWork) {

    constructor(
            repository: DslFormRepository,
            versionRepository: DslFormVersionRepository,
            submissionRepository: DslFormSubmissionRepository,
    ) : this(repository, versionRepository, submissionRepository,
            FsmlFieldRegistry.DEFAULT, DirectDslFormUnitOfWork.forInMemory(repository, versionRepository, submissionRepository))
}
