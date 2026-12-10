package ai.storyteller.filmcraft.core.common

import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

data class DeviceHealthSnapshot(
    val isThermallyThrottled: Boolean = false,
    val thermalStatusLabel: String = "Nominal",
    val batteryPercent: Int = 100,
    val isCharging: Boolean = true,
    val isLowMemory: Boolean = false
) {
    val shouldWarnBeforeExport: Boolean
        get() = isThermallyThrottled || (!isCharging && batteryPercent < 15)
}

@Singleton
class DeviceHealthMonitor @Inject constructor(
    @ApplicationContext private val context: Context
) : ComponentCallbacks2 {

    private val _health = MutableStateFlow(DeviceHealthSnapshot())
    val health: StateFlow<DeviceHealthSnapshot> = _health.asStateFlow()

    private val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
    private var trimListener: (() -> Unit)? = null

    init {
        context.registerComponentCallbacks(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            powerManager?.addThermalStatusListener { status ->
                val throttled = status >= PowerManager.THERMAL_STATUS_MODERATE
                val label = when (status) {
                    PowerManager.THERMAL_STATUS_NONE -> "Nominal"
                    PowerManager.THERMAL_STATUS_LIGHT -> "Warm"
                    PowerManager.THERMAL_STATUS_MODERATE -> "Moderate Heat"
                    PowerManager.THERMAL_STATUS_SEVERE -> "Severe Heat"
                    else -> "Critical Heat"
                }
                _health.value = _health.value.copy(
                    isThermallyThrottled = throttled,
                    thermalStatusLabel = label
                )
            }
        }
        refreshBattery()
    }

    fun setOnMemoryTrimListener(listener: () -> Unit) {
        trimListener = listener
    }

    fun refreshBattery(): DeviceHealthSnapshot {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else 100
        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        val updated = _health.value.copy(batteryPercent = pct, isCharging = charging)
        _health.value = updated
        return updated
    }

    override fun onTrimMemory(level: Int) {
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            _health.value = _health.value.copy(isLowMemory = true)
            trimListener?.invoke()
        } else if (level <= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            trimListener?.invoke()
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) = Unit

    @Deprecated("Deprecated in Java")
    override fun onLowMemory() {
        _health.value = _health.value.copy(isLowMemory = true)
        trimListener?.invoke()
    }
}
