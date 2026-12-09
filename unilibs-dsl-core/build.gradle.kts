plugins {
    `java-library`
    kotlin("jvm")
    // @Transactional 编排层（DefaultDslPageService 等）需 CGLIB 代理：AllOpen 使注解类/成员 open
    kotlin("plugin.spring")
    `maven-publish`
}

description = "Unilibs DSL Engine Core — schema 驱动 DSL 文档的版本/校验/编译内核（纯 Kotlin，零 Spring）"

dependencies {
    // Shared schema execution is a core mechanism; hosts never implement JSON Schema validation.
    api(project(":unilibs-dsl-api"))
    implementation("com.networknt:json-schema-validator:3.0.1")

    // 单一豁免（模板 1.3-3 注记）：编排层多写原子性靠 @Transactional，注解只在有
    // 事务管理器的 Spring 宿主生效；非 Spring 宿主为惰性元注解。
    compileOnly("org.springframework:spring-tx")

}
