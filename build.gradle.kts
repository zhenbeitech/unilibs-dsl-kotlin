import org.jetbrains.kotlin.gradle.dsl.JvmDefaultMode
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinJvmProjectExtension

// -----------------------------------------------------------------------------
// 本仓 2026-09-23 自 unilibs-kotlin 拆出为独立仓库（用户指令）。
// 约定与 unilibs-kotlin 根脚本保持一致，仅两处因拆仓而变：
//   1. 家族 BOM：原 project(":unilibs-dependencies") → 已发布坐标 libs.unilibs.dependencies
//   2. 家族仓库：unilibs-common 等家族制品不在 Maven Central，恒从本地家族仓解析
// Maven 坐标 / 版本 / POM 元数据 / publishAllToMavenLocal 流程全部不变。
// -----------------------------------------------------------------------------

// 根工程统一元信息：所有子模块继承这里的 group / version，发布坐标保持一致。
group = "tech.zhenbei"
version = libs.versions.unilibs.get()

// Java 版本策略：JDK 25 编译，产物兼容 JDK 21+（与 unilibs-kotlin 一致）
val targetJavaVersion = libs.versions.javaversion.get().toInt()
val toolchainJavaVersion = libs.versions.javaToolchain.get().toInt()

// -----------------------------------------------------------------------------
// Maven 本地仓库策略（与 unilibs-kotlin 根脚本同逻辑）
// -----------------------------------------------------------------------------
// 按以下优先级确定 Maven 本地仓库路径：
// 1. gradle.properties 中的 maven.repo.local
// 2. 环境变量 MAVEN_USER_HOME/repository
// 3. JVM system property: maven.repo.local
// 4. 默认 ~/.m2/repository
// publishToMavenLocal 实际读取 JVM system property，在构建初始化阶段统一写回，
// 确保发布路径与解析路径一致。
val configuredMavenRepoLocal = providers.gradleProperty("maven.repo.local").orNull
val configuredMavenUserHome = providers.environmentVariable("MAVEN_USER_HOME").orNull
val defaultMavenLocalRepo = "${System.getProperty("user.home")}/.m2/repository"
val effectiveMavenLocalRepo = configuredMavenRepoLocal
    ?: configuredMavenUserHome?.let { "$it/repository" }
    ?: System.getProperty("maven.repo.local")
    ?: defaultMavenLocalRepo

System.setProperty("maven.repo.local", effectiveMavenLocalRepo)

// 家族冷启动源码直连标记（判定与借用工程并入见 settings.gradle.kts 尾部；
// 此处以同一条件重算——构建内文件状态不变，两处判定天然一致）
val familyColdSource = gradle.parent == null && file("../unilibs-kotlin").exists() && listOf(
    "unilibs-dependencies", "unilibs-common",
).any { !file("$effectiveMavenLocalRepo/tech/zhenbei/$it/${libs.versions.unilibs.get()}").exists() }

// -----------------------------------------------------------------------------
// 插件版本声明（子模块用 kotlin("jvm") / kotlin("plugin.spring") 等不带 version 引用）
// -----------------------------------------------------------------------------
plugins {
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.spring) apply false
}

// -----------------------------------------------------------------------------
// 仓库配置
// -----------------------------------------------------------------------------
fun Project.configureRepositories() {
    repositories {
        // 家族仓库：unilibs-common / unilibs-dependencies 等家族制品不在 Maven Central，
        // 恒从与 publishAllToMavenLocal 同一个本地仓解析（与老仓的 useMavenLocal 开关不同——
        // 本仓对家族制品没有第二个来源，没有"开关"可言）。将来有内部远程仓后替换此处即可。
        maven {
            name = "unilibsFamilyLocal"
            url = uri(effectiveMavenLocalRepo)
        }

        // 主仓库：绝大多数正式依赖都从这里解析。
        mavenCentral()

        // Spring 4.x / AI 等里程碑版本需要这个仓库。
        maven {
            name = "springMilestone"
            url = uri("https://repo.spring.io/milestone")
        }
    }
}

// -----------------------------------------------------------------------------
// allprojects：只做三件事——继承 group、继承 version、配置依赖仓库
// -----------------------------------------------------------------------------
allprojects {
    group = rootProject.group
    version = rootProject.version
    configureRepositories()
}

