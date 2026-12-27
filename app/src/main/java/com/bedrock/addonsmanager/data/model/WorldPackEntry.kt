package com.bedrock.addonsmanager.data.model

import androidx.compose.runtime.Immutable
import com.google.gson.annotations.JsonAdapter
import com.google.gson.annotations.SerializedName

/**
 * Representation of an entry inside world_resource_packs.json or world_behavior_packs.json
 */
@Immutable
data class WorldPackEntry(
    @SerializedName("pack_id")
    val packId: String = "",

    @SerializedName("version")
    @JsonAdapter(VersionListDeserializer::class)
    val version: List<Int>? = listOf(1, 0, 0),

    @SerializedName("subpack")
    val subpack: String? = null
) {
    val versionSafe: List<Int>
        get() = version?.takeIf { it.isNotEmpty() } ?: listOf(1, 0, 0)
}
