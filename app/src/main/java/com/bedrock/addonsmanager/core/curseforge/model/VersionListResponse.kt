package com.bedrock.addonsmanager.core.curseforge.model

import com.google.gson.annotations.SerializedName

data class VersionListResponse(
    @SerializedName("data") val data: List<ContentGameVersion>? = null
) {
    val dataSafe: List<ContentGameVersion>
        get() = data.orEmpty()
}
