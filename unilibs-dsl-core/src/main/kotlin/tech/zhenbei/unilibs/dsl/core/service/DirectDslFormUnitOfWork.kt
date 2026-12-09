package tech.zhenbei.unilibs.dsl.core.service

import tech.zhenbei.unilibs.dsl.api.port.DslFormUnitOfWork
import tech.zhenbei.unilibs.dsl.core.repository.DslFormRepository
import tech.zhenbei.unilibs.dsl.core.repository.DslFormSubmissionRepository
import tech.zhenbei.unilibs.dsl.core.repository.DslFormVersionRepository
import tech.zhenbei.unilibs.dsl.core.repository.InMemoryDslFormRepository
import tech.zhenbei.unilibs.dsl.core.repository.InMemoryDslFormSubmissionRepository
import tech.zhenbei.unilibs.dsl.core.repository.InMemoryDslFormVersionRepository

import java.util.function.Supplier

/**
 * Explicit single-process development/test adapter. Does not provide database rollback.
 * Persistent hosts MUST supply a transaction/lock adapter instead.
 */
class DirectDslFormUnitOfWork : DslFormUnitOfWork {
    override fun <T> execute(enterpriseId: Long?, documentKey: String, operation: Supplier<T>): T {
        return operation.get()
    }

    override fun afterCommit(operation: Runnable) {
        operation.run()
    }

    companion object {
        @JvmStatic
        fun forInMemory(
                forms: DslFormRepository,
                versions: DslFormVersionRepository,
                submissions: DslFormSubmissionRepository,
        ): DirectDslFormUnitOfWork {
            if (forms !is InMemoryDslFormRepository
                    || versions !is InMemoryDslFormVersionRepository
                    || submissions !is InMemoryDslFormSubmissionRepository)
                throw IllegalArgumentException("Persistent FSML repositories require an explicit DslFormUnitOfWork")
            return DirectDslFormUnitOfWork()
        }
    }
}
