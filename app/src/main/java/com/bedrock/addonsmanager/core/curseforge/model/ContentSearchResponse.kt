package com.bedrock.addonsmanager.core.curseforge.model

import com.google.gson.annotations.SerializedName

data class ContentSearchResponse(
    @SerializedName("data") val data: List<Content>? = null,
    @SerializedName("pagination") val pagination: Pagination? = null
) {
    val dataSafe: List<Content>
        get() = data.orEmpty()
}

data class ModResponse(
    @SerializedName("data") val data: Content? = null
)
