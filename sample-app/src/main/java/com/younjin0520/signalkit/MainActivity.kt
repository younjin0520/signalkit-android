package com.younjin0520.signalkit

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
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
import androidx.core.location.LocationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.younjin0520.sdk.AndroidCellCollector
import com.younjin0520.sdk.AndroidGnssStatusCollector
import com.younjin0520.sdk.AndroidSensorCollector
import com.younjin0520.sdk.AndroidWifiCollector
import com.younjin0520.sdk.CellNetworkType
import com.younjin0520.sdk.CellQueryStatus
import com.younjin0520.sdk.CellSnapshot
import com.younjin0520.sdk.FusedPositioningClient
import com.younjin0520.sdk.GpsPositioningClient
import com.younjin0520.sdk.PositioningClient
import com.younjin0520.sdk.PositioningResult
import com.younjin0520.sdk.SensorType
import com.younjin0520.sdk.WifiScanStatus
import com.younjin0520.signalkit.ui.theme.SignalKitTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

private enum class LocationAccess {
    PRECISE,
    APPROXIMATE,
    NONE
}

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

    fun readLocationAccess(): LocationAccess {
        return when {
            permissionChecker() -> LocationAccess.PRECISE

            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED -> {
                LocationAccess.APPROXIMATE
            }

            else -> LocationAccess.NONE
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

    val cellCollector = remember(context) {
        AndroidCellCollector(
            context = context,
            hasFineLocationPermission = permissionChecker
        )
    }

    val sensorCollector = remember(context) { AndroidSensorCollector(context) }

    var resultText by remember {
        mutableStateOf("위치 요청 대기 중")
    }

    var locationJob by remember {
        mutableStateOf<Job?>(null)
    }

    var isLoading by remember {
        mutableStateOf(false)
    }

    var locationAccess by remember {
        mutableStateOf(readLocationAccess())
    }

    val hasPermission =
        locationAccess == LocationAccess.PRECISE

    // 스마트폰 위치 기능 켜져있는지 확인
    var isLocationEnabled by remember {
        mutableStateOf(
            LocationManagerCompat.isLocationEnabled(locationManager)
        )
    }

    val canLocate = hasPermission && isLocationEnabled

    var gnssText by remember {
        mutableStateOf<String?>(null)
    }

    var isGnssCollecting by remember {
        mutableStateOf(false)
    }

    var wifiText by remember {
        mutableStateOf<String?>(null)
    }

    var isWifiCollecting by remember {
        mutableStateOf(false)
    }

    var cellText by remember {
        mutableStateOf("Cell 정보 조회 대기 중")
    }

    var isCellLoading by remember {
        mutableStateOf(false)
    }

    fun hasNotificationPermission(): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
    }

    var notificationGranted by remember {
        mutableStateOf(hasNotificationPermission())
    }

    /**
     * rememberLauncherForActivityResult
     * Compose에서 Android의 Activity Result API를 사용할 수 있도록 제공하는 함수
     *
     * 다음과 같은 기능을 구현할 때 사용
     * - 런타임 권한 요청
     * - 갤러리에서 이미지 선택
     * - 카메라 촬영
     * - 파일 선택
     * - 다른 Activity를 실행하고 결과 받기
     */
    val notificationPermissionLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission()
        ) { granted ->
            notificationGranted = granted
        }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        locationAccess = readLocationAccess()
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        locationAccess = readLocationAccess()

        isLocationEnabled =
            LocationManagerCompat.isLocationEnabled(locationManager)

        notificationGranted = hasNotificationPermission()
    }

    fun startLocationService() {
        val intent = Intent(
            context,
            LocationForegroundService::class.java
        )

        ContextCompat.startForegroundService(
            context,
            intent
        )
    }

    fun stopLocationService() {
        val intent = Intent(
            context,
            LocationForegroundService::class.java
        )

        context.stopService(intent)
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
                        val duration = result.requestDurationMillis
                            ?.let { "$it ms"} ?: "측정 불가"

                        """
                            측위 방식 : $providerName
                            실패 원인 : ${result.error}
                            응답 시간 : $duration
                        """.trimIndent()
                    }
                }
            } finally {
                isLoading = false
            }
        }
    }

    LaunchedEffect(isGnssCollecting, canLocate) {
        if (isGnssCollecting && !canLocate) {
            isGnssCollecting = false
            gnssText = null
            return@LaunchedEffect
        }

        if (isGnssCollecting) {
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

    LaunchedEffect(isWifiCollecting, canLocate) {
        if (isWifiCollecting && !canLocate) {
            isWifiCollecting = false
            wifiText = null
            return@LaunchedEffect
        }

        if (isWifiCollecting) {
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
            when (locationAccess) {
                LocationAccess.PRECISE ->
                    "정확한 위치 권한 허용됨"

                LocationAccess.APPROXIMATE ->
                    "대략적 위치만 허용됨. 정확한 위치 권한이 필요합니다."

                LocationAccess.NONE ->
                    "위치 권한 없음"
            }
        )

        if (!isLocationEnabled) {
            Text("기기의 위치 기능이 꺼져 있습니다.")

            Button(
                onClick = {
                    context.startActivity(
                        Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
                    )
                }
            ) {
                Text("위치 설정으로 이동")
            }
        }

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
                enabled = canLocate && !isLoading,
                onClick = {
                    requestLocation(gpsClient, "GPS")
                }
            ) {
                Text("GPS 위치 요청")
            }

            Button(
                enabled = canLocate && !isLoading,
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

        Text("Foreground Service")

        if (!notificationGranted &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        ) {
            Button(
                onClick = {
                    notificationPermissionLauncher.launch(
                        Manifest.permission.POST_NOTIFICATIONS
                    )
                }
            ) {
                Text("알림 권한 요청")
            }
        }

        Button(
            enabled = canLocate,
            onClick = {
                startLocationService()
            }
        ) {
            Text("위치 서비스 시작")
        }

        Button(
            onClick = {
                stopLocationService()
            }
        ) {
            Text("위치 서비스 중지")
        }

        Button(
            enabled = canLocate || isGnssCollecting,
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

        val locationWarning = "위치 권한 및 위치 설정을 확인하세요."
        Text(text = if (canLocate) gnssText ?: "위성 정보 대기 중" else locationWarning)

        Text("Wi-Fi 정보")

        Button(
            enabled = canLocate || isWifiCollecting,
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

        Text(text = if (canLocate) wifiText ?: "Wi-Fi 정보 대기 중" else locationWarning)

        Text("이동통신 셀 정보")
        Button(
            enabled = hasPermission && !isCellLoading,
            onClick = {
                isCellLoading = true
                scope.launch {
                    try {
                        cellText = cellCollector.getSnapshot().toDisplayText()
                    } catch (e: SecurityException) {
                        cellText = "정확한 위치 권한이 필요합니다."
                    } catch (e: UnsupportedOperationException) {
                        cellText = "이동통신 기능을 지원하지 않습니다."
                    } finally {
                        isCellLoading = false
                    }
                }
            }
        ) {
            Text(if (isCellLoading) "조회 중…" else "Cell 정보 조회")
        }
        Text(
            when {
                !hasPermission -> "정확한 위치 권한이 필요합니다."
                isCellLoading -> "셀 정보 조회 중…"
                else -> cellText
            }
        )

        SensorSection(SensorType.ACCELEROMETER, sensorCollector)
        SensorSection(SensorType.GYROSCOPE, sensorCollector)
    }
}

internal fun CellSnapshot.toDisplayText(): String {
    return when (status) {
        CellQueryStatus.UNAVAILABLE ->
            "셀 정보를 조회할 수 없습니다."

        CellQueryStatus.EMPTY ->
            "관측된 셀이 없습니다."

        CellQueryStatus.NO_LTE_OR_NR ->
            "LTE 또는 NR 셀이 없습니다."

        CellQueryStatus.AVAILABLE -> buildString {
            appendLine("조회 상태 : 정상")
            appendLine("LTE·NR 셀 수 : ${cells.size}개")

            cells.sortedByDescending { it.isRegistered }
                .forEachIndexed { index, cell ->

                    val registration = if (cell.isRegistered) {
                        "등록 셀"
                    } else {
                        "미등록 셀"
                    }

                    appendLine()
                    appendLine(
                        "[${index + 1}] ${cell.networkType} ($registration)"
                    )

                    appendLine("RSRP : ${cell.rsrpDbm.formatSignal("dBm")}")
                    appendLine("RSRQ : ${cell.rsrqDb.formatSignal("dB")}")

                    when (cell.networkType) {
                        CellNetworkType.LTE -> {
                            appendLine(
                                "RSSNR : ${cell.rssnrDb.formatSignal("dB")}"
                            )
                        }

                        CellNetworkType.NR -> {
                            appendLine(
                                "SINR : ${cell.sinrDb.formatSignal("dB")}"
                            )
                        }
                    }
                }
        }
    }
}

private fun Int?.formatSignal(unit: String): String {
    return this?.let { "$it $unit" } ?: "측정 불가"
}
