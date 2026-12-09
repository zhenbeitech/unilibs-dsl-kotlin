package tech.zhenbei.unilibs.dsl.autoconfigure

import org.springframework.beans.factory.ObjectProvider
import org.springframework.boot.autoconfigure.AutoConfiguration
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.context.ApplicationEventPublisher
import org.springframework.context.annotation.Bean
import tech.zhenbei.unilibs.dsl.api.port.DslContextPort
import tech.zhenbei.unilibs.dsl.api.port.DslTenantPort
import tech.zhenbei.unilibs.dsl.api.service.*
import tech.zhenbei.unilibs.dsl.core.repository.*
import tech.zhenbei.unilibs.dsl.core.service.*
import tech.zhenbei.unilibs.dsl.core.service.runtime.DslSnapshotCache
import tech.zhenbei.unilibs.dsl.port.DslCachePort
import tech.zhenbei.unilibs.dsl.port.DslEventPort

/**
 * DSL 引擎装配（2026-10-18 模板对齐：与 unilibs-metadata starter 同款方法体判定）。
 *
 * - **FSML 仓储**：内存实现仅显式 unilibs.dsl.fsml.in-memory.enabled=true 时装配，持久宿主必须给事务执行器。
 * - **仓储端口**：`@ConditionalOnMissingBean` 兜底 InMemory（auto-config 晚于组件扫描，
 *   对扫描注册的宿主适配可靠；宿主适配若自身是 auto-configuration 须 `@AutoConfigureBefore`
 *   本类）——不使用「自己类型 bean 方法内 ObjectProvider 查自己类型」的自查写法；
 * - **服务编排**：依赖全部可由兜底仓储满足，恒装配；Tenant/Context/Event/Cache
 *   端口可空取用（缺席 = 公开读取降级不可用 / 不发事件 / 直读降级，各自既定语义）；
 * - **DocumentStore**：服务内部按需构造（store = 一份文档 × 一个租户），不注册 bean；
 * - **内核端口默认值**：Event → Spring 事件总线、Cache → Noop（可降级端口才给默认）；
 *   Tenant/Context **刻意不给默认**——租户/会话语义只有宿主知道，缺席按契约降级或拒绝。
 *
 * 宿主专属编排（如 DslPatchAiService 依赖宿主 AI 客户端）由宿主自行注册。
 * `unilibs.dsl.enabled=false` 整体退出。
 */
@AutoConfiguration
@ConditionalOnProperty(prefix = "unilibs.dsl", name = ["enabled"], havingValue = "true", matchIfMissing = true)
class DslAutoConfiguration {

    // ---------- 内核端口默认值（可降级端口才给默认） ----------

    @Bean
    @ConditionalOnMissingBean(DslEventPort::class)
    fun springDslEventPort(publisher: ApplicationEventPublisher): DslEventPort =
        SpringDslEventPort(publisher)

    @Bean
    @ConditionalOnMissingBean(DslCachePort::class)
    fun noopDslCachePort(): DslCachePort = NoopDslCachePort()

    // ---------- 仓储端口：宿主适配在场即用，缺席内存兜底 ----------

    @Bean
    @ConditionalOnMissingBean(DslPageRepository::class)
    @ConditionalOnProperty(prefix = "unilibs.dsl.dvml.in-memory", name = ["enabled"], havingValue = "true")
    fun dslPageRepository(): DslPageRepository =
        tech.zhenbei.unilibs.dsl.core.repository.InMemoryDslPageRepository()

    @Bean
    @ConditionalOnMissingBean(DslPageVersionRepository::class)
    @ConditionalOnProperty(prefix = "unilibs.dsl.dvml.in-memory", name = ["enabled"], havingValue = "true")
    fun dslPageVersionRepository(): DslPageVersionRepository =
        tech.zhenbei.unilibs.dsl.core.repository.InMemoryDslPageVersionRepository()

    @Bean
    @ConditionalOnMissingBean(DslPageTemplateRepository::class)
    @ConditionalOnProperty(prefix = "unilibs.dsl.dvml.in-memory", name = ["enabled"], havingValue = "true")
    fun dslPageTemplateRepository(): DslPageTemplateRepository =
        tech.zhenbei.unilibs.dsl.core.repository.InMemoryDslPageTemplateRepository()

    @Bean
    @ConditionalOnMissingBean(DslBlockRepository::class)
    @ConditionalOnProperty(prefix = "unilibs.dsl.dvml.in-memory", name = ["enabled"], havingValue = "true")
    fun dslBlockRepository(): DslBlockRepository =
        tech.zhenbei.unilibs.dsl.core.repository.InMemoryDslBlockRepository()

    @Bean
    @ConditionalOnMissingBean(DslFormRepository::class)
    @ConditionalOnProperty(prefix = "unilibs.dsl.fsml.in-memory", name = ["enabled"], havingValue = "true")
    fun dslFormRepository(): DslFormRepository =
        tech.zhenbei.unilibs.dsl.core.repository.InMemoryDslFormRepository()

    @Bean
    @ConditionalOnMissingBean(DslFormSubmissionRepository::class)
    @ConditionalOnProperty(prefix = "unilibs.dsl.fsml.in-memory", name = ["enabled"], havingValue = "true")
    fun dslFormSubmissionRepository(): DslFormSubmissionRepository =
        tech.zhenbei.unilibs.dsl.core.repository.InMemoryDslFormSubmissionRepository()

    @Bean
    @ConditionalOnMissingBean(DslFormVersionRepository::class)
    @ConditionalOnProperty(prefix = "unilibs.dsl.fsml.in-memory", name = ["enabled"], havingValue = "true")
    fun dslFormVersionRepository(): DslFormVersionRepository =
        tech.zhenbei.unilibs.dsl.core.repository.InMemoryDslFormVersionRepository()

