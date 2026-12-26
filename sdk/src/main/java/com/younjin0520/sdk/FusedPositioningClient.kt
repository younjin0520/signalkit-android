package com.younjin0520.sdk

import android.annotation.SuppressLint
import android.content.Context
import android.os.SystemClock
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.tasks.await
import kotlin.coroutines.cancellation.CancellationException

class FusedPositioningClient(
    context: Context,
    private val hasFineLocationPermission: () -> Boolean
) : PositioningClient {
    private val fusedClient = LocationServices.getFusedLocationProviderClient(
        context.applicationContext
    )

    private val requestExecutor = PositioningRequestExecutor()

    override suspend fun getCurrentLocation(): PositioningResult {
        return requestExecutor.execute {
            requestFusedLocation()
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun requestFusedLocation(): PositioningResult {
        val requestStartNanos = SystemClock.elapsedRealtimeNanos()

        if (!hasFineLocationPermission()) {
            return PositioningResult.Failure(
                PositioningError.PERMISSION_DENIED
            )
        }

        val request = CurrentLocationRequest.Builder()
            .setPriority(Priority.PRIORITY_HIGH_ACCURACY)   // 높은 정확도 우선
            .setMaxUpdateAgeMillis(0L)                      // 기존 위치를 사용하지 않고 새로 위치 산출
            .build()

        val cancellationTokenSource = CancellationTokenSource() // Google Play services의 비동기 작업을 취소하기 위한 객체

        return try {
            val location = fusedClient.getCurrentLocation(
                request,
                cancellationTokenSource.token
            ).await()
            location.toPositioningResult(requestStartNanos)
        } catch (e: CancellationException) {    // 코루틴 취소
            cancellationTokenSource.cancel()
            throw e
        } catch (e: SecurityException) {
            PositioningResult.Failure(
                PositioningError.PERMISSION_DENIED
            )
        } catch (e: ApiException) {
            PositioningResult.Failure(
                PositioningError.UNKNOWN
            )
        }
    }
}