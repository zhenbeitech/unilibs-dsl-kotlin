package tech.zhenbei.unilibs.dsl.core.entity

import java.time.LocalDateTime

/**
 * DVML Block：企业内可复用节点子树（原方案 §31），(enterpriseId, name) 唯一。
 */
class DslBlockEntity {
    var id: Long? = null

    /**
     * 对外不透明行标识（DB uuid 列）
     */
    var uuid: String? = null
    var enterpriseId: Long? = null
    var name: String? = null

    /**
     * 节点子树 JSON（Node DSL 片段）
     */
    var blockJson: String? = null
    var createdAt: LocalDateTime? = null
    var updatedAt: LocalDateTime? = null
}
