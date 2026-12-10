package com.alphacorp.instaloader.data.model

data class StoryCollectionResult(
    val stories: List<CollectedStory>,
    val errors: List<String>,
)
