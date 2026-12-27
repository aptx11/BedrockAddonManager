package com.bedrock.addonsmanager.core.curseforge.model

import com.google.gson.annotations.SerializedName

data class CategoryListResponse(
    @SerializedName("data") val data: List<ContentCategory>? = null
) {
    val dataSafe: List<ContentCategory>
        get() = data.orEmpty()
}