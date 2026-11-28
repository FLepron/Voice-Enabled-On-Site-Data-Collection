package com.example.ui

import kotlinx.serialization.Serializable

@Serializable
sealed interface AppDestination {
    @Serializable
    data object VoiceQuote : AppDestination

    @Serializable
    data object SavedQuotes : AppDestination

    @Serializable
    data object OfflineEngines : AppDestination
}