// -----------------------------------------------------------------------------
// subprojects：统一构建约定（与 unilibs-kotlin 根脚本一致）
// -----------------------------------------------------------------------------
subprojects {
    // ---- Maven 发布 + POM 元数据 ----
    plugins.withId("maven-publish") {
        extensions.configure<PublishingExtension> {
            publications {
                val component = if (plugins.hasPlugin("java-platform")) {
                    components.getByName("javaPlatform")
                } else {
                    components.getByName("java")
                }
                create("maven", MavenPublication::class.java) {
                    from(component)
                    pom {
                        name.set("Unilibs - ${project.name}")
                        description.set(project.description?.takeIf(String::isNotBlank) ?: "Unilibs Library Module")
                        url.set("https://github.com/zhenbeitech/unilibs-dsl-kotlin")
                        licenses {
                            license {
                                name.set("Apache License 2.0")
                                url.set("https://www.apache.org/licenses/LICENSE-2.0")
                            }
                        }
                        developers {
                            developer {
                                id.set("zhenbei")
                                name.set("Zhenbei Tech")
                                email.set("dev@zhenbei.tech")
                            }
                        }
                        scm {
                            connection.set("scm:git:git://github.com/zhenbeitech/unilibs-dsl-kotlin.git")
                            developerConnection.set("scm:git:ssh://github.com:zhenbeitech/unilibs-dsl-kotlin.git")
                            url.set("https://github.com/zhenbeitech/unilibs-dsl-kotlin")
                        }
                    }
                }
            }
        }
    }

    // ---- 库模块约定（java-library）----
    plugins.withId("java-library") {
        extensions.configure<org.gradle.api.plugins.JavaPluginExtension> {
            toolchain.languageVersion.set(JavaLanguageVersion.of(toolchainJavaVersion))
            withSourcesJar()
        }
        tasks.withType<JavaCompile>().configureEach {
            options.release.set(targetJavaVersion)
            options.compilerArgs.add("-parameters")
        }
        tasks.withType<AbstractArchiveTask>().configureEach {
            isPreserveFileTimestamps = false
            isReproducibleFileOrder = true
        }

        // 家族 BOM：原为 project(":unilibs-dependencies")；拆仓后改引已发布的家族 BOM。
        // 坐标不变（tech.zhenbei:unilibs-dependencies），版本对齐机制不变。
        // 冷启动源码直连时改用借用工程平台（settings 判定），无需发布件
        val bom = if (familyColdSource) {
            dependencies.platform(dependencies.project(":unilibs-dependencies"))
        } else {
            dependencies.platform(libs.unilibs.dependencies)
        }
        dependencies.add("implementation", bom)
        dependencies.add("annotationProcessor", bom)
        dependencies.add("compileOnly", bom)

        // 测试基线
        dependencies.add("testImplementation", "org.jetbrains.kotlin:kotlin-test-junit5")
        dependencies.add("testImplementation", "org.junit.jupiter:junit-jupiter")
        dependencies.add("testImplementation", "org.springframework.boot:spring-boot-starter-test")
        tasks.withType<Test>().configureEach { useJUnitPlatform() }
    }

    // ---- Kotlin 编译参数 ----
    plugins.withId("org.jetbrains.kotlin.jvm") {
        extensions.configure<KotlinJvmProjectExtension> {
            jvmToolchain(toolchainJavaVersion)
            compilerOptions {
                jvmTarget.set(JvmTarget.fromTarget(targetJavaVersion.toString()))
                jvmDefault.set(JvmDefaultMode.NO_COMPATIBILITY)
                freeCompilerArgs.addAll("-Xjsr305=strict", "-java-parameters")
            }
        }
    }

    // ---- Spring Boot starter 自动配置支持（仅 starter 模块）----
    plugins.withId("org.jetbrains.kotlin.plugin.spring") {
        dependencies.add("compileOnly", "org.springframework.boot:spring-boot-autoconfigure")
    }
}

// -----------------------------------------------------------------------------
// 家族冷启动源码直连接线（判定见 settings.gradle.kts 尾部）
// -----------------------------------------------------------------------------
// 模块坐标依赖（libs.unilibs.common）改写到借用工程；BOM 走上面 subprojects{}
// 的平台注入分支，不经过坐标解析。
if (familyColdSource) {
    allprojects {
        configurations.all {
            resolutionStrategy.dependencySubstitution {
                substitute(module("tech.zhenbei:unilibs-common")).using(project(":unilibs-common"))
            }
        }
    }
}

// -----------------------------------------------------------------------------
// 聚合发布任务（与 unilibs-kotlin 一致）：./gradlew publishAllToMavenLocal
// -----------------------------------------------------------------------------
tasks.register("publishAllToMavenLocal") {
    group = "publishing"
    dependsOn(subprojects.flatMap { it.tasks.withType<PublishToMavenLocal>().toList() })
}
