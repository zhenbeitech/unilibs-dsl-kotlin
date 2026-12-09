package tech.zhenbei.unilibs.dsl.core.service

import tech.zhenbei.unilibs.rest.problem.ProblemException
import tech.zhenbei.unilibs.dsl.api.domain.enums.DslPageStatus
import tech.zhenbei.unilibs.dsl.api.domain.resp.DslPublicPageResp
import tech.zhenbei.unilibs.dsl.api.port.DslTenantPort
import tech.zhenbei.unilibs.dsl.api.service.DslPublicService
import tech.zhenbei.unilibs.dsl.api.support.DslExceptions
import tech.zhenbei.unilibs.dsl.core.entity.DslPageEntity
import tech.zhenbei.unilibs.dsl.core.entity.DslPageVersionEntity
import tech.zhenbei.unilibs.dsl.core.repository.DslPageRepository
import tech.zhenbei.unilibs.dsl.core.repository.DslPageVersionRepository
import tech.zhenbei.unilibs.dsl.core.service.runtime.DslSnapshotCache

import java.util.NoSuchElementException

/**
 * C 端公开读取：企业由 enterpriseUuid 解析（content feed/diy 同款），
 * 只暴露已发布版本指针指向的不可变快照（原方案 §56：Runtime 永不读草稿）。
 * 未发布/跨企业/已删除一律 404（不区分「不存在」与「不可见」）。
 */
class DefaultDslPublicService(
    private val repository: DslPageRepository,
    private val versionRepository: DslPageVersionRepository,
    /**
     * 上游 system 模块可缺席（ObjectProvider 纪律）：缺席时 C 端读取不可用
     */
    private val tenantPort: DslTenantPort?,
    /**
     * 快照读缓存可缺席（redis 未装配时为 null，降级直读）
     */
    private val snapshotCache: DslSnapshotCache?,
) : DslPublicService {

    override fun publishedPage(enterpriseUuid: String?, pageKey: String?): DslPublicPageResp {
        val enterpriseId = resolveEnterpriseId(enterpriseUuid)
        if (pageKey == null || pageKey.isBlank()) {
            throw badRequest("缺少 pageKey")
        }
        if (snapshotCache != null) {
            val cached = snapshotCache.get(enterpriseId, pageKey.trim())
            if (cached.isPresent) {
                return cached.get()
            }
        }
        val page = repository.findByKey(enterpriseId, pageKey.trim())
                .orElseThrow { NoSuchElementException("DVML page not found: $pageKey") }
        if (page.status != DslPageStatus.PUBLISHED || page.publishedVersionId == null) {
            throw NoSuchElementException("DVML page not published: $pageKey")
        }
        val version = versionRepository.findById(page.publishedVersionId)
                .orElseThrow { NoSuchElementException("DVML page version missing: $pageKey") }
        val resp = DslPublicPageResp(page.pageKey!!, version.schemaJson!!, version.version,
                version.schemaVersion!!)
        if (snapshotCache != null) {
            snapshotCache.put(enterpriseId, pageKey.trim(), resp)
        }
        return resp
    }

    private fun resolveEnterpriseId(enterpriseUuid: String?): Long {
        if (enterpriseUuid == null || enterpriseUuid.isBlank()) {
            throw badRequest("缺少 enterpriseUuid")
        }
        if (tenantPort == null) {
            throw DslExceptions.serviceUnavailable("企业服务不可用")
        }
        val id = tenantPort.resolveEnterpriseId(enterpriseUuid.trim())
            ?: throw NoSuchElementException("Enterprise not found: $enterpriseUuid")
        return id
    }

    companion object {
        private fun badRequest(message: String): ProblemException {
            return DslExceptions.badRequest(message)
        }
    }
}
