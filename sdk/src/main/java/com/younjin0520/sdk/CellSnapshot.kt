package com.younjin0520.sdk

data class CellSnapshot(
    val cells: List<CellSignal>,
    val status: CellQueryStatus = if (cells.isEmpty()) CellQueryStatus.EMPTY else CellQueryStatus.AVAILABLE
)

enum class CellQueryStatus {
    AVAILABLE,
    UNAVAILABLE, // 시스템이 셀 정보를 제공하지 않음
    EMPTY, // 시스템이 빈 목록을 반환함
    NO_LTE_OR_NR // 다른 방식의 셀만 보고됨
}

internal fun <T> mapCellSnapshot(
    reported: List<T>?,
    toSignal: (T) -> CellSignal?
): CellSnapshot {
    if (reported == null) return CellSnapshot(emptyList(), CellQueryStatus.UNAVAILABLE)
    if (reported.isEmpty()) return CellSnapshot(emptyList())

    val cells = reported.mapNotNull(toSignal)
    return if (cells.isEmpty()) {
        CellSnapshot(emptyList(), CellQueryStatus.NO_LTE_OR_NR)
    } else {
        CellSnapshot(cells)
    }
}

data class CellSignal(
    val networkType: CellNetworkType,
    val isRegistered: Boolean,
    val rsrpDbm: Int?,
    val rsrqDb: Int?,
    val rssnrDb: Int?,
    val sinrDb: Int?
)

enum class CellNetworkType {
    LTE,
    NR
}
