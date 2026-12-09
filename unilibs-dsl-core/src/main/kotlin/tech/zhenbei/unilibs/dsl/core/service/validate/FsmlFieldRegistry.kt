package tech.zhenbei.unilibs.dsl.core.service.validate

import tech.zhenbei.unilibs.dsl.api.form.FsmlFieldType
import tech.zhenbei.unilibs.dsl.api.support.DslExceptions

import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper

import java.util.Collections
import java.util.LinkedHashMap
import java.util.Objects
import java.util.TreeSet

/**
 * Closed registry: unknown type/version and duplicate registrations are always errors.
 */
class FsmlFieldRegistry(extensions: Collection<FsmlFieldType>) {

    val fields: Map<String, FsmlFieldType>

    init {
        val types = LinkedHashMap<String, FsmlFieldType>()
        for (type in TreeSet(BUILTINS)) types["$type@1"] = builtin(type)
        for (field in extensions) {
            Objects.requireNonNull(field)
            if (field.type() == null || !TYPE_VERSION.matches(field.type()!!) || field.version() < 1
            ) throw IllegalArgumentException("Invalid/reserved FSML field: " + field.type())
            val descriptor = Objects.requireNonNull<FsmlFieldType>(field).descriptor()?.deepCopy()
                ?: throw IllegalArgumentException("Missing FSML descriptor: " + field.type())
            if (!descriptor.isObject || !descriptor.path("configSchema").isObject
                    || descriptor.path("label").asText("").isBlank()
                    || !setOf("string", "number", "integer", "boolean", "array", "object").contains(descriptor.path("answerType").asText())
                    || !descriptor.path("scaffold").isObject || !descriptor.path("designerProperties").isArray
                    || !descriptor.path("targets").isArray || descriptor.path("targets").isEmpty)
                throw IllegalArgumentException("Incomplete FSML descriptor: " + field.type())
            FsmlJsonSchema.check(descriptor.path("configSchema"))
            if (types.putIfAbsent(field.type() + "@" + field.version(), frozen(field, descriptor)) != null)
                throw IllegalArgumentException("Duplicate FSML field: " + field.type())
        }
        fields = Collections.unmodifiableMap(types)
    }

    fun require(element: JsonNode): FsmlFieldType {
        val versionNode = element.path("fieldVersion")
        val version = if (versionNode.isMissingNode) 1 else versionNode.asInt(-1)
        if (!versionNode.isMissingNode && ((!versionNode.isNumber || versionNode.asDouble() != version.toDouble()) || version < 1))
            throw DslExceptions.badRequest("fieldVersion 须为正整数")
        val key = element.path("type").asText() + "@" + version
        val field = fields[key]
            ?: throw DslExceptions.badRequest("不支持的 FSML 字段: $key")
        return field
    }

    fun compileAnswerProperty(element: JsonNode): JsonNode {
        val field = require(element)
        validateElement(element)
        val schema = field.compileAnswerSchema(element)
        if (schema == null || !schema.isObject
                || field.descriptor()!!.path("answerType").asText() != schema.path("type").asText())
            throw DslExceptions.badRequest("字段答案 Schema 与 answerType 不一致: " + field.type())
        FsmlJsonSchema.check(schema)
        return schema.deepCopy()
    }

    fun validateElement(element: JsonNode) {
        val field = require(element)
        field.validateElement(element)
        val config = if ("element" == field.descriptor()!!.path("configLocation").asText())
                element
                else if (element.path("config").isMissingNode) JSON.createObjectNode()
                else element.path("config")
        val issues = FsmlJsonSchema.validate(field.descriptor()!!.path("configSchema"), config)
        if (issues.isNotEmpty()) throw DslExceptions.badRequest("config: " + issues.joinToString("; "))
    }

    fun validateAnswer(element: JsonNode, answer: JsonNode): List<String> {
        val schema = compileAnswerProperty(element)
        val semantic = require(element).validateAnswer(element, answer)
        val structural = FsmlJsonSchema.validate(schema, answer)
        return if (semantic.isEmpty()) structural else semantic
    }

    fun definitions(): Collection<FsmlFieldType> {
        return fields.values
    }

    companion object {
        private val JSON: JsonMapper = JsonMapper.builder().build()
        private val TYPE_VERSION = Regex("^[a-z][a-z0-9-]{0,62}$")

        @JvmField
        val BUILTINS: Set<String> = setOf("input", "textarea", "number", "single-choice",
                "multi-choice", "dropdown", "date", "rating", "file-upload", "matrix", "image-choice")

        @JvmField
        val DEFAULT: FsmlFieldRegistry = FsmlFieldRegistry(emptyList())

        private fun frozen(field: FsmlFieldType, descriptor: JsonNode): FsmlFieldType {
            val type = field.type()
            val version = field.version()
            return object : FsmlFieldType {
                override fun type(): String? {
                    return type
                }

                override fun version(): Int {
                    return version
                }

                override fun descriptor(): JsonNode {
                    return descriptor.deepCopy()
                }

                override fun validateElement(element: JsonNode) {
                    field.validateElement(element)
                }

                override fun compileAnswerSchema(element: JsonNode): JsonNode? {
                    return field.compileAnswerSchema(element)
                }

                override fun validateAnswer(element: JsonNode, answer: JsonNode): List<String> {
                    return field.validateAnswer(element, answer)
                }
            }
        }

        private fun builtinDescriptor(code: String): JsonNode {
            FsmlFieldRegistry::class.java.getResourceAsStream("/fsml/builtin-fields.json").use { stream ->
                for (definition in JSON.readTree(stream!!)) {
                    if (code == definition.path("type").asText()) return definition.deepCopy()
                }
                throw IllegalArgumentException(code)
            }
        }

        private fun builtin(code: String): FsmlFieldType {
            return object : FsmlFieldType {
                override fun type(): String {
                    return code
                }

                override fun version(): Int {
                    return 1
                }

                override fun descriptor(): JsonNode {
                    return builtinDescriptor(code)
                }

                override fun validateElement(element: JsonNode) {
                    DslFormJsonValidator.validateBuiltinElement(element)
                }

                override fun compileAnswerSchema(element: JsonNode): JsonNode {
                    return FormAnswerSchemaCompiler.builtinProperty(element)
                }

                override fun validateAnswer(element: JsonNode, answer: JsonNode): List<String> {
                    val issues = ArrayList<String>()
                    FormSubmissionValidator.checkBuiltinValue(element, answer, element.path("required").asBoolean(), issues)
                    return issues
                }
            }
        }
    }
}
