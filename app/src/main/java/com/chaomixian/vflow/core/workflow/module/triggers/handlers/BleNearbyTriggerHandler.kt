package com.chaomixian.vflow.core.workflow.module.triggers.handlers

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.SystemClock
import com.chaomixian.vflow.core.logging.DebugLogger
import com.chaomixian.vflow.core.types.basic.VDictionary
import com.chaomixian.vflow.core.types.basic.VString
import com.chaomixian.vflow.core.workflow.model.TriggerSpec
import com.chaomixian.vflow.core.workflow.module.triggers.BleNearbyTriggerModule
import com.chaomixian.vflow.core.workflow.module.triggers.BleProximityTracker
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

@SuppressLint("MissingPermission")
class BleNearbyTriggerHandler : ListeningTriggerHandler() {
    private companion object {
        const val TAG = "BleNearbyTriggerHandler"
        const val LOST_CHECK_INTERVAL_MS = 30_000L
        const val SCAN_RENEWAL_MS = 20 * 60_000L
    }

    private val trackers = ConcurrentHashMap<String, BleProximityTracker>()
    private var stateReceiver: BroadcastReceiver? = null
    private var scanner: BluetoothLeScanner? = null
    private var lostCheckJob: Job? = null
    private var scanStartedAt = 0L

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            renewScanIfNeeded()
            handleResult(result)
        }

        override fun onScanFailed(errorCode: Int) {
            DebugLogger.e(TAG, "BLE scan failed: $errorCode")
            scanner = null
        }
    }

    private lateinit var appContext: Context

    override fun startListening(context: Context) {
        appContext = context.applicationContext
        stateReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                when (intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)) {
                    BluetoothAdapter.STATE_ON -> startScan()
                    BluetoothAdapter.STATE_OFF -> scanner = null
                }
            }
        }
        appContext.registerReceiver(stateReceiver, IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED))
        startScan()
        lostCheckJob = triggerScope.launch {
            while (isActive) {
                delay(LOST_CHECK_INTERVAL_MS)
                renewScanIfNeeded()
                startScan()
                checkLostDevices()
            }
        }
    }

    override fun stopListening(context: Context) {
        lostCheckJob?.cancel()
        stateReceiver?.let { runCatching { appContext.unregisterReceiver(it) } }
        stateReceiver = null
        stopScan()
        trackers.clear()
    }

    @Synchronized
    private fun startScan() {
        if (scanner != null || stateReceiver == null) return
        val adapter = appContext.getSystemService(BluetoothManager::class.java)?.adapter ?: return
        if (!adapter.isEnabled) return
        val leScanner = adapter.bluetoothLeScanner ?: return
        val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_POWER).build()
        runCatching {
            leScanner.startScan(listOf(ScanFilter.Builder().build()), settings, scanCallback)
            scanner = leScanner
            scanStartedAt = SystemClock.elapsedRealtime()
            DebugLogger.i(TAG, "BLE scan started, hardware filtering: ${adapter.isOffloadedFilteringSupported}")
        }.onFailure { DebugLogger.e(TAG, "Could not start BLE scan: ${it.message}") }
    }

    @Synchronized
    private fun stopScan() {
        runCatching { scanner?.stopScan(scanCallback) }
        scanner = null
    }

    @Synchronized
    private fun renewScanIfNeeded() {
        if (scanner == null || SystemClock.elapsedRealtime() - scanStartedAt < SCAN_RENEWAL_MS) return
        stopScan()
        startScan()
    }

    private fun handleResult(result: ScanResult) {
        val name = result.scanRecord?.deviceName ?: result.device.name ?: return
        listeningTriggers.forEach { trigger ->
            val prefixes = BleProximityTracker.parsePrefixes(trigger.parameters["name_prefix"] as? String)
            trackers.getOrPut(trigger.triggerId) { BleProximityTracker() }
                .onSeen(prefixes, name, result.device.address, SystemClock.elapsedRealtime())
                ?.let { fire(trigger, BleNearbyTriggerModule.EVENT_FOUND, it) }
        }
    }

    private fun checkLostDevices() {
        listeningTriggers.forEach { trigger ->
            val awayMillis = (BleNearbyTriggerModule.awayMinutes(trigger.parameters["away_minutes"]) * 60_000).toLong()
            trackers[trigger.triggerId]
                ?.collectGone(awayMillis, SystemClock.elapsedRealtime())
                ?.forEach { fire(trigger, BleNearbyTriggerModule.EVENT_LOST, it) }
        }
    }

    private fun fire(trigger: TriggerSpec, event: String, sighting: BleProximityTracker.Sighting) {
        val expected = trigger.parameters["event"] as? String ?: BleNearbyTriggerModule.EVENT_FOUND
        if (expected != event && expected != BleNearbyTriggerModule.EVENT_BOTH) return
        DebugLogger.i(TAG, "BLE ${sighting.prefix} $event, running ${trigger.workflowName}")
        executeTrigger(
            appContext,
            trigger,
            VDictionary(
                mapOf(
                    "event" to VString(event),
                    "prefix" to VString(sighting.prefix),
                    "device_name" to VString(sighting.name),
                    "device_address" to VString(sighting.address)
                )
            )
        )
    }
}