    // ---------- 服务编排 ----------

    @Bean
    @ConditionalOnMissingBean(DslSnapshotCache::class)
    fun dslSnapshotCache(cachePorts: ObjectProvider<DslCachePort>): DslSnapshotCache =
        DslSnapshotCache(cachePorts.getIfAvailable())

    @Bean
    @ConditionalOnMissingBean(DslPageValidator::class)
    fun dslPageValidator(): DslPageValidator = DefaultDslPageValidator()

    @Bean
    @ConditionalOnMissingBean(DslPageService::class)
    fun dslPageService(
        pageRepository: DslPageRepository,
        versionRepository: DslPageVersionRepository,
        snapshotCache: DslSnapshotCache,
        pageValidator: DslPageValidator,
    ): DslPageService = DefaultDslPageService(pageRepository, versionRepository, snapshotCache, pageValidator)

    @Bean
    @ConditionalOnMissingBean(DslPagePatchService::class)
    fun dslPagePatchService(
        pageRepository: DslPageRepository,
        pageService: DslPageService,
        pageValidator: DslPageValidator,
    ): DslPagePatchService = DefaultDslPagePatchService(pageRepository, pageService, pageValidator)

    @Bean
    @ConditionalOnMissingBean(DslPageVersionService::class)
    fun dslPageVersionService(
        pageRepository: DslPageRepository,
        versionRepository: DslPageVersionRepository,
        snapshotCache: DslSnapshotCache,
        pageValidator: DslPageValidator,
    ): DslPageVersionService =
        DefaultDslPageVersionService(pageRepository, versionRepository, snapshotCache, pageValidator)

    @Bean
    @ConditionalOnMissingBean(DslPageTemplateService::class)
    fun dslPageTemplateService(
        templateRepository: DslPageTemplateRepository,
        pageService: DslPageService,
        pageValidator: DslPageValidator,
    ): DslPageTemplateService = DefaultDslPageTemplateService(templateRepository, pageService, pageValidator)

    @Bean
    @ConditionalOnMissingBean(DslBlockService::class)
    fun dslBlockService(blockRepository: DslBlockRepository): DslBlockService =
        DefaultDslBlockService(blockRepository)

    @Bean
    @ConditionalOnMissingBean(tech.zhenbei.unilibs.dsl.core.service.validate.FsmlFieldRegistry::class)
    fun fsmlFieldRegistry(fields: ObjectProvider<tech.zhenbei.unilibs.dsl.api.form.FsmlFieldType>) =
        tech.zhenbei.unilibs.dsl.core.service.validate.FsmlFieldRegistry(fields.orderedStream().toList())

    @Bean
    @ConditionalOnMissingBean(tech.zhenbei.unilibs.dsl.api.port.DslFormUnitOfWork::class)
    fun fsmlUnitOfWork(
        forms: DslFormRepository,
        versions: DslFormVersionRepository,
        submissions: DslFormSubmissionRepository
    ): tech.zhenbei.unilibs.dsl.api.port.DslFormUnitOfWork {
        check(
            forms is tech.zhenbei.unilibs.dsl.core.repository.InMemoryDslFormRepository &&
                    versions is tech.zhenbei.unilibs.dsl.core.repository.InMemoryDslFormVersionRepository &&
                    submissions is tech.zhenbei.unilibs.dsl.core.repository.InMemoryDslFormSubmissionRepository
        ) {
            "Persistent FSML repositories require a host DslFormUnitOfWork (transaction + lock)"
        }
        return tech.zhenbei.unilibs.dsl.core.service.DirectDslFormUnitOfWork()
    }

    @Bean
    @ConditionalOnMissingBean(DslFormService::class)
    fun dslFormService(
        formRepository: DslFormRepository,
        formVersionRepository: DslFormVersionRepository,
        submissionRepository: DslFormSubmissionRepository,
        fields: tech.zhenbei.unilibs.dsl.core.service.validate.FsmlFieldRegistry,
        unitOfWork: tech.zhenbei.unilibs.dsl.api.port.DslFormUnitOfWork,
    ): DslFormService =
        DefaultDslFormService(formRepository, formVersionRepository, submissionRepository, fields, unitOfWork)

    @Bean
    @ConditionalOnMissingBean(DslFormPublicService::class)
    fun dslFormPublicService(
        formRepository: DslFormRepository,
        formVersionRepository: DslFormVersionRepository,
        submissionRepository: DslFormSubmissionRepository,
        tenantPorts: ObjectProvider<DslTenantPort>,
        contextPorts: ObjectProvider<DslContextPort>,
        eventPorts: ObjectProvider<DslEventPort>,
        fields: tech.zhenbei.unilibs.dsl.core.service.validate.FsmlFieldRegistry,
        unitOfWork: tech.zhenbei.unilibs.dsl.api.port.DslFormUnitOfWork,
    ): DslFormPublicService = DefaultDslFormPublicService(
        formRepository, formVersionRepository, submissionRepository,
        tenantPorts.getIfAvailable(), contextPorts.getIfAvailable(), eventPorts.getIfAvailable(), fields, unitOfWork,
    )

    @Bean
    @ConditionalOnMissingBean(DslPublicService::class)
    fun dslPublicService(
        pageRepository: DslPageRepository,
        versionRepository: DslPageVersionRepository,
        tenantPorts: ObjectProvider<DslTenantPort>,
        snapshotCache: DslSnapshotCache,
    ): DslPublicService = DefaultDslPublicService(
        pageRepository, versionRepository, tenantPorts.getIfAvailable(), snapshotCache,
    )
}
