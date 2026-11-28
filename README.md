# S08 Companion

App Android para el **Soueast S08 DM (híbrido enchufable), modelo 2027**, en República Dominicana.

La app oficial (SOUEAST Connect) no está disponible en RD. Esta app usa hardware propio para dar
diagnóstico, y en fases siguientes ubicación y acciones remotas.

> **Estado (v0.2.2):** fase 1 casi completa en lo que no necesita el carro: conexión BLE con el
> OBDLink CX, intérprete ELM327/STN, datos estándar, códigos de falla, viajes, cargas con costo en
> pesos, recordatorios de mantenimiento, conexión automática y modo demo. **Todavía no se ha
> probado en el carro**; los datos de la batería DM (modo 22) esperan esa prueba.

---

## Qué hace hoy

| Pantalla | Qué hace |
|---|---|
| **Inicio** | Ilustración del carro, porcentaje de la batería híbrida, 12 V, accesos rápidos (Conectar, En vivo, Códigos, Consola) y menú con las fases que vienen. |
| **Adaptador OBD** | Busca el adaptador por BLE, se conecta, lo inicia y muestra aparato, protocolo, batería de 12 V y VIN. También lista **todos los servicios y características GATT** del adaptador, para anotar sus UUIDs. |
| **En vivo** | Velocidad grande, aviso de *modo eléctrico* o *motor de gasolina*, y tarjetas con los PID estándar que el carro soporte: RPM, refrigerante, voltaje, combustible, batería híbrida (PID 5B), consumo y otros. |
| **Códigos de falla** | Luz de falla, códigos guardados (modo 03), pendientes (07) y permanentes (0A). Borrar códigos (modo 04) pide confirmación. |
| **Consola** | Manda comandos a mano para explorar (por ejemplo, los DID del modo 22 de la batería DM). Solo acepta comandos de lectura. |
| **Viajes** | Se graban solos mientras el adaptador está conectado: distancia, parte en eléctrico (RPM en 0), L/100 km, kWh/100 km y **ahorro en pesos** frente a un carro de gasolina. Resumen del mes. |
| **Cargas** | Detectadas (la batería sube con el carro quieto) o anotadas a mano con kWh o porcentajes. Costo en pesos con el precio de tu distribuidora (Edesur, Edenorte o Edeeste). |
| **Mantenimiento** | Recordatorios con notificación: usar el motor de gasolina cada 30 días, cambio de aceite por km o meses, batería de 12 V baja. Odómetro del carro (PID A6) o anotado a mano. |
| **Ajustes** | Tema **Sistema** (por defecto), **Claro** u **Oscuro**; conexión automática; distribuidora y precio del kWh; precio de la gasolina; carro de referencia; capacidad de la batería y eficiencia de carga. |

**En segundo plano:** al conectar, un servicio en primer plano mantiene la conexión con la
pantalla apagada, graba viajes y cargas y muestra el estado en una notificación. Con la
*conexión automática* activa, la app espera al adaptador guardado y se conecta sola al encender
el carro.

**Diseño:** minimalista, casi monocromático y con un solo color de acento, con números grandes y
tarjetas suaves, inspirado en el estilo de las apps de carros eléctricos modernas. La ilustración
es un **S08 DM negro visto de frente**, con sus rasgos: parrilla grande con barras cromadas
horizontales, faros verticales con luz de día en "L", tomas laterales en "C", toma inferior ancha
con labio cromado y placa "S08 DM". Está dibujada en código (`ui/components/CarIllustration.kt`),
sin fotos ni el logo de la marca, y enciende las luces cuando el adaptador está conectado. El
ícono de la app usa el mismo frente.

**Modo demo:** en Inicio, **Probar en modo demo** (o *Modo demo* en la pantalla Adaptador) usa un
adaptador ELM327 simulado (`obd/demo/SimulatedElmTransport.kt`) y carga viajes y cargas de
ejemplo marcados *Demo*. Sirve para probar la app en el teléfono sin el carro, o en el emulador.
Al tocar **Salir**, los datos del demo se borran; los datos reales nunca se mezclan con ellos.

| Inicio (oscuro) | Viajes | Cargas | Mantenimiento |
|---|---|---|---|
| ![](docs/capturas/oscuro-2-inicio.png) | ![](docs/capturas/oscuro-8-viajes.png) | ![](docs/capturas/oscuro-9-cargas.png) | ![](docs/capturas/oscuro-10-mantenimiento.png) |

