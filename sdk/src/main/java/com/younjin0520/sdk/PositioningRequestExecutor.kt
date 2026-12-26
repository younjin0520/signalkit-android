package com.younjin0520.sdk

import android.os.SystemClock
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

internal class PositioningRequestExecutor(
    private val timeoutMillis: Long = 10_000L,   // timeout 10초
    private val nowNanos: () -> Long = {
        SystemClock.elapsedRealtimeNanos()
    }
) {
    private val isRequesting = AtomicBoolean(false)

    init {
        require(timeoutMillis > 0) {
            "timeoutMillis는 0보다 커야 합니다."
        }
    }

    suspend fun execute(
        block: suspend () -> PositioningResult
    ) : PositioningResult {

        val startNanos = nowNanos()

        // 이미 요청이 진행중이라면 새로운 요청 거부
        if (!isRequesting.compareAndSet(false, true)) {
            return PositioningResult.Failure(
                error = PositioningError.ALREADY_IN_PROGRESS,
                requestDurationMillis = elapsedMillis(startNanos)
            )
        }

        return try {
            // 시간 초과 시 null 반환
            val result = withTimeoutOrNull(timeoutMillis) {
                block()
            } ?: PositioningResult.Failure(
                PositioningError.TIMEOUT
            )

            when (result) {
                is PositioningResult.Success -> result
                is PositioningResult.Failure -> {
                    result.copy(
                        requestDurationMillis = elapsedMillis(startNanos)
                    )
                }
            }
        } finally {
            // 성공, 실패, 취소 여부와 관계없이 요청 상태 초기화
            isRequesting.set(false)
        }
    }

    private fun elapsedMillis(startNanos: Long): Long {
        return TimeUnit.NANOSECONDS.toMillis(
            nowNanos() - startNanos
        )
    }
}