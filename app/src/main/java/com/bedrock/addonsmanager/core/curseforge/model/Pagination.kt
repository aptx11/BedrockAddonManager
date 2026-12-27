package com.bedrock.addonsmanager.core.curseforge.model

import com.google.gson.annotations.SerializedName

data class Pagination(
    @SerializedName("index") val index: Int = 0,
    @SerializedName("pageSize") val pageSize: Int = 20,
    @SerializedName("resultCount") val resultCount: Int = 0,
    @SerializedName("totalCount") val totalCount: Long = 0L
)