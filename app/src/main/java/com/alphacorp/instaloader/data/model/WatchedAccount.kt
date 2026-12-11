package com.alphacorp.instaloader.data.model

data class WatchedAccount(
    val username: String,
    val enabled: Boolean = true,
    val userId: String? = null,
    val fullName: String? = null,
    val profilePictureUrl: String? = null,
    val isPrivate: Boolean? = null,
    val lastScanAt: Long? = null,
    val lastSuccessAt: Long? = null,
    val storyCount: Int = 0,
    val lastError: String? = null,
)
