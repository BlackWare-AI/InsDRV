package com.alphacorp.instaloader.data.model

data class FolloweeFetchResult(
    val accounts: List<WatchedAccount>,
    val truncated: Boolean,
)
