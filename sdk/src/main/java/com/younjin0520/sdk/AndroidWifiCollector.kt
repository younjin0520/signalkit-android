package com.younjin0520.sdk

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.wifi.WifiManager
import android.os.SystemClock
import androidx.core.content.ContextCompat
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.util.concurrent.TimeUnit

class AndroidWifiCollector(
    context: Context,
    private val hasFineLocationPermission: () -> Boolean
) : WifiCollector {

    private val appContext = context.applicationContext

    private val wifiManager =
        appContext.getSystemService(WifiManager::class.java)

    @SuppressLint("MissingPermission")
    override fun observe(): Flow<WifiSnapshot> = callbackFlow {

        val manager = wifiManager

        if (manager == null) {
            close(UnsupportedOperationException("Wi-Fi 미지원"))
            return@callbackFlow
        }

        if (!hasFineLocationPermission()) {
            close(SecurityException("위치 권한이 필요합니다."))
            return@callbackFlow
        }

        fun emitSnapshot(scanStatus: WifiScanStatus) {
            try {
                val results = manager.scanResults
                val nowMillis = SystemClock.elapsedRealtime()

                val accessPoints = results.map { result ->
                    val lastSeenMillis =
                        TimeUnit.MICROSECONDS.toMillis(result.timestamp)

                    WifiAccessPoint(
                        rssiDbm = result.level,
                        frequencyMhz = result.frequency,
                        ageMillis = (nowMillis - lastSeenMillis).coerceAtLeast(0L)
                    )
                }

                trySend(
                    WifiSnapshot(
                        accessPoints = accessPoints,
                        scanStatus = scanStatus
                    )
                )
            } catch (e: SecurityException) {
                close(e)
            }
        }

        val receiver = object : BroadcastReceiver() {

            override fun onReceive(
                context: Context,
                intent: Intent
            ) {
                if (intent.action != WifiManager.SCAN_RESULTS_AVAILABLE_ACTION) {
                    return
                }

                val scanStatus = when {
                    !intent.hasExtra(WifiManager.EXTRA_RESULTS_UPDATED) ->
                        WifiScanStatus.UNKNOWN

                    intent.getBooleanExtra(
                        WifiManager.EXTRA_RESULTS_UPDATED,
                        false
                    ) -> WifiScanStatus.UPDATED

                    else -> WifiScanStatus.UPDATE_FAILED
                }

                emitSnapshot(scanStatus)     // 새 스캔이 오면 전달
            }
        }

        ContextCompat.registerReceiver(
            appContext,
            receiver,
            IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        emitSnapshot(WifiScanStatus.INITIAL) // 기존 스캔 결과 먼저 전달

        awaitClose {
            appContext.unregisterReceiver(receiver)
        }
    }
}
