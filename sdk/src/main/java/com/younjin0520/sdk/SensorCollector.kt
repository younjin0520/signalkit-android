package com.younjin0520.sdk

import kotlinx.coroutines.flow.Flow

interface SensorCollector {
    fun observe(type: SensorType): Flow<SensorSnapshot>
}