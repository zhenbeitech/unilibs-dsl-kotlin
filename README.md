# unilibs-dsl-kotlin

> Part of the [unilibs](https://github.com/zhenbeitech) family.

Form DSL engine for the JVM — a schema-driven low-code form engine (FSML) shipped as
three Gradle modules: a pure contract/API standard, a zero-Spring engine core, and a
Spring Boot starter that wires the engine's ports.

FSML (Form Schema Markup Language) documents are JSON documents validated against a
JSON Schema (Draft 2020-12). The engine owns the full document lifecycle: layered
validation, versioning (drafts, versions, rollback), templates, patches (including
AI-assisted patching via a host-provided service port), submission with compiled
answer schemas, and submission statistics/CSV export. It persists nothing itself —
storage is delegated to host-implemented ports, and an in-memory implementation is
provided for tests and demos.

## Modules

| Module | Artifact | Description |
|---|---|---|
| `unilibs-dsl-api` | `tech.zhenbei:unilibs-dsl-api` | Contract standard: enums, Req/Resp records, service interfaces, events, host ports (version / cache / event / tenant / context), engine SPI such as `FsmlFieldType` |
| `unilibs-dsl-core` | `tech.zhenbei:unilibs-dsl-core` | Engine core: layered validation, JSON Schema enforcement, versioning, migration, default service orchestration, repository ports with in-memory implementations. Pure Kotlin; the only Spring touchpoint is a compile-only `@Transactional` annotation whose semantics come from the host |
| `unilibs-dsl-spring-boot-starter` | `tech.zhenbei:unilibs-dsl-spring-boot-starter` | Spring Boot auto-configuration: wires service beans, degradable port defaults (events to the Spring event bus, cache to a no-op), and the `unilibs.dsl.enabled` switch. Tenant/context ports are intentionally left to the host |

## Getting the artifacts

Published to Maven Central under group `tech.zhenbei` (check the
[releases](https://github.com/zhenbeitech/unilibs-dsl-kotlin/releases) for the latest version):

```kotlin
// Gradle (Kotlin DSL)
dependencies {
    implementation("tech.zhenbei:unilibs-dsl-api:5.4.0")
    implementation("tech.zhenbei:unilibs-dsl-core:5.4.0")
    implementation("tech.zhenbei:unilibs-dsl-spring-boot-starter:5.4.0")
}
```

```xml
<!-- Maven -->
<dependency>
    <groupId>tech.zhenbei</groupId>
    <artifactId>unilibs-dsl-core</artifactId>
    <version>5.4.0</version>
</dependency>
```

## Building from source

Requirements: JDK 21+ on the PATH (compiled with a JDK 25 toolchain, bytecode target 21),
Gradle is provisioned via the wrapper (9.9.2). Kotlin 2.4.10, Spring Boot 4.2.0.

```bash
./gradlew build                  # compile + test, all modules
./gradlew test                   # tests only
./gradlew publishAllToMavenLocal # publish all modules to the local Maven repository
```

The version catalog is resolved from a published `tech.zhenbei:unilibs-version-catalog`
artifact in the local Maven repository when available; otherwise it falls back to the
family monorepo checkout (see `settings.gradle.kts`). To customize the local Maven
repository location, set `maven.repo.local` in `gradle.properties` or the
`MAVEN_USER_HOME` environment variable.

## Relation to unilibs-kotlin

This repository was extracted from the [unilibs-kotlin](https://github.com/zhenbeitech/unilibs-kotlin)
family monorepo as an independently versioned repository; artifacts keep the original
`tech.zhenbei` Maven coordinates.

## License

[Apache License 2.0](LICENSE)
