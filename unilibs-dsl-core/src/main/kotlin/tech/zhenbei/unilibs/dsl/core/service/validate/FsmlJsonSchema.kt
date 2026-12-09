package tech.zhenbei.unilibs.dsl.core.service.validate

import com.networknt.schema.SchemaLocation
import com.networknt.schema.SchemaRegistry
import com.networknt.schema.SpecificationVersion

import tools.jackson.databind.JsonNode

/**
 * Shared Draft 2020-12 executor. Plugins supply schemas, never their enforcement.
 */
object FsmlJsonSchema {
    private val REGISTRY: SchemaRegistry = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)

    @JvmStatic
    fun validate(schema: JsonNode, value: JsonNode): List<String> {
        rejectRemoteReferences(schema)
        return REGISTRY.getSchema(SchemaLocation.DOCUMENT, schema).validate(value).stream()
                .map { obj: Any -> obj.toString() }.sorted().toList()
    }

    @JvmStatic
    fun check(schema: JsonNode) {
        rejectRemoteReferences(schema)
        REGISTRY.getSchema(SchemaLocation.DOCUMENT, schema).initializeValidators()
    }

    private fun rejectRemoteReferences(schema: JsonNode) {
        if (schema.isObject) {
            for (ref in listOf("\$ref", "\$dynamicRef")) {
                if (schema.has(ref) && !schema.path(ref).asText().startsWith("#"))
                    throw IllegalArgumentException("FSML Schema references must be local: $ref")
            }
        }
        if (schema.isContainer) schema.forEach(FsmlJsonSchema::rejectRemoteReferences)
    }
}
