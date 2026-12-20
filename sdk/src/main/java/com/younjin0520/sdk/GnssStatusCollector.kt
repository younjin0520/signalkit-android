package com.younjin0520.sdk

import kotlinx.coroutines.flow.Flow

interface GnssStatusCollector {
    fun observe(): Flow<GnssSnapshot>
}