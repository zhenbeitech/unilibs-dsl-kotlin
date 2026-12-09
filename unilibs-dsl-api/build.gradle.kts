plugins {
    `java-library`
    kotlin("jvm")
    `maven-publish`
}

description =
    "Unilibs DSL Standard — 契约标准（枚举词根/Req/Resp/服务接口/事件/宿主端口）+ 引擎 SPI（版本/缓存/事件/租户/上下文端口）"

dependencies {
    // 契约面：PageResult 分页信封（5.2.0 起 REST 协议件归 unilibs-rest）+ 异常族仍在 common
    api(libs.unilibs.common)
    api(libs.unilibs.rest)

    // 契约用 JsonNode（DSL 文档内容形态）
    api(libs.jackson.databind)

    // Req 上的校验注解
    compileOnly("jakarta.validation:jakarta.validation-api")
}
