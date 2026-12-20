package com.younjin0520.sdk

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.CellInfoLte
import android.telephony.CellInfoNr
import android.telephony.CellSignalStrengthNr
import android.telephony.TelephonyManager
import android.util.Log
import androidx.annotation.RequiresApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class AndroidCellCollector(
    context: Context,
    private val hasFineLocationPermission: () -> Boolean
) : CellCollector {
    private val appContext = context.applicationContext
    private val radioFeature = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        PackageManager.FEATURE_TELEPHONY_RADIO_ACCESS
    } else {
        PackageManager.FEATURE_TELEPHONY
    }

    @SuppressLint("MissingPermission")
    override suspend fun getSnapshot(): CellSnapshot = withContext(Dispatchers.IO) {
        if (!appContext.packageManager.hasSystemFeature(radioFeature)) {
            throw UnsupportedOperationException("이동통신 무선 기능 미지원")
        }
        if (!hasFineLocationPermission()) {
            throw SecurityException("정확한 위치 권한이 필요합니다.")
        }

        val manager = appContext.getSystemService(TelephonyManager::class.java)

        mapCellSnapshot(manager?.allCellInfo) { cellInfo ->
            when {
                cellInfo is CellInfoLte -> cellInfo.toCellSignal()
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && cellInfo is CellInfoNr ->
                    cellInfo.toCellSignal()
                else -> null
            }
        }
    }

    private fun CellInfoLte.toCellSignal(): CellSignal {
        val signal = cellSignalStrength

        return CellSignal(
            networkType = CellNetworkType.LTE,
            isRegistered = isRegistered,
            rsrpDbm = signal.rsrp.availableOrNull(),
            rsrqDb = signal.rsrq.availableOrNull(),
            rssnrDb = signal.rssnr.availableOrNull(),
            sinrDb = null
        )
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun CellInfoNr.toCellSignal(): CellSignal {
        val signal = cellSignalStrength as CellSignalStrengthNr

        return CellSignal(
            networkType = CellNetworkType.NR,
            isRegistered = isRegistered,
            rsrpDbm = signal.ssRsrp.availableOrNull(),
            rsrqDb = signal.ssRsrq.availableOrNull(),
            rssnrDb = null,
            sinrDb = signal.ssSinr.availableOrNull()
        )
    }

    private fun Int.availableOrNull(): Int? {
        return takeUnless { it == Int.MAX_VALUE }
    }
}
