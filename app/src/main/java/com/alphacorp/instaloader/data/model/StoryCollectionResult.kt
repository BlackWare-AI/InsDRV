package com.alphacorp.instaloader.data.model

data class StoryCollectionResult(
    val stories: List<CollectedStory>,
    val errors: List<String>,
    val resolvedAccountIds: Map<String, String> = emptyMap(),
    val rateLimited: Boolean = false,
)
