package com.younjin0520.signalkit

import android.Manifest
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.getSystemService
import com.younjin0520.sdk.AndroidGnssStatusCollector
import com.younjin0520.sdk.AndroidWifiCollector
import com.younjin0520.sdk.FusedPositioningClient
import com.younjin0520.sdk.GpsPositioningClient
import com.younjin0520.sdk.PositioningClient
import com.younjin0520.sdk.PositioningResult
import com.younjin0520.sdk.WifiScanStatus
import com.younjin0520.signalkit.ui.theme.SignalKitTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            SignalKitTheme {
                Scaffold(
                    modifier = Modifier.fillMaxSize()
                ) { innerPadding ->
                    SignalKitScreen(
                        modifier = Modifier.padding(innerPadding)
                    )
                }
            }
        }
    }
}

@Composable
fun SignalKitScreen(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val locationManager = remember(context) {
        requireNotNull(
            context.getSystemService(LocationManager::class.java)
        )
    }

    val permissionChecker: () -> Boolean = remember(context) {
        {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    val gpsClient = remember(context) {
        GpsPositioningClient(
            locationManager = locationManager,
            hasFineLocationPermission = permissionChecker,
            executor = ContextCompat.getMainExecutor(context)
        )
    }

    val fusedClient = remember(context) {
        FusedPositioningClient(
            context = context,
            hasFineLocationPermission = permissionChecker
        )
    }

    val gnssCollector = remember(context) {
        AndroidGnssStatusCollector(
            locationManager = locationManager,
            hasFineLocationPermission = permissionChecker,
            executor = ContextCompat.getMainExecutor(context)
        )
    }

    val wifiCollector = remember(context) {
        AndroidWifiCollector(
            context = context,
            hasFineLocationPermission = permissionChecker
        )
    }

    var resultText by remember {
        mutableStateOf("위치 요청 대기 중")
    }

    var locationJob by remember {
        mutableStateOf<Job?>(null)
    }

    var isLoading by remember {
        mutableStateOf(false)
    }

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    var gnssText by remember {
        mutableStateOf("위성 정보 대기 중")
    }

    var isGnssCollecting by remember {
        mutableStateOf(false)
    }

    var wifiText by remember {
        mutableStateOf("Wi-Fi 정보 대기 중")
    }

    var isWifiCollecting by remember {
        mutableStateOf(false)
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        hasPermission =
            permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true
    }

    fun requestLocation(
        client: PositioningClient,
        providerName: String
    ) {
        if (isLoading) return

        isLoading = true
        resultText = "$providerName 위치 요청 중..."

        locationJob = scope.launch {
            try {
                val result = client.getCurrentLocation()

                resultText = when (result) {
                    is PositioningResult.Success -> {
                        """
                        측위 방식 : $providerName
                        위도 : ${result.latitude}
                        경도 : ${result.longitude}
                        정확도 : ${result.accuracyMeters} m
                        응답시간 : ${result.requestDurationMillis} ms
                        데이터 나이 : ${result.locationAgeMillis} ms
                        """.trimIndent()
                    }

                    is PositioningResult.Failure -> {
                        "$providerName 실패 : ${result.error}"
                    }
                }
            } finally {
                isLoading = false
            }
        }
    }

    LaunchedEffect(isGnssCollecting, hasPermission) {
        if (isGnssCollecting && hasPermission) {

            gnssText = "위성 정보 수신 대기 중..."

            gnssCollector.observe()
                .catch { error ->
                    gnssText = "GNSS 오류: ${error.message}"
                    isGnssCollecting = false
                }
                .collect { snapshot ->
                    gnssText = """
                    관측 위성 : ${snapshot.observedSatelliteCount}개
                    사용 위성 : ${snapshot.usedSatelliteCount}개
                """.trimIndent()
                }
        }
    }

    LaunchedEffect(isWifiCollecting, hasPermission) {
        if (isWifiCollecting && hasPermission) {

            wifiText = "Wi-Fi 정보 수신 대기 중..."

            wifiCollector.observe()
                .catch { error ->
                    wifiText = "Wi-Fi 오류: ${error.message}"
                    isWifiCollecting = false
                }
                .collect { snapshot ->

                    val statusText = when (snapshot.scanStatus) {
                        WifiScanStatus.INITIAL -> "최초 조회"
                        WifiScanStatus.UPDATED -> "갱신 성공"
                        WifiScanStatus.UPDATE_FAILED -> "갱신 실패"
                        WifiScanStatus.UNKNOWN -> "알 수 없음"
                    }

                    val topAccessPoints = snapshot.accessPoints
                        .sortedByDescending { it.rssiDbm }
                        .take(5)

                    wifiText = buildString {
                        appendLine("스캔 상태 : $statusText")
                        appendLine("관측 AP 수 : ${snapshot.accessPoints.size}개")
                        appendLine()

                        if (topAccessPoints.isEmpty()) {
                            appendLine("관측된 AP가 없습니다.")
                        }

                        topAccessPoints.forEachIndexed { index, ap ->
                            appendLine(
                                "${index + 1}. ${ap.rssiDbm} dBm / " +
                                        "${ap.frequencyMhz} MHz / " +
                                        "${ap.ageMillis} ms"
                            )
                        }
                    }
                }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("SignalKit")

        Text(
            if (hasPermission) {
                "정확한 위치 권한 허용됨"
            } else {
                "정확한 위치 권한 없음"
            }
        )

        if (!hasPermission) {
            Button(
                onClick = {
                    permissionLauncher.launch(
                        arrayOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                        )
                    )
                }
            ) {
                Text("위치 권한 요청")
            }
        } else {
            Button(
                enabled = !isLoading,
                onClick = {
                    requestLocation(gpsClient, "GPS")
                }
            ) {
                Text("GPS 위치 요청")
            }

            Button(
                enabled = !isLoading,
                onClick = {
                    requestLocation(fusedClient, "Fused")
                }
            ) {
                Text("Fused 위치 요청")
            }

            Button(
                enabled = isLoading,
                onClick = {
                    locationJob?.cancel()
                    resultText = "위치 요청 취소"
                }
            ) {
                Text("요청 취소")
            }

            Text(text = resultText)
        }

        Button(
            onClick = {
                isGnssCollecting = !isGnssCollecting

                if (!isGnssCollecting) {
                    gnssText = "위성 수집 중지"
                }
            }
        ) {
            Text(
                if (isGnssCollecting) {
                    "GNSS 수집 중지"
                } else {
                    "GNSS 수집 시작"
                }
            )
        }

        Text(text = gnssText)

        Text("Wi-Fi 정보")

        Button(
            enabled = hasPermission,
            onClick = {
                isWifiCollecting = !isWifiCollecting

                if (!isWifiCollecting) {
                    wifiText = "Wi-Fi 수집 중지"
                }
            }
        ) {
            Text(
                if (isWifiCollecting) {
                    "Wi-Fi 수집 중지"
                } else {
                    "Wi-Fi 수집 시작"
                }
            )
        }

        Text(text = wifiText)
    }
}