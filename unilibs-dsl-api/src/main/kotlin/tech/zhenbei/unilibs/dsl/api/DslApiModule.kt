package tech.zhenbei.unilibs.dsl.api

/**
 * DVML 页面引擎公共契约：Page DSL 页面的草稿/不可变版本发布/回滚、C 端运行时读取。
 * 协议与前端 @unilibs/dvml-schema（JSON Schema 2020-12）同源，见
 * docs/superpowers/specs/2026-09-11-dvml-page-engine-design.md。
 */
class DslApiModule private constructor()
