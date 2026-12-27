package com.bedrock.addonsmanager.core.curseforge.model

import androidx.compose.runtime.Immutable
import com.google.gson.annotations.SerializedName

@Immutable
data class ContentLinks(
    @SerializedName("websiteUrl") val websiteUrl: String?
)