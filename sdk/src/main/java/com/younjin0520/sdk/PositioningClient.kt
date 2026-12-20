package com.younjin0520.sdk

interface PositioningClient {
    suspend fun getCurrentLocation(): PositioningResult
}