package com.younjin0520.sdk

import android.annotation.SuppressLint
import android.location.LocationManager
import android.os.CancellationSignal
import android.os.SystemClock
import androidx.core.location.LocationManagerCompat
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.Executor
import kotlin.coroutines.resume

class GpsPositioningClient(
    private val locationManager: LocationManager,
    private val hasFineLocationPermission: () -> Boolean,
    private val executor: Executor
) : PositioningClient {

    private val requestExecutor = PositioningRequestExecutor()

    override suspend fun getCurrentLocation(): PositioningResult {
        return requestExecutor.execute {
            requestGpsLocation()
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun requestGpsLocation(): PositioningResult {
        val requestStartNanos = SystemClock.elapsedRealtimeNanos()

        // 위치 권한이 있는지 확인
        if (!hasFineLocationPermission()) {
            return PositioningResult.Failure(
                PositioningError.PERMISSION_DENIED
            )
        }

        // 단말에서 GPS 제공자를 지원하는지 확인
        if (!LocationManagerCompat.hasProvider(
                locationManager,
                LocationManager.GPS_PROVIDER
            )
        ) {
            return PositioningResult.Failure(
                PositioningError.UNSUPPORTED
            )
        }

        // GPS 제공자가 활성화 되어있는지 확인
        if (!locationManager.isProviderEnabled(
                LocationManager.GPS_PROVIDER
            )
        ) {
            return PositioningResult.Failure(
                PositioningError.PROVIDER_DISABLED
            )
        }

        // 위치 요청 구현
        return suspendCancellableCoroutine { continuation ->
            // Android Framework에서 제공하는 취소 신호 객체
            val cancellationSignal = CancellationSignal()

            // 사용자가 취소 버튼 클릭하면 호출됨, GPS 위치 요청 취소
            continuation.invokeOnCancellation {
                cancellationSignal.cancel()
            }

            try {
                LocationManagerCompat.getCurrentLocation(
                    locationManager,
                    LocationManager.GPS_PROVIDER,
                    cancellationSignal,
                    executor
                ) { location ->
                    if (!continuation.isActive) {
                        return@getCurrentLocation
                    }
                    continuation.resume(location.toPositioningResult(requestStartNanos))
                }
            } catch (e: SecurityException) {
                continuation.resume(
                    PositioningResult.Failure(
                        PositioningError.PERMISSION_DENIED
                    )
                )
            }
        }
    }
}