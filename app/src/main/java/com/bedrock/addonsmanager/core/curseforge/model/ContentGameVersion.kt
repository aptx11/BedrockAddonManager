package com.bedrock.addonsmanager.core.curseforge.model

import com.google.gson.annotations.SerializedName

data class ContentGameVersion(
    @SerializedName("id") val id: Int,
    @SerializedName("versions") val versions: List<String>? = null
)