package com.younjin0520.sdk

import android.annotation.SuppressLint
import android.location.LocationManager
import androidx.core.location.GnssStatusCompat
import androidx.core.location.LocationManagerCompat
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.util.concurrent.Executor

class AndroidGnssStatusCollector(
    private val locationManager: LocationManager,
    private val hasFineLocationPermission: () -> Boolean,
    private val executor: Executor
) : GnssStatusCollector {
    @SuppressLint("MissingPermission")
    override fun observe(): Flow<GnssSnapshot> = callbackFlow {
        if (!hasFineLocationPermission()) {
            close(SecurityException("위치 권한이 필요합니다."))
            return@callbackFlow
        }

        // Android가 GNSS 상태 변화를 알려줄 때 호출할 콜백 객체
        val callback = object : GnssStatusCompat.Callback() {
            override fun onSatelliteStatusChanged(status: GnssStatusCompat) {
                val observedCount = status.satelliteCount   // 관측 위성 수
                val usedCount = (0 until observedCount).count {    // 사용 위성 수
                    status.usedInFix(it)
                }

                val snapshot = GnssSnapshot(observedCount, usedCount)
                trySend(snapshot)   // 결과 전달 (여러 번)
            }
        }

        // 콜백을 Android 시스템에 등록
        val registered = LocationManagerCompat.registerGnssStatusCallback(
            locationManager,
            executor,
            callback
        )

        if (!registered) {
            close(IllegalStateException("GNSS 콜백 등록 실패"))
            return@callbackFlow
        }

        // Flow 수집이 취소되거나 채널이 종료될 때 종료 처리
        awaitClose {
            LocationManagerCompat.unregisterGnssStatusCallback(
                locationManager,
                callback
            )
        }
    }
}