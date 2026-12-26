package com.younjin0520.sdk

import android.location.Location
import android.os.SystemClock
import java.util.concurrent.TimeUnit

internal fun Location?.toPositioningResult(
    requestStartNanos: Long
): PositioningResult {
    val nowNanos = SystemClock.elapsedRealtimeNanos()   // 스마트폰이 부팅된 이후부터 현재까지 경과한 시간을 나노초 단위로 반환

    return if (this != null) {
        PositioningResult.Success(
            latitude = latitude,
            longitude = longitude,
            accuracyMeters = accuracy,
            timestampMillis = time,
            requestDurationMillis = TimeUnit.NANOSECONDS.toMillis(
                nowNanos - requestStartNanos
            ),
            locationAgeMillis = TimeUnit.NANOSECONDS.toMillis(
                nowNanos - elapsedRealtimeNanos     // 현재 시각 - 위치가 생성된 시점의 시각
            ).coerceAtLeast(0L)
        )
    } else {
        PositioningResult.Failure(
            PositioningError.LOCATION_UNAVAILABLE
        )
    }
}