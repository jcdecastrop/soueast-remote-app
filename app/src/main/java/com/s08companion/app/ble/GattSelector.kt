package com.s08companion.app.ble

import java.util.UUID

/** Vista simple de un servicio GATT, sin clases de Android, para poder probarla. */
data class ServiceInfo(val uuid: UUID, val characteristics: List<CharacteristicInfo>)

data class CharacteristicInfo(val uuid: UUID, val properties: Int) {
    val canNotify: Boolean get() = properties and (PROPERTY_NOTIFY or PROPERTY_INDICATE) != 0
    val canWrite: Boolean get() = properties and (PROPERTY_WRITE or PROPERTY_WRITE_NO_RESPONSE) != 0
    val canWriteNoResponse: Boolean get() = properties and PROPERTY_WRITE_NO_RESPONSE != 0

    fun describeProperties(): String = buildList {
        if (properties and PROPERTY_READ != 0) add("leer")
        if (properties and PROPERTY_WRITE != 0) add("escribir")
        if (properties and PROPERTY_WRITE_NO_RESPONSE != 0) add("escribir sin respuesta")
        if (properties and PROPERTY_NOTIFY != 0) add("notificar")
        if (properties and PROPERTY_INDICATE != 0) add("indicar")
    }.joinToString(", ")

    companion object {
        // Mismos valores que BluetoothGattCharacteristic.PROPERTY_*
        const val PROPERTY_READ = 0x02
        const val PROPERTY_WRITE_NO_RESPONSE = 0x04
        const val PROPERTY_WRITE = 0x08
        const val PROPERTY_NOTIFY = 0x10
        const val PROPERTY_INDICATE = 0x20
    }
}

/** Servicio y características elegidos para hablar con el adaptador. */
data class GattSelection(val service: UUID, val write: UUID, val notify: UUID, val source: String)

/** UUIDs conocidos de un adaptador ELM327 por BLE. */
data class UuidCandidate(val name: String, val service: UUID, val write: UUID, val notify: UUID)

/**
 * Elige el servicio del adaptador sin suponer UUIDs fijos:
 * 1. Primero los UUIDs guardados por el usuario o los conocidos ([candidates]), si existen.
 * 2. Si no, el primer servicio no estándar que tenga una característica para escribir y otra
 *    (o la misma) para notificaciones.
 *
 * Los UUIDs reales del OBDLink CX hay que confirmarlos con nRF Connect (o en la pantalla de
 * conexión de esta app, que muestra todos los servicios encontrados) y anotarlos en
 * [UuidCandidates.KNOWN].
 */
object GattSelector {

    fun select(services: List<ServiceInfo>, candidates: List<UuidCandidate>): GattSelection? {
        for (c in candidates) {
            val service = services.firstOrNull { it.uuid == c.service } ?: continue
            val write = service.characteristics.firstOrNull { it.uuid == c.write && it.canWrite }
            val notify = service.characteristics.firstOrNull { it.uuid == c.notify && it.canNotify }
            if (write != null && notify != null) {
                return GattSelection(service.uuid, write.uuid, notify.uuid, c.name)
            }
        }
        for (service in services) {
            if (service.uuid.isStandardBluetoothService()) continue
            val notify = service.characteristics.firstOrNull { it.canNotify } ?: continue
            // Preferir una característica de escritura distinta de la de notificación, si existe.
            val write = service.characteristics.firstOrNull { it.canWrite && it.uuid != notify.uuid }
                ?: service.characteristics.firstOrNull { it.canWrite }
                ?: continue
            return GattSelection(service.uuid, write.uuid, notify.uuid, "detectado automáticamente")
        }
        return null
    }

    /** Servicios genéricos que nunca son el canal de datos (GAP, GATT, info del aparato, batería). */
    private val standard = setOf(0x1800, 0x1801, 0x180A, 0x180F).map { uuid16(it) }.toSet()

    private fun UUID.isStandardBluetoothService(): Boolean = this in standard
}

object UuidCandidates {
    /**
     * Pares conocidos en adaptadores ELM327 BLE genéricos. Agregar aquí, primero en la lista, los
     * del OBDLink CX cuando se confirmen con nRF Connect.
     */
    val KNOWN: List<UuidCandidate> = listOf(
        UuidCandidate("ELM327 BLE genérico FFF0", uuid16(0xFFF0), uuid16(0xFFF2), uuid16(0xFFF1)),
        UuidCandidate("ELM327 BLE genérico FFE0", uuid16(0xFFE0), uuid16(0xFFE1), uuid16(0xFFE1)),
        UuidCandidate("ELM327 BLE genérico 18F0", uuid16(0x18F0), uuid16(0x2AF1), uuid16(0x2AF0)),
    )
}

fun uuid16(short: Int): UUID = UUID.fromString("%08x-0000-1000-8000-00805f9b34fb".format(short))
