package com.bedrock.addonsmanager.core.curseforge.model

import com.google.gson.annotations.SerializedName

data class StringResponse(
    @SerializedName("data") val data: String?
)