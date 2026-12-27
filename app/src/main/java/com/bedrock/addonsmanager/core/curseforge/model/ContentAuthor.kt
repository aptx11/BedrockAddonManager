package com.bedrock.addonsmanager.core.curseforge.model

import com.google.gson.annotations.SerializedName

data class ContentAuthor(
    @SerializedName("id") val id: Int,
    @SerializedName("name") val name: String?,
    @SerializedName("url") val url: String?
)