package com.heksas.skonis.cloud

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Refresh failed image requests when a background photo download completes. */
internal object PhotoCacheUpdates {
    private val mutableVersion = MutableStateFlow(0L)
    val version = mutableVersion.asStateFlow()
    fun changed() { mutableVersion.update { it + 1 } }
}
