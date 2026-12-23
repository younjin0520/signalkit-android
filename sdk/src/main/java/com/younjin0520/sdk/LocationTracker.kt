package com.younjin0520.sdk


import kotlinx.coroutines.flow.Flow

interface LocationTracker {

    fun observeLocations(): Flow<PositioningResult>

}