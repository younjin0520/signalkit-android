package com.younjin0520.sdk

import android.annotation.SuppressLint
import android.content.Context
import android.os.Looper
import android.os.SystemClock
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

class FusedLocationTracker(
    context: Context,
    private val hasFineLocationPermission: () -> Boolean
) : LocationTracker {
    private val fusedClient =
        LocationServices.getFusedLocationProviderClient(context.applicationContext)

    @SuppressLint("MissingPermission")
    override fun observeLocations(): Flow<PositioningResult> {
        return callbackFlow {
            if (!hasFineLocationPermission()) {
                trySend(
                    PositioningResult.Failure(
                        PositioningError.PERMISSION_DENIED
                    )
                )
                close()
                return@callbackFlow
            }

            val requestStartNanos =
                SystemClock.elapsedRealtimeNanos()

            // 위치 수집 조건 설정
            val request = LocationRequest.Builder(
                Priority.PRIORITY_HIGH_ACCURACY,
                5000L
            )
                .setMinUpdateIntervalMillis(2000L)
                .setMaxUpdateAgeMillis(0L)          //	최초 업데이트에서 과거 캐시 위치 제외
                .build()

            val callback = object : LocationCallback() {
                /**
                 * 위치가 변경될때마다 Google Play services가 호출해주는 함수
                 */
                override fun onLocationResult(result: LocationResult) {
                    // 위치 결과 수신
                    result.locations.forEach { location ->
                        trySend(
                            location.toPositioningResult(
                                requestStartNanos   // 수집 시작 후 누적 경과 시간
                            )
                        )
                    }
                }
            }

            try {
                fusedClient.requestLocationUpdates(
                    request,
                    callback,
                    Looper.getMainLooper()
                ).addOnFailureListener { error ->
                    val reason = if (error is SecurityException) {
                        PositioningError.PERMISSION_DENIED
                    } else {
                        PositioningError.UNKNOWN
                    }

                    trySend(PositioningResult.Failure(reason))
                    close()
                }
            } catch (e: SecurityException) {
                trySend(
                    PositioningResult.Failure(
                        PositioningError.PERMISSION_DENIED
                    )
                )
                close()
            }

            awaitClose {
                fusedClient.removeLocationUpdates(callback)
            }
        }
    }
}