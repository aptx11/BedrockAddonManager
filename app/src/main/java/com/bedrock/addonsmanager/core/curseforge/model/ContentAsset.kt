package com.bedrock.addonsmanager.core.curseforge.model

import androidx.compose.runtime.Immutable
import com.google.gson.annotations.SerializedName

@Immutable
data class ContentAsset(
    @SerializedName("id") val id: Int,
    @SerializedName("modId") val modId: Int,
    @SerializedName("title") val title: String?,
    @SerializedName("description") val description: String?,
    @SerializedName("thumbnailUrl") val thumbnailUrl: String?,
    @SerializedName("url") val url: String?
)