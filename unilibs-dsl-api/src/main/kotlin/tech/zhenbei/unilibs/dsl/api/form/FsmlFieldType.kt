package tech.zhenbei.unilibs.dsl.api.form

import tools.jackson.databind.JsonNode

/**
 * A versioned field semantic contract. Instances are immutable, application scoped, never global.
 * descriptor contains label, answerType, configSchema, scaffold, designerProperties and targets.
 * The framework enforces configSchema and the compiled answer Schema in addition to semantic hooks.
 * configLocation defaults to config; legacy builtins use element for v1 wire compatibility.
 * Hooks only add semantic constraints that JSON Schema cannot express.
 * UI implementations use the same type/version and conformance fixtures in each target runtime.
 */
interface FsmlFieldType {
    fun type(): String?

    fun version(): Int

    fun descriptor(): JsonNode?

    fun validateElement(element: JsonNode)

    fun compileAnswerSchema(element: JsonNode): JsonNode?

    fun validateAnswer(element: JsonNode, answer: JsonNode): List<String>
}