| En vivo | Códigos | Adaptador | Ajustes |
|---|---|---|---|
| ![](docs/capturas/oscuro-4-en-vivo.png) | ![](docs/capturas/oscuro-5-codigos.png) | ![](docs/capturas/oscuro-3-adaptador.png) | ![](docs/capturas/oscuro-7b-ajustes-costos.png) |

| Inicio (claro) | En vivo | Códigos | Ajustes |
|---|---|---|---|
| ![](docs/capturas/claro-1-inicio.png) | ![](docs/capturas/claro-2-en-vivo.png) | ![](docs/capturas/claro-3-codigos.png) | ![](docs/capturas/claro-5-ajustes.png) |

## Hardware

| Función | Aparato | Estado |
|---|---|---|
| Diagnóstico | **OBDLink CX** (BLE 5.1, chip STN, comandos ELM327 y STN) | Comprado |
| Ubicación y alertas | Módulo propio ESP32 + GPS + LTE + CAN → MQTT/Firebase → FCM | Fase 2, por comprar |
| Abrir, cerrar, encender | El mismo módulo 4G con relés sobre una llave de repuesto (instalador profesional) | Fase 3, **solo si no hay T-Box** |

El OBDLink CX es **solo BLE (GATT)**, no Bluetooth clásico (SPP). Lo de "BimmerCode/BMW" del
nombre es publicidad: funciona en cualquier carro con OBD-II.

## Seguridad del carro

- La app **solo lee**. Todo comando pasa por `CommandPolicy`, que permite los modos OBD de lectura
  (01, 02, 03, 06, 07, 09, 0A) y los servicios UDS de lectura 22 y 19, y bloquea escrituras (2E),
  control de entradas y salidas (2F), rutinas (31), sesiones (10), reinicios (11), acceso de
  seguridad (27), el modo 08 y los comandos AT/ST que mandan tramas o escriben en el adaptador.
- Borrar códigos (modo 04 o UDS 14) solo pasa con la confirmación del diálogo en pantalla. La
  consola nunca puede borrar códigos.
- No se mandan órdenes al bus CAN desde el puerto OBD.

## Estructura

```
app/src/main/java/com/s08companion/app/
├── ble/                 Conexión BLE (biblioteca Nordic Android BLE)
│   ├── BleScanner.kt        Búsqueda de aparatos
│   ├── GattSelector.kt      Elige servicio y características sin suponer UUIDs
│   └── ObdBleManager.kt     Conexión GATT, notificaciones y escrituras
├── obd/
│   ├── elm/                 Intérprete ELM327/STN
│   │   ├── ResponseAssembler.kt   Junta los trozos BLE hasta el prompt ">"
│   │   ├── ElmResponse.kt         Quita eco y ruido, detecta errores (NO DATA, ?...)
│   │   ├── ElmSession.kt          Un comando a la vez, con tiempo límite
│   │   └── CommandPolicy.kt       Lista cerrada de comandos permitidos
│   ├── protocol/            CAN e ISO-TP, PID del modo 01, códigos de falla
│   ├── demo/                Adaptador simulado para el modo demo
│   ├── ObdClient.kt         Inicio, PID, códigos, VIN, DID del modo 22
│   └── ObdConnectionManager.kt  Una sola conexión para toda la app
├── domain/              Lógica pura y probada: viajes, cargas, costos, mantenimiento
├── data/                Room (viajes, cargas) y ajustes del vehículo
├── service/             Servicio en primer plano, grabador de viajes, recordatorios, demo
└── ui/
    ├── theme/               Paleta clara y oscura, tipografía y preferencia de tema
    ├── components/          Ilustración del carro, botones, tarjetas y filas
    └── screens/             Inicio, Adaptador, En vivo, Códigos, Consola, Viajes, Cargas,
                             Mantenimiento y Ajustes
```

Tecnología: Kotlin, Jetpack Compose (Material 3), Coroutines/Flow, Hilt, Room, WorkManager,
biblioteca Nordic Android BLE. Android 8.0 (API 26) o más nuevo.

## Compilar

Hace falta Android Studio, o el JDK 17+ y el SDK de Android.

```powershell
.\gradlew.bat assembleDebug
```

```powershell
.\gradlew.bat testDebugUnitTest
```

La APK queda en `app\build\outputs\apk\debug\app-debug.apk`. Para instalarla en el teléfono,
cópiala y ábrela (Android pide permitir "instalar apps de fuentes desconocidas"), o con el
teléfono conectado por USB:

```powershell
.\gradlew.bat installDebug
```

## Cómo se inicia el adaptador

