plugins {
    `java-library`
    kotlin("jvm")
    kotlin("plugin.spring")
    `maven-publish`
}

description = "Unilibs DSL Engine Spring Boot Starter — 端口 SPI 装配（事件→Spring 事件、缓存缺省降级）"

dependencies {
    // 内核
    api(project(":unilibs-dsl-core"))

    // 自动装配
    implementation(libs.spring.boot.autoconfigure)
    implementation(libs.spring.context)

    // 测试
    testImplementation(libs.spring.boot.starter.test)
    testImplementation(libs.bundles.test)
}
