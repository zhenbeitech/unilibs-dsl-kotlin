package tech.zhenbei.unilibs.dsl.core.repository

/**
 * 仓储唯一键冲突（core 内核形态，替代 spring-dao DuplicateKeyException）：
 * InMemory 实现主动模拟 DB 唯一约束（如 uk_dvml_form_submissions 部分唯一索引）；
 * 宿主 MyBatis/jOOQ 适配层负责把底层唯一约束冲突翻译成本类型，服务层统一 catch。
 */
class DslDuplicateKeyException(constraint: String?) : RuntimeException(constraint) {
}
