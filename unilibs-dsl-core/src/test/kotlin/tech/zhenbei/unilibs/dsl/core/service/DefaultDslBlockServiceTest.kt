package tech.zhenbei.unilibs.dsl.core.service

import tech.zhenbei.unilibs.rest.problem.ProblemException
import tech.zhenbei.unilibs.dsl.api.domain.req.DslBlockCreateReq
import tech.zhenbei.unilibs.dsl.api.domain.req.DslBlockUpdateReq
import tech.zhenbei.unilibs.dsl.core.repository.DslBlockRepository
import tech.zhenbei.unilibs.dsl.core.repository.InMemoryDslBlockRepository

import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

import java.util.NoSuchElementException

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy

/**
 * DVML Block 服务流（原方案 §31）：存子树→列表→改名/改子树→删除；
 * 重名守卫、租户隔离、子树校验（复用页面校验语义）。
 */
class DefaultDslBlockServiceTest {

    private lateinit var repository: DslBlockRepository
    private lateinit var service: DefaultDslBlockService

    @BeforeEach
    fun setUp() {
        repository = InMemoryDslBlockRepository()
        service = DefaultDslBlockService(repository)
    }

    @Test
    fun 创建返回uuid且子树须过校验() {
        val uuid = service.createBlock(ENTERPRISE, DslBlockCreateReq("热门推荐", VALID_SUBTREE))
        val block = service.getBlock(ENTERPRISE, uuid)
        assertThat(block.name).isEqualTo("热门推荐")
        assertThat(block.blockJson).contains("hero-cta")

        assertThatThrownBy {
            service.createBlock(ENTERPRISE,
                    DslBlockCreateReq("坏块", "{\"id\":\"bad\",\"type\":\"Banner\"}"))
        }
                .isInstanceOf(ProblemException::class.java)
                .hasMessageContaining("type")
    }

    @Test
    fun 企业内同名拒绝且跨企业不冲突() {
        service.createBlock(ENTERPRISE, DslBlockCreateReq("推荐", VALID_SUBTREE))
        assertThatThrownBy { service.createBlock(ENTERPRISE, DslBlockCreateReq("推荐", VALID_SUBTREE)) }
                .isInstanceOf(ProblemException::class.java)
                .hasMessageContaining("同名")
        val otherUuid = service.createBlock(OTHER_ENTERPRISE, DslBlockCreateReq("推荐", VALID_SUBTREE))
        assertThat(otherUuid).isNotBlank()
    }

    @Test
    fun 列表租户隔离且q过滤() {
        service.createBlock(ENTERPRISE, DslBlockCreateReq("热门推荐", VALID_SUBTREE))
        service.createBlock(ENTERPRISE, DslBlockCreateReq("页脚", VALID_SUBTREE))
        service.createBlock(OTHER_ENTERPRISE, DslBlockCreateReq("别家块", VALID_SUBTREE))

        val all = service.listAll(ENTERPRISE)
        assertThat(all).hasSize(2)
        assertThat(service.listBlocks(ENTERPRISE, "热门", 1, 20).data).hasSize(1)
    }

    @Test
    fun 跨企业读取404语义() {
        val uuid = service.createBlock(ENTERPRISE, DslBlockCreateReq("推荐", VALID_SUBTREE))
        assertThatThrownBy { service.getBlock(OTHER_ENTERPRISE, uuid) }
                .isInstanceOf(NoSuchElementException::class.java)
        assertThatThrownBy { service.deleteBlock(OTHER_ENTERPRISE, uuid) }
                .isInstanceOf(NoSuchElementException::class.java)
    }

    @Test
    fun 更新改名改子树且重名拦截() {
        val uuid = service.createBlock(ENTERPRISE, DslBlockCreateReq("推荐", VALID_SUBTREE))
        service.createBlock(ENTERPRISE, DslBlockCreateReq("页脚", VALID_SUBTREE))

        // 改名成功
        val renamed = service.updateBlock(ENTERPRISE, uuid, DslBlockUpdateReq("推荐A", null))
        assertThat(renamed.name).isEqualTo("推荐A")

        // 改成已有名称 → 同名拦截
        assertThatThrownBy { service.updateBlock(ENTERPRISE, uuid, DslBlockUpdateReq("页脚", null)) }
                .isInstanceOf(ProblemException::class.java)
                .hasMessageContaining("同名")

        // 改子树（含 events 子树校验通过）
        service.updateBlock(ENTERPRISE, uuid,
                DslBlockUpdateReq(null, "{\"id\":\"solo\",\"type\":\"spacer\",\"props\":{\"height\":8}}"))
        assertThat(service.getBlock(ENTERPRISE, uuid).blockJson).contains("solo")
    }

    @Test
    fun 删除后不可读() {
        val uuid = service.createBlock(ENTERPRISE, DslBlockCreateReq("推荐", VALID_SUBTREE))
        service.deleteBlock(ENTERPRISE, uuid)
        assertThatThrownBy { service.getBlock(ENTERPRISE, uuid) }
                .isInstanceOf(NoSuchElementException::class.java)
    }

    companion object {
        private val ENTERPRISE = 100L
        private val OTHER_ENTERPRISE = 200L

        private val VALID_SUBTREE = """
            {"id":"hero","type":"container","props":{"direction":"column"},"children":[
              {"id":"hero-title","type":"text","props":{"text":"标题"}},
              {"id":"hero-cta","type":"button","props":{"text":"去看看"},
               "events":{"tap":{"type":"navigate","target":"dvml:home"}}}
            ]}
            """
    }
}
