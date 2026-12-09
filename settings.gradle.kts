rootProject.name = "unilibs-dsl"

pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
}

// 本仓 2026-09-23 自 unilibs-kotlin 拆出为独立仓库。
// Maven 坐标不变：tech.zhenbei:unilibs-dsl-core / unilibs-dsl-spring-boot-starter。
//
// 版本目录不自持拷贝：导入家族主仓发布的 unilibs-version-catalog（内容即 unilibs-kotlin
// 根目录的 gradle/libs.versions.toml 原文），家族版本号只在主仓维护。
// 家族升版本流程：unilibs-kotlin 改 unilibs 键并发布（BOM + 目录）→ 本仓改下行目录版本。
//
// 家族本地仓路径：与根构建脚本同一条优先级链
// （gradle.properties maven.repo.local → 环境变量 MAVEN_USER_HOME → system property → 默认 ~/.m2）。
val configuredMavenRepoLocal = providers.gradleProperty("maven.repo.local").orNull
val configuredMavenUserHome = providers.environmentVariable("MAVEN_USER_HOME").orNull
val defaultMavenLocalRepo = "${System.getProperty("user.home")}/.m2/repository"
val effectiveMavenLocalRepo = configuredMavenRepoLocal
    ?: configuredMavenUserHome?.let { "$it/repository" }
    ?: System.getProperty("maven.repo.local")
    ?: defaultMavenLocalRepo

// 家族目录版本：家族升版本时本仓唯一要改的行（主仓改 unilibs 键并发布后）。
val familyCatalogVersion = "5.4.0"

dependencyResolutionManagement {
    // 默认 RepositoriesMode.PREFER_PROJECT：模块依赖解析仍以根构建脚本配置的仓库为准
    // （含 spring milestone 等）；这里的仓库主要服务版本目录制品 unilibs-version-catalog 的解析。
    repositories {
        maven {
            name = "unilibsFamilyLocal"
            url = uri(effectiveMavenLocalRepo)
        }
        mavenCentral()
    }
    versionCatalogs {
        create("libs") {
            // 优先导入已发布的目录制品；本地仓还没有该发布件时（清仓/冷启动/未随升版发布），
            // 回退到家族主仓同级 toml 原文——发布件内容即该文件，两者完全一致。
            val publishedCatalogPom = file(
                "$effectiveMavenLocalRepo/tech/zhenbei/unilibs-version-catalog/" +
                        "$familyCatalogVersion/unilibs-version-catalog-$familyCatalogVersion.pom"
            )
            if (publishedCatalogPom.exists()) {
                from("tech.zhenbei:unilibs-version-catalog:$familyCatalogVersion")
            } else {
                println("ℹ️ 未找到 unilibs-version-catalog:$familyCatalogVersion 发布件，回退导入 ../unilibs-kotlin/gradle/libs.versions.toml")
                from(files("../unilibs-kotlin/gradle/libs.versions.toml"))
            }
        }
    }
}


// -----------------------------------------------------------------------------
// 家族冷启动源码直连（2026-10-07，与 unilibs-iam 同款机制）
// -----------------------------------------------------------------------------
// BOM/common 任一家族发布件缺失且主仓在同级时，借用主仓两工程（projectDir
// 重定向，Gradle 原生允许项目目录在根目录之外），根脚本把坐标依赖改写到借用
// 工程——本仓从零 clone 后无需任何预发布即可 build。借用只取模块目录，不触发
// 主仓 settings，无环可成。发布件齐全时机制静默退场，解析行为与拆仓设计一致。
fun familyArtifactExists(name: String) =
    file("$effectiveMavenLocalRepo/tech/zhenbei/$name/$familyCatalogVersion").exists()

if (gradle.parent == null && file("../unilibs-kotlin").exists() && listOf(
        "unilibs-dependencies", "unilibs-common",
    ).any { !familyArtifactExists(it) }
) {
    println("🔗 家族发布件缺失，借用主仓工程（BOM/common）: ../unilibs-kotlin")
    include("unilibs-dependencies", "unilibs-common")
    project(":unilibs-dependencies").projectDir = file("../unilibs-kotlin/unilibs-dependencies")
    project(":unilibs-common").projectDir = file("../unilibs-kotlin/unilibs-common")
    // 根脚本以同一条件重算并接线（构建内文件状态不变，两处判定天然一致）
}

include("unilibs-dsl-api")
include("unilibs-dsl-core")
include("unilibs-dsl-spring-boot-starter")
