package com.bedrock.addonsmanager.core.curseforge.model

import androidx.compose.runtime.Immutable
import com.google.gson.annotations.SerializedName

@Immutable
data class ContentCategory(
    @SerializedName("id") val id: Int,
    @SerializedName("name") val name: String?,
    @SerializedName("url") val url: String?,
    @SerializedName("classId") val classId: Int,
    @SerializedName("parentCategoryId") val parentCategoryId: Int
)