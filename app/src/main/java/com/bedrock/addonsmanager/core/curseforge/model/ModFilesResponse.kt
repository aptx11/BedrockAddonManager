package com.bedrock.addonsmanager.core.curseforge.model

import com.google.gson.annotations.SerializedName

data class ModFilesResponse(
    @SerializedName("data") val data: List<ContentFile>? = null
) {
    val dataSafe: List<ContentFile>
        get() = data.orEmpty()
}