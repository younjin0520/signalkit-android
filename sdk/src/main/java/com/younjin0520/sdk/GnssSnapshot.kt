package com.younjin0520.sdk

/**
 * 특정 시점의 위성 상태를 담는 객체
 */
data class GnssSnapshot(
    val observedSatelliteCount: Int,
    val usedSatelliteCount: Int
)