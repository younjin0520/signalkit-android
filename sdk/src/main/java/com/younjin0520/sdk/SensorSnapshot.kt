package com.younjin0520.sdk

data class SensorSnapshot(
    val type: SensorType,
    val x: Float,
    val y: Float,
    val z: Float,
    val timestampNanos: Long        // 센서 이벤트 발생 시점
)

enum class SensorType {
    ACCELEROMETER,
    GYROSCOPE
}