package com.younjin0520.signalkit

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.younjin0520.sdk.FusedLocationTracker
import com.younjin0520.sdk.LocationTracker
import com.younjin0520.sdk.PositioningResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

class LocationForegroundService : Service() {
    companion object {
        private const val TAG = "LocationFGS"
        private const val CHANNEL_ID = "location_tracking"  // 알림 채널 식별자
        private const val NOTIFICATION_ID = 1001            // 개별 알림 식별자
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var trackingJob: Job? = null    // 위치 수집 중복 실행 방지
    private lateinit var locationTracker: LocationTracker

    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.DEBUG) Log.d(TAG, "서비스 생성")
        createNotificationChannel()

        locationTracker = FusedLocationTracker(
            context = this,
            hasFineLocationPermission = {
                ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.ACCESS_FINE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED
            }
        )
    }

    /**
     * Android 시스템이 메모리 부족 등의 이유로 서비스를 종료했을 때 어떻게 처리할지 결정하는 반환값
     *
     * START_STICKY	시스템이 서비스를 다시 생성하도록 시도
     * START_NOT_STICKY	대기 중인 시작 요청이 없다면 자동 재시작하지 않음
     * START_REDELIVER_INTENT	서비스를 재시작하고 마지막 Intent를 다시 전달
     */
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (BuildConfig.DEBUG) Log.d(TAG, "서비스 시작 요청: $startId")

        // 	알림을 등록하며 FGS로 전환
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            createNotification(),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
        )

        startLocationTracking()

        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? {
        return null
    }

    override fun onDestroy() {
        if (BuildConfig.DEBUG) Log.d(TAG, "서비스 종료")
        serviceScope.cancel()
        super.onDestroy()
    }

    /**
     * 알림 채널 생성
     * IMPORTANCE_HIGH	소리 및 헤드업 알림
     * IMPORTANCE_DEFAULT	소리 발생
     * IMPORTANCE_LOW	소리 없이 알림 표시
     * IMPORTANCE_MIN	최소 수준의 알림 표시
     */
    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "위치 수집",
            NotificationManager.IMPORTANCE_LOW  // 소리 없이 알림 표시
        ).apply {
            description = "SignalKit 위치 수집 상태 알림"
        }

        val manager = getSystemService(
            NotificationManager::class.java
        )

        manager.createNotificationChannel(channel)
    }

    private fun createNotification(): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("SignalKit")
            .setContentText("위치 서비스 실행 중")
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setOngoing(true)   // 진행 중인 작업임을 표시
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun startLocationTracking() {
        // 중복 수집 방지
        if (trackingJob?.isActive == true) return

        trackingJob = serviceScope.launch {
            locationTracker.observeLocations()
                .catch { error ->
                    if (BuildConfig.DEBUG) Log.e(TAG, "위치 수집 오류", error)
                    stopSelf()
                }
                .collect { result ->
                    when (result) {
                        is PositioningResult.Success -> {
                            if (BuildConfig.DEBUG) Log.d(
                                TAG,
                                "위치 수집 성공: " +
                                        "정확도=${result.accuracyMeters}m, " +
                                        "경과시간=${result.requestDurationMillis}ms, " +
                                        "데이터 나이=${result.locationAgeMillis}ms"
                            )
                        }
                        is PositioningResult.Failure -> {
                            if (BuildConfig.DEBUG) Log.e(TAG, "위치 수집 실패: $result")
                            stopSelf()  // 서비스가 자기 자신에게 종료를 요청하는 함수
                        }
                    }
                }
        }
    }
}