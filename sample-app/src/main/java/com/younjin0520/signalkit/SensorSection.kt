package com.younjin0520.signalkit

import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.younjin0520.sdk.SensorCollector
import com.younjin0520.sdk.SensorType
import kotlinx.coroutines.flow.catch
import java.util.Locale

@Composable
internal fun SensorSection(type: SensorType, collector: SensorCollector) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val (title, unit) = when (type) {
        SensorType.ACCELEROMETER -> "가속도" to "m/s²"
        SensorType.GYROSCOPE -> "자이로" to "rad/s"
    }
    var collecting by remember(type) { mutableStateOf(false) }
    var sensorText by remember(type) { mutableStateOf("수집 대기 중") }

    if (collecting) {
        LaunchedEffect(lifecycle, collector, type) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                sensorText = "센서 값 수신 대기 중"
                collector.observe(type)
                    .catch { error ->
                        sensorText = when (error) {
                            is UnsupportedOperationException -> "${title} 센서를 지원하지 않습니다."
                            else -> "센서 수집 실패: ${error.message}"
                        }
                        collecting = false
                    }
                    .collect { snapshot ->
                        sensorText = String.format(
                            Locale.ROOT, "X  %.3f\nY  %.3f\nZ  %.3f",
                            snapshot.x, snapshot.y, snapshot.z
                        )
                    }
            }
        }
    }

    Text("$title 센서 ($unit)")
    Button(onClick = {
        collecting = !collecting
        if (!collecting) sensorText = "수집 중지"
    }) {
        Text(if (collecting) "$title 수집 중지" else "$title 수집 시작")
    }
    Text(sensorText)
}
