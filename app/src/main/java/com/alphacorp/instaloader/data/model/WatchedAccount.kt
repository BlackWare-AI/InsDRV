package com.alphacorp.instaloader.data.model

data class WatchedAccount(
    val username: String,
    val enabled: Boolean = true,
    val userId: String? = null,
)
