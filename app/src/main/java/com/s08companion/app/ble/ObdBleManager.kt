package com.s08companion.app.ble

import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCharacteristic
import android.content.Context
import android.util.Log
import com.s08companion.app.obd.elm.ObdTransport
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import no.nordicsemi.android.ble.BleManager
import no.nordicsemi.android.ble.ktx.suspend

/**
 * Conexión GATT con el adaptador usando la biblioteca Nordic Android BLE. Expone el canal como
 * [ObdTransport] para el intérprete ELM327.
 */
class ObdBleManager(
    context: Context,
    private val candidates: List<UuidCandidate> = UuidCandidates.KNOWN,
) : BleManager(context), ObdTransport {

    private var writeChar: BluetoothGattCharacteristic? = null
    private var notifyChar: BluetoothGattCharacteristic? = null
    private var writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT

    private val _incoming = MutableSharedFlow<ByteArray>(extraBufferCapacity = 512)
    override val incoming: Flow<ByteArray> = _incoming

    /** Todos los servicios y características que mostró el adaptador (para anotar sus UUIDs). */
    var discoveredServices: List<ServiceInfo> = emptyList()
        private set

    var selection: GattSelection? = null
        private set

    override fun isRequiredServiceSupported(gatt: BluetoothGatt): Boolean {
        discoveredServices = gatt.services.map { s ->
            ServiceInfo(s.uuid, s.characteristics.map { CharacteristicInfo(it.uuid, it.properties) })
        }
        val chosen = GattSelector.select(discoveredServices, candidates) ?: return false
        val service = gatt.getService(chosen.service) ?: return false
        writeChar = service.getCharacteristic(chosen.write)
        notifyChar = service.getCharacteristic(chosen.notify)
        val write = writeChar ?: return false
        writeType = if (write.properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE != 0) {
            BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
        } else {
            BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
        }
        selection = chosen
        return notifyChar != null
    }

    override fun initialize() {
        val notify = notifyChar ?: return
        requestMtu(247).enqueue()
        setNotificationCallback(notify).with { _, data ->
            data.value?.let { _incoming.tryEmit(it) }
        }
        if (notify.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY != 0) {
            enableNotifications(notify).enqueue()
        } else {
            enableIndications(notify).enqueue()
        }
    }

    override fun onServicesInvalidated() {
        writeChar = null
        notifyChar = null
    }

    override suspend fun write(data: ByteArray) {
        val characteristic = writeChar ?: error("El adaptador no está conectado")
        writeCharacteristic(characteristic, data, writeType).split().suspend()
    }

    /**
     * Conecta con el adaptador. Con [autoConnect] Android espera, sin tiempo límite y con poco
     * consumo, a que el adaptador aparezca; sirve para reconectar en segundo plano.
     */
    suspend fun connectTo(device: BluetoothDevice, autoConnect: Boolean = false) {
        if (autoConnect) {
            connect(device).useAutoConnect(true).suspend()
        } else {
            connect(device)
                .retry(3, 300)
                .useAutoConnect(false)
                .timeout(15_000)
                .suspend()
        }
    }

    suspend fun disconnectNow() {
        disconnect().suspend()
    }

    override fun log(priority: Int, message: String) {
        if (priority >= Log.INFO) Log.println(priority, TAG, message)
    }

    private companion object {
        const val TAG = "ObdBle"
    }
}
