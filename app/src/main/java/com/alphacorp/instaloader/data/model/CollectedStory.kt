package com.alphacorp.instaloader.data.model

data class CollectedStory(
    val mediaId: String,
    val username: String,
    val ownerId: String,
    val publishedAt: Long,
    val mediaType: String,
    val localPath: String,
    val sha256: String,
) {
    val key: String get() = "$ownerId:$mediaId"
}
