package com.bedrock.addonsmanager.data.model

import com.google.gson.*
import com.google.gson.annotations.JsonAdapter
import com.google.gson.annotations.SerializedName
import java.lang.reflect.Type

/**
 * Representation of Bedrock manifest.json
 */
data class PackManifest(
    @SerializedName("format_version")
    val formatVersion: Int = 2,

    @SerializedName("header")
    val header: Header? = null,

    @SerializedName("modules")
    val modules: List<Module>? = null,

    @SerializedName("dependencies")
    val dependencies: List<Dependency>? = null,

    @SerializedName("metadata")
    val metadata: Metadata? = null
) {
    val modulesSafe: List<Module>
        get() = modules.orEmpty()

    val dependenciesSafe: List<Dependency>
        get() = dependencies.orEmpty()

    data class Header(
        @SerializedName("name")
        val name: String? = "Unknown Pack",

        @SerializedName("description")
        val description: String? = null,

        @SerializedName("uuid")
        val uuid: String? = "",

        @SerializedName("version")
        @JsonAdapter(VersionListDeserializer::class)
        val version: List<Int>? = listOf(1, 0, 0),

        @SerializedName("min_engine_version")
        @JsonAdapter(VersionListDeserializer::class)
        val minEngineVersion: List<Int>? = null
    ) {
        val nameSafe: String
            get() = name ?: "Unknown Pack"

        val uuidSafe: String
            get() = uuid ?: ""

        val versionSafe: List<Int>
            get() = version?.takeIf { it.isNotEmpty() } ?: listOf(1, 0, 0)
    }

    data class Module(
        @SerializedName("type")
        val type: String? = "resources",

        @SerializedName("uuid")
        val uuid: String? = "",

        @SerializedName("version")
        @JsonAdapter(VersionListDeserializer::class)
        val version: List<Int>? = listOf(1, 0, 0)
    ) {
        val typeSafe: String
            get() = type.orEmpty()

        val uuidSafe: String
            get() = uuid.orEmpty()
    }

    data class Dependency(
        @SerializedName("uuid")
        val uuid: String? = null,

        @SerializedName("module_name")
        val moduleName: String? = null,

        @SerializedName("version")
        @JsonAdapter(VersionListDeserializer::class)
        val version: List<Int>? = null
    )

    data class Metadata(
        @SerializedName("authors")
        val authors: List<String>? = null,

        @SerializedName("license")
        val license: String? = null
    ) {
        val authorsSafe: List<String>
            get() = authors.orEmpty().filter { it.isNotBlank() }
    }

    companion object {
        /**
         * Gson instance configured to handle diverse Bedrock version declarations gracefully
         * (e.g., [1, 2, 0] or "1.2.0")
         */
        val gson: Gson = GsonBuilder()
            .registerTypeAdapter(
                object : com.google.gson.reflect.TypeToken<List<Int>>() {}.type,
                VersionListDeserializer()
            )
            .setPrettyPrinting()
            .create()
    }
}

/**
 * Deserializer that tolerates [1, 0, 0] as well as "1.0.0" or numbers
 */
class VersionListDeserializer : JsonDeserializer<List<Int>> {
    override fun deserialize(
        json: JsonElement?,
        typeOfT: Type?,
        context: JsonDeserializationContext?
    ): List<Int> {
        if (json == null || json.isJsonNull) return listOf(1, 0, 0)

        if (json.isJsonArray) {
            val list = mutableListOf<Int>()
            for (element in json.asJsonArray) {
                if (element.isJsonPrimitive) {
                    runCatching { element.asInt }.getOrNull()?.let { list.add(it) }
                }
            }
            return if (list.isNotEmpty()) list else listOf(1, 0, 0)
        }

        if (json.isJsonPrimitive && json.asJsonPrimitive.isString) {
            val str = json.asString
            val parts = str.split(".").mapNotNull { it.trim().toIntOrNull() }
            return if (parts.isNotEmpty()) parts else listOf(1, 0, 0)
        }

        return listOf(1, 0, 0)
    }
}
