package com.s08companion.app.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import javax.inject.Inject
import javax.inject.Singleton

data class FoundDevice(val device: BluetoothDevice, val name: String?, val address: String, val rssi: Int) {
    /** El OBDLink CX se anuncia con un nombre que empieza por "OBDLink". */
    val looksLikeObd: Boolean
        get() = name?.let { n -> listOf("OBDLINK", "OBD", "ELM", "VLINK", "VEEPEAK").any { n.uppercase().contains(it) } } == true
}

@Singleton
class BleScanner @Inject constructor(@ApplicationContext private val context: Context) {

    private val adapter get() = context.getSystemService(BluetoothManager::class.java)?.adapter

    val isBluetoothOn: Boolean get() = adapter?.isEnabled == true

    /** Busca aparatos BLE mientras haya quien escuche el Flow. Requiere BLUETOOTH_SCAN. */
    @SuppressLint("MissingPermission")
    fun scan(): Flow<FoundDevice> = callbackFlow {
        val scanner = adapter?.bluetoothLeScanner
        if (scanner == null) {
            close(IllegalStateException("Bluetooth apagado o no disponible"))
            return@callbackFlow
        }
        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                trySend(
                    FoundDevice(
                        device = result.device,
                        name = result.scanRecord?.deviceName ?: result.device.name,
                        address = result.device.address,
                        rssi = result.rssi,
                    ),
                )
            }

            override fun onScanFailed(errorCode: Int) {
                close(IllegalStateException("La búsqueda BLE falló (código $errorCode)"))
            }
        }
        val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
        scanner.startScan(null, settings, callback)
        awaitClose { runCatching { scanner.stopScan(callback) } }
    }
}
