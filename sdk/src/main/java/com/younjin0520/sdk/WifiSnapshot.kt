package com.younjin0520.sdk

data class WifiSnapshot(
    val accessPoints: List<WifiAccessPoint>,    // 관측된 AP 목록
    val scanStatus: WifiScanStatus              // 스캔 결과 갱신 여부
)

data class WifiAccessPoint(
    val rssiDbm: Int,       // 수신 신호 세기
    val frequencyMhz: Int,  // 주파수
    val ageMillis: Long     // 마지막 관측 이후 경과 시간
)

enum class WifiScanStatus {
    INITIAL,
    UPDATED,
    UPDATE_FAILED,
    UNKNOWN
}