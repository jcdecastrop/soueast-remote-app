# S08 Companion

App Android para el **Soueast S08 DM (híbrido enchufable), modelo 2027**, en República Dominicana.

La app oficial (SOUEAST Connect) no está disponible en RD. Esta app usa hardware propio para dar
diagnóstico, ubicación con alertas y acciones remotas.

> **Estado (v0.3.0):** el software de las tres fases está escrito y compila: la app (con Android
> Auto), el firmware del módulo ESP32 4G y el servidor en Firebase. **Nada se ha probado todavía
> con el carro, el OBDLink CX ni el módulo**: todo está probado con pruebas automáticas y en el
> emulador con el modo demo. Ver [Bloqueos](#bloqueos-lo-que-depende-de-ti).

| Parte | Carpeta | Estado |
|---|---|---|
| App Android | `app/` | Compila, 36 pruebas, probada en emulador con el modo demo |
| Firmware del módulo 4G | [`firmware/`](firmware/README.md) | Compila (ESP32); pruebas de lógica escritas sin correr |
| Servidor (reglas, alertas push) | [`firebase/`](firebase/README.md) | Compila; sin desplegar |
| Caja del módulo (impresión 3D) | [`hardware/caja/`](hardware/caja/README.md) | STL generados; sin imprimir ni probar con las piezas |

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
| **Batería AV** | Señales propias del DM (módulo + DID + fórmula, por ejemplo `S16(A,B)/10`) leídas en vivo. Con señales de voltaje y corriente, los viajes miden kWh reales. |
| **Explorador de DIDs** | Recorre DIDs por módulo (solo pedidos 22), guarda fotos *andando*, *cargando* y *apagado*, muestra qué bytes cambian y exporta CSV. Sirve para descubrir los datos de la batería DM en el carro. |
| **Ubicación y alertas** | Mapa (OpenStreetMap, oscuro en tema oscuro) con la posición y el recorrido del módulo 4G, estado (12 V, encendido, durmiendo) y alertas: se movió estando apagado, vibración, 12 V baja y carga terminada. Notificaciones push. |
| **Controles remotos** | Abrir, cerrar, baúl, encender y apagar por el módulo 4G con relés, **solo si no hay T-Box**. Confirmación, huella o PIN y comando firmado (HMAC-SHA256). |
| **Ajustes** | Tema **Sistema** (por defecto), **Claro** u **Oscuro**; conexión automática; distribuidora y precio del kWh; precio de la gasolina; carro de referencia; capacidad de la batería y eficiencia de carga. **Ajustes del módulo**: datos de Firebase, id del módulo, clave de comandos y "el carro tiene T-Box". |
| **Android Auto** | Estado del carro (batería, velocidad y viaje, 12 V, luz de falla) y códigos de falla en la pantalla del S08. Sin probar. |

**En segundo plano:** al conectar, un servicio en primer plano mantiene la conexión con la
pantalla apagada, graba viajes y cargas y muestra el estado en una notificación. Con la
*conexión automática* activa, la app espera al adaptador guardado y se conecta sola al encender
el carro, al encender el teléfono o al abrir Android Auto.

**Diseño:** minimalista, casi monocromático y con un solo color de acento, con números grandes y
tarjetas suaves, inspirado en el estilo de las apps de carros eléctricos modernas. La ilustración
es un **S08 DM negro visto de frente**, con sus rasgos: parrilla grande con barras cromadas
horizontales, faros verticales con luz de día en "L", tomas laterales en "C", toma inferior ancha
con labio cromado y placa "S08 DM". Está dibujada en código (`ui/components/CarIllustration.kt`),
sin fotos ni el logo de la marca, y enciende las luces cuando el adaptador está conectado. El
ícono de la app usa el mismo frente.

**Modo demo:** en Inicio, **Probar en modo demo** (o *Modo demo* en la pantalla Adaptador) usa un
adaptador ELM327 simulado (`obd/demo/SimulatedElmTransport.kt`) y carga viajes, cargas y
señales de batería de ejemplo marcados *Demo*. También simula el módulo 4G: mapa en Santo
Domingo, alertas y respuestas a los controles. Sirve para probar la app en el teléfono sin el
carro, o en el emulador.
Al tocar **Salir**, los datos del demo se borran; los datos reales nunca se mezclan con ellos.

| Inicio (oscuro) | Viajes | Cargas | Mantenimiento |
|---|---|---|---|
| ![](docs/capturas/oscuro-2-inicio.png) | ![](docs/capturas/oscuro-8-viajes.png) | ![](docs/capturas/oscuro-9-cargas.png) | ![](docs/capturas/oscuro-10-mantenimiento.png) |

| Batería AV | Explorador | Ubicación | Controles |
|---|---|---|---|
| ![](docs/capturas/oscuro-11-bateria.png) | ![](docs/capturas/oscuro-13-explorador-cambios.png) | ![](docs/capturas/oscuro-14-ubicacion.png) | ![](docs/capturas/oscuro-16-controles.png) |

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
| Ubicación y alertas | Módulo propio **LilyGO T-SIM7600G-H** (ESP32 + LTE + GPS) → Firebase → FCM. Lista de compras en [`firmware/README.md`](firmware/README.md) | Fase 2, por comprar |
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
- Las acciones remotas (fase 3) no pasan por el OBD: el módulo pulsa una llave de repuesto con
  relés. Cada comando pide huella o PIN, va firmado con HMAC-SHA256 y el módulo lo rechaza si la
  firma no coincide, si tiene más de 2 minutos, si se repite o si el carro se mueve. La llave solo
  recibe energía durante el comando.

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
├── domain/              Lógica pura y probada: viajes, cargas, costos, mantenimiento,
│                        fórmulas de DIDs, comparación de fotos y firma de comandos
├── data/                Room (viajes, cargas, fotos de DIDs, señales) y ajustes del vehículo
├── service/             Servicio en primer plano, grabador de viajes, recordatorios, demo,
│                        arranque al encender el teléfono
├── cloud/               Firebase (módulo 4G): estado, recorrido, alertas, comandos y FCM
├── auto/                Android Auto (Car App Library)
└── ui/
    ├── theme/               Paleta clara y oscura, tipografía y preferencia de tema
    ├── components/          Ilustración del carro, botones, tarjetas y filas
    └── screens/             Inicio, Adaptador, En vivo, Códigos, Consola, Viajes, Cargas,
                             Mantenimiento, Batería AV, Explorador, Ubicación, Controles,
                             Ajustes y Ajustes del módulo
firmware/                Módulo ESP32 4G (PlatformIO): GPS, alertas, sueño, relés
firebase/                Reglas de la base de datos y funciones (alertas push, limpieza)
hardware/caja/           Caja para imprimir en 3D (STL y generador en Python)
```

Tecnología: Kotlin, Jetpack Compose (Material 3), Coroutines/Flow, Hilt, Room, WorkManager,
biblioteca Nordic Android BLE, Car App Library, Firebase (Realtime Database, Auth, FCM),
osmdroid, Biometric. Android 8.0 (API 26) o más nuevo. Firmware: ESP32 con Arduino, TinyGSM y
ArduinoJson. Servidor: Cloud Functions en TypeScript.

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

## Bloqueos: lo que depende de ti

El código está; para terminar hace falta:

1. **Fase 0, el concesionario.** Preguntar si el S08 2027 trae T-Box o SOUEAST Connect (pista:
   botón SOS en el techo), si lo pueden activar en RD y, si no, si pueden instalar el kit. Si se
   activa, marca "El carro tiene T-Box activo" en Ajustes del módulo y la fase 3 queda apagada.
2. **El OBDLink CX en el carro.**
   - Probar conexión, datos y códigos, y anotar los UUIDs del CX en `UuidCandidates.KNOWN`
     (`ble/GattSelector.kt`).
   - Con el **explorador de DIDs**, tomar fotos andando, cargando y apagado para descubrir carga,
     voltaje, corriente y temperatura de la batería DM, y crear las señales.
   - Confirmar en la ficha la capacidad útil de la batería y en el manual los intervalos de
     mantenimiento.
3. **Comprar el módulo 4G** (lista en [`firmware/README.md`](firmware/README.md)) y una SIM de
   datos, y que un **instalador** lo conecte. Para la fase 3, además, una llave de repuesto y los
   relés, y comprobar si el control tiene secuencia de encendido remoto.
4. **Crear el proyecto de Firebase** (gratis; las alertas push necesitan el plan Blaze de pago por
   uso). Pasos en [`firebase/README.md`](firebase/README.md).
5. **Android Auto:** activar el modo desarrollador de Android Auto y "Fuentes desconocidas" para
   que aparezca una app instalada fuera de Play Store.

## Pendientes de software (menores)

- [ ] Correr las pruebas del firmware (`pio test -e native`); hace falta un compilador de C++ en la PC.
- [ ] Firmar la APK con una llave propia para distribuirla (hoy es de depuración).
- [ ] Usar el CAN del puerto OBD en el firmware si el gateway deja ver algo útil.

## Puntos delicados

- En carros chinos recientes el puerto OBD suele estar detrás de un *gateway*: es probable que
  `STMA` (escuchar todo el tráfico) no muestre nada y solo funcionen los pedidos de diagnóstico.
- Los protocolos que no son CAN (J1850, ISO 9141, KWP) no están soportados; un carro 2027 debería
  usar CAN.

## Descartado

- Instalar la APK oficial de otro país: la cuenta está atada al VIN y a los servidores de cada región.
- Ingeniería inversa de la API oficial: va contra los términos de uso y es frágil.
- BlueDriver: adaptador cerrado, no se puede usar desde una app propia.
