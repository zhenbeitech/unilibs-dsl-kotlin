package tech.zhenbei.unilibs.dsl.api.port

import java.util.function.Supplier

/**
 * Host executes one atomic operation and serializes mutations of the tenant/document key.
 * Implement using a transaction plus database lock (not subclass AOP: templates are final).
 * afterCommit joins the active transaction; implementations must not run it before commit.
 */
interface DslFormUnitOfWork {
    fun <T> execute(enterpriseId: Long?, documentKey: String, operation: Supplier<T>): T

    fun afterCommit(operation: Runnable)
}
