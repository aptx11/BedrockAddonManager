package com.bedrock.addonsmanager.core.curseforge.model

import com.google.gson.annotations.SerializedName

data class ContentCategory(
    @SerializedName("id") val id: Int,
    @SerializedName("name") val name: String?,
    @SerializedName("url") val url: String?,
    @SerializedName("classId") val classId: Int,
    @SerializedName("parentCategoryId") val parentCategoryId: Int
)