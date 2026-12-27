package com.bedrock.addonsmanager.core.curseforge.model

import androidx.compose.runtime.Stable
import com.google.gson.annotations.SerializedName

@Stable
data class ContentScreenshot(
    @SerializedName("id") val id: Int,
    @SerializedName("title") val title: String?,
    @SerializedName("thumbnailUrl") val thumbnailUrl: String?,
    @SerializedName("url") val url: String?,
    @SerializedName("imageUrl") val imageUrl: String?
) {
    // Transient: populated by the detail screen when a YouTube iframe is
    // extracted from the project description.
    @Transient
    var youtubeId: String? = null

    val isVideo: Boolean
        get() = youtubeId != null

    fun fullUrl(): String? = url ?: imageUrl ?: thumbnailUrl

    companion object {
        fun video(youtubeId: String, title: String?): ContentScreenshot {
            return ContentScreenshot(
                id = 0,
                title = title,
                thumbnailUrl = "https://img.youtube.com/vi/$youtubeId/hqdefault.jpg",
                url = null,
                imageUrl = null
            ).apply { this.youtubeId = youtubeId }
        }
    }
}