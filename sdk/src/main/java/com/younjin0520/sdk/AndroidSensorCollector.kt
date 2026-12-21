package com.younjin0520.sdk

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate

class AndroidSensorCollector(
    context: Context
) : SensorCollector {

    // 하드웨어 센서 정보
    private val sensorManager =
        context.applicationContext
        .getSystemService(SensorManager::class.java)

    override fun observe(type: SensorType): Flow<SensorSnapshot> {
        return callbackFlow {
            val manager = sensorManager ?: throw UnsupportedOperationException("센서 서비스 미지원")

            val androidSensorType = when (type) {
                SensorType.ACCELEROMETER -> Sensor.TYPE_ACCELEROMETER
                SensorType.GYROSCOPE -> Sensor.TYPE_GYROSCOPE   // 회전 속도(각속도) 측정
            }

            // 단말에서 해당 센서를 제공하는지 확인
            val sensor = manager.getDefaultSensor(androidSensorType)

            if (sensor == null) {
                close(
                    UnsupportedOperationException("$type 센서 미지원")
                )
                return@callbackFlow
            }

            val listener = object : SensorEventListener {
                // 센서 측정값 수신
                override fun onSensorChanged(event: SensorEvent) {
                    val snapshot = SensorSnapshot(
                        type = type,
                        x = event.values[0],
                        y = event.values[1],
                        z = event.values[2],
                        timestampNanos = event.timestamp
                    )

                    trySend(snapshot)
                }

                override fun onAccuracyChanged(
                    sensor: Sensor,
                    accuracy: Int
                ) {
                    // 현재는 센서 정확도 변경을 사용하지 않음
                }
            }

            val registered = manager.registerListener(
                listener,
                sensor,
                SensorManager.SENSOR_DELAY_UI   // 수집 주기 요청값 (화면 표시 용도, 60ms)
            )

            if (!registered) {
                close(
                    IllegalStateException("센서 리스너 등록 실패")
                )
                return@callbackFlow
            }

            awaitClose { manager.unregisterListener(listener) }
        }.conflate()        // 소비자가 처리할 준비가 되었을 때 가장 최근 값을 전달
    }
}