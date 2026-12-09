package tech.zhenbei.unilibs.dsl.core.service

import tech.zhenbei.unilibs.dsl.core.entity.DslPageEntity
import tech.zhenbei.unilibs.dsl.core.repository.DslPageRepository

import java.util.NoSuchElementException
import java.util.Objects

/**
 * 页面租户内查找：uuid 不存在与跨企业访问一律 404 语义（NoSuchElementException），
 * 不向调用方泄露他租户行是否存在。
 */
internal object DslPageLookup {

    fun requirePage(repository: DslPageRepository, enterpriseId: Long?, pageUuid: String): DslPageEntity {
        val page = repository.findByUuid(pageUuid)
                .orElseThrow { NoSuchElementException("DVML page not found: $pageUuid") }
        if (!Objects.equals(page.enterpriseId, enterpriseId)) {
            throw NoSuchElementException("DVML page not found: $pageUuid")
        }
        return page
    }
}