1. `ATZ` reinicio, `ATE0` sin eco, `ATL0` sin saltos de línea, `ATS0` sin espacios, `ATH1` con
   cabeceras, `ATAT1` tiempos adaptativos, `ATSP0` protocolo automático.
2. `STDI` para identificar el aparato STN (si no responde, sigue igual).
3. `0100` para que el adaptador busque el protocolo del carro, y `ATDPN` para saber cuál encontró.
   Si el carro es CAN 11 bit a 500 k, se puede fijar con `ATSP6`.
4. `ATRV` para el voltaje de la batería de 12 V y `0902` para el VIN.

Las respuestas llegan en trozos por notificaciones BLE; la app junta el texto hasta el prompt `>`.

---

## Pasos pendientes

### Fase 0: preguntar al concesionario o distribuidor en RD

1. ¿El S08 2027 trae T-Box o SOUEAST Connect? (Pista: botón SOS en el techo.)
2. ¿Pueden activarlo en RD, aunque sea con la cuenta de otro país?
3. Si no, ¿pueden instalar el kit SOUEAST Connect?

Si se puede activar, las acciones remotas se hacen con el T-Box oficial y no hace falta la llave
de repuesto ni la fase 3.

### Cuando llegue el OBDLink CX

1. Conectarlo al S08 y probarlo con **Car Scanner**: anotar el protocolo, los datos estándar que
   responde y si los perfiles de Chery o Jetour muestran datos de la batería DM.
2. Ver sus servicios con **nRF Connect** (o en la pantalla Conexión de esta app). Anotar el
   servicio y las características de escritura y notificación, y ponerlos de primeros en
   `UuidCandidates.KNOWN` (`ble/GattSelector.kt`). Mientras tanto, la app los detecta sola.
3. Probar esta app en el carro: conexión, datos, códigos.

### Resto de la fase 1 (diagnóstico)

- [ ] Confirmar los UUIDs del OBDLink CX y fijarlos en el código.
- [x] Servicio en primer plano con reconexión automática al adaptador guardado.
- [ ] Arrancar la conexión al reiniciar el teléfono o al conectarse Android Auto.
- [ ] Datos de la batería DM por modo 22: porcentaje de carga, voltaje, corriente, temperatura y
      estado de salud. **Riesgo:** no son estándar. Hipótesis: como Soueast es del grupo Chery,
      podrían servir los DID de los híbridos Chery o Jetour. Si no, hay que descubrirlos con la
      consola (`ATSH7E4`, luego `22xxxx`) o registrando el tráfico mientras se anda, se carga y se
      apaga.
- [x] Viajes y cargas con Room: parte en eléctrico, kWh/100 km, L/100 km, ahorro frente a un carro
      de gasolina, y costo de carga en pesos según la distribuidora.
- [ ] Afinar viajes y cargas con el voltaje y la corriente reales de la batería DM (hoy se estiman
      con la caída del porcentaje y la capacidad que pongas en Ajustes).
- [x] Recordatorios de mantenimiento con notificaciones (WorkManager).
- [ ] Confirmar la capacidad útil de la batería del S08 DM y los intervalos de mantenimiento del manual.
- [ ] Firmar la APK con una llave propia para distribuirla (hoy es de depuración).
- [ ] Opcional: pantalla para Android Auto.

### Fase 2: ubicación (~3 semanas)

Firmware del módulo ESP32 4G con GPS y CAN, servidor (MQTT gestionado o Firebase) y
notificaciones FCM: movimiento, batería de 12 V baja, carga terminada. El módulo tiene que dormir
para no descargar la batería de 12 V.

### Fase 3: acciones remotas (~2–3 semanas más la instalación)

Solo si el T-Box no se puede activar. Relés sobre una llave de repuesto dentro del carro, puestos
por un instalador profesional. Corte de energía a la llave, PIN o huella en la app, y avisar al
seguro. Encender una DM es dejarla en READY con el aire prendido: falta comprobar si el control
del S08 tiene una secuencia de encendido remoto.

## Puntos delicados

- En carros chinos recientes el puerto OBD suele estar detrás de un *gateway*: es probable que
  `STMA` (escuchar todo el tráfico) no muestre nada y solo funcionen los pedidos de diagnóstico.
- Los protocolos que no son CAN (J1850, ISO 9141, KWP) no están soportados; un carro 2027 debería
  usar CAN.

## Descartado

- Instalar la APK oficial de otro país: la cuenta está atada al VIN y a los servidores de cada región.
- Ingeniería inversa de la API oficial: va contra los términos de uso y es frágil.
- BlueDriver: adaptador cerrado, no se puede usar desde una app propia.
