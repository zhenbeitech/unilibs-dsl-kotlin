package tech.zhenbei.unilibs.dsl.api.support

import tech.zhenbei.unilibs.rest.problem.ProblemException

import java.util.NoSuchElementException

/**
 * DSL 契约异常工厂（家族错误标准 rest.problem 哨兵）。内核与编排层零
 * Spring-web 依赖——HTTP 状态语义收敛在这里，宿主 advice 负责对外装配。
 */
object DslExceptions {

    @JvmStatic
    fun badRequest(message: String): ProblemException {
        return ProblemException.badRequest(message)
    }

    @JvmStatic
    fun conflict(message: String): ProblemException {
        return ProblemException.conflict(message)
    }

    @JvmStatic
    fun serviceUnavailable(message: String): ProblemException {
        return ProblemException.serviceUnavailable(message)
    }

    /**
     * 「按 uuid/id 找不到」统一 404：经宿主 UniExceptionControllerAdvice 的
     * NoSuchElementException 映射出口。
     */
    @JvmStatic
    fun notFound(message: String): NoSuchElementException {
        return NoSuchElementException(message)
    }
}
