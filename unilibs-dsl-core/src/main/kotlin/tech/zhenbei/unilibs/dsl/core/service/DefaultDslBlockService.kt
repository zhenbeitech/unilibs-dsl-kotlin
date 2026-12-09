package tech.zhenbei.unilibs.dsl.core.service

import tech.zhenbei.unilibs.rest.problem.ProblemException
import tech.zhenbei.unilibs.dsl.api.domain.req.DslBlockCreateReq
import tech.zhenbei.unilibs.dsl.api.domain.req.DslBlockUpdateReq
import tech.zhenbei.unilibs.dsl.api.domain.resp.DslBlockResp
import tech.zhenbei.unilibs.dsl.api.service.DslBlockService
import tech.zhenbei.unilibs.dsl.api.support.DslExceptions
import tech.zhenbei.unilibs.dsl.core.entity.DslBlockEntity
import tech.zhenbei.unilibs.dsl.core.repository.DslBlockRepository
import tech.zhenbei.unilibs.dsl.core.service.validate.DslBlockJsonValidator
import tech.zhenbei.unilibs.dsl.core.service.validate.DslPageJsonValidator
import tech.zhenbei.unilibs.dsl.core.support.DslPages
import tech.zhenbei.unilibs.rest.pagination.PageResult

import java.time.LocalDateTime
import java.util.NoSuchElementException
import java.util.Objects

/**
 * DVML Block 控制台操作（原方案 §31）：保存节点子树为企业级可复用组合。
 * 保存/更新路径强制子树校验（复用页面校验语义）；插入页面由编辑器重生成 id。
 */
class DefaultDslBlockService(
    private val repository: DslBlockRepository,
) : DslBlockService {

    override fun createBlock(enterpriseId: Long?, req: DslBlockCreateReq): String {
        requireEnterpriseId(enterpriseId)
        val name = requireName(req.name)
        if (repository.findByName(enterpriseId, name).isPresent) {
            throw badRequest("同名 Block 已存在: $name")
        }
        val blockJson = requireBlockJson(req.blockJson)
        val block = DslBlockEntity()
        block.enterpriseId = enterpriseId
        block.name = name
        block.blockJson = blockJson
        block.createdAt = LocalDateTime.now()
        block.updatedAt = LocalDateTime.now()
        repository.save(block)
        return block.uuid!!
    }

    override fun listBlocks(enterpriseId: Long?, q: String?, page: Int?, size: Int?): PageResult<DslBlockResp> {
        val rows = repository.query(requireEnterpriseId(enterpriseId), q).stream()
                .map { obj: DslBlockEntity -> toResp(obj) }
                .toList()
        return DslPages.slice(rows, page, size)
    }

    override fun listAll(enterpriseId: Long?): List<DslBlockResp> {
        return repository.query(requireEnterpriseId(enterpriseId), null).stream()
                .map { obj: DslBlockEntity -> toResp(obj) }
                .toList()
    }

    override fun getBlock(enterpriseId: Long?, blockUuid: String): DslBlockResp {
        return toResp(requireBlock(enterpriseId, blockUuid))
    }

    override fun updateBlock(enterpriseId: Long?, blockUuid: String, req: DslBlockUpdateReq): DslBlockResp {
        val block = requireBlock(enterpriseId, blockUuid)
        if (req.name != null) {
            val name = requireName(req.name)
            repository.findByName(enterpriseId, name)
                    .filter { other -> !Objects.equals(other.id, block.id) }
                    .ifPresent { other ->
                        throw badRequest("同名 Block 已存在: $name")
                    }
            block.name = name
        }
        if (req.blockJson != null) {
            block.blockJson = requireBlockJson(req.blockJson)
        }
        block.updatedAt = LocalDateTime.now()
        repository.save(block)
        return toResp(block)
    }

    override fun deleteBlock(enterpriseId: Long?, blockUuid: String) {
        val block = requireBlock(enterpriseId, blockUuid)
        repository.delete(block.id)
    }

    private fun requireBlock(enterpriseId: Long?, blockUuid: String): DslBlockEntity {
        val block = repository.findByUuid(blockUuid)
                .orElseThrow { NoSuchElementException("DVML block not found: $blockUuid") }
        if (!Objects.equals(block.enterpriseId, requireEnterpriseId(enterpriseId))) {
            throw NoSuchElementException("DVML block not found: $blockUuid")
        }
        return block
    }

    companion object {
        private const val MAX_NAME = 64
        private const val MAX_JSON_LENGTH = DslPageJsonValidator.MAX_JSON_LENGTH

        private fun requireName(name: String?): String {
            if (name == null || name.isBlank()) {
                throw badRequest("Block 名称不能为空")
            }
            val trimmed = name.trim()
            if (trimmed.length > MAX_NAME) {
                throw badRequest("Block 名称最长 " + MAX_NAME + " 字")
            }
            return trimmed
        }

        /**
         * 保存前权威校验（子树规则与页面一致）；超限与空值同面拒绝
         */
        private fun requireBlockJson(blockJson: String?): String {
            if (blockJson == null || blockJson.isBlank()) {
                throw badRequest("Block JSON 不能为空")
            }
            if (blockJson.length > MAX_JSON_LENGTH) {
                throw badRequest("Block JSON 超过 " + (MAX_JSON_LENGTH / 1024) + "KB 上限")
            }
            DslBlockJsonValidator.parseValid(blockJson)
            return blockJson
        }

        private fun toResp(block: DslBlockEntity): DslBlockResp {
            return DslBlockResp(block.uuid!!, block.name!!, block.blockJson!!,
                    block.createdAt, block.updatedAt)
        }

        private fun requireEnterpriseId(enterpriseId: Long?): Long {
            if (enterpriseId == null) {
                throw IllegalStateException("enterpriseId is required")
            }
            return enterpriseId
        }

        @JvmStatic
        internal fun badRequest(message: String): ProblemException {
            return DslExceptions.badRequest(message)
        }
    }
}
