package com.younjin0520.sdk

sealed interface PositioningResult {
    data class Success(
        val latitude: Double,
        val longitude: Double,
        val accuracyMeters: Float,
        val timestampMillis: Long,
        val requestDurationMillis: Long,    // 요청 소요 시간
        val locationAgeMillis: Long         // 위치 데이터 나이
    ) : PositioningResult

    data class Failure(
        val error: PositioningError,
        val requestDurationMillis: Long? = null
    ) : PositioningResult
}

enum class PositioningError {
    PERMISSION_DENIED,      // 권한 부족
    PROVIDER_DISABLED,      // 위치 제공자 비활성화
    TIMEOUT,                // 제한 시간 초과
    UNSUPPORTED,            // 기능 미지원
    ALREADY_IN_PROGRESS,    // 이미 위치 요청 진행중
    LOCATION_UNAVAILABLE,   // 위치 획득 불가
    UNKNOWN                 // 기타 오류
}