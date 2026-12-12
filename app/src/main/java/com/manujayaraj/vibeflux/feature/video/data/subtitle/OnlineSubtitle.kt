package com.manujayaraj.vibeflux.feature.video.data.subtitle

data class OnlineSubtitle(
    val id: String,
    val title: String,
    val language: String,
    val langCode: String,
    val downloadUrl: String,
    val provider: String,
    val hearingImpaired: Boolean = false,
    val downloadCount: Int? = null,
    val format: String = "srt"
)
