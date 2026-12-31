package com.omnisense.core.ml

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.StatFs
import com.omnisense.core.domain.DeviceCapabilitySnapshot
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DeviceCapabilityProfiler @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun capture(storageDir: File = context.filesDir): DeviceCapabilitySnapshot {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)

        val freeBytes = runCatching {
            StatFs(storageDir.apply { mkdirs() }.absolutePath).availableBytes
        }.getOrDefault(0L)

        val thermalThrottling = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
            pm.currentThermalStatus >= PowerManager.THERMAL_STATUS_SEVERE
        } else false

        val batteryIntent = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val batteryPct = if (level >= 0 && scale > 0) (level * 100 / scale) else 100
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL

        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val activeNet = cm?.activeNetwork
        val caps = activeNet?.let { cm.getNetworkCapabilities(it) }
        val connected = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        val onWifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true ||
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true
        val metered = cm?.isActiveNetworkMetered == true

        val abis = Build.SUPPORTED_ABIS.toList()
        return DeviceCapabilitySnapshot(
            sdkInt = Build.VERSION.SDK_INT,
            primaryAbi = abis.firstOrNull().orEmpty(),
            supportedAbis = abis,
            totalRamBytes = memInfo.totalMem,
            availableRamBytes = memInfo.availMem,
            freeStorageBytes = freeBytes,
            isLowRamDevice = am.isLowRamDevice,
            isThermalThrottling = thermalThrottling,
            batteryPercent = batteryPct,
            isCharging = charging,
            isOnWifi = onWifi,
            isMeteredNetwork = metered,
            isNetworkConnected = connected,
        )
    }
}
