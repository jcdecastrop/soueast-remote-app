# Firmware del módulo 4G (fases 2 y 3)

Módulo propio que va escondido en el carro: reporta la ubicación y manda alertas por la red
celular. Si el T-Box no se puede activar, también abre, cierra y enciende el carro pulsando una
llave de repuesto con relés.

> **Sin probar en hardware.** Compila (PlatformIO, ESP32), pero no se ha instalado en el carro.
> La instalación eléctrica debe hacerla un profesional.

## Qué comprar

| Pieza | Para qué |
|---|---|
| **LilyGO T-SIM7600G-H** (ESP32 + módem LTE SIM7600G-H con GPS) | Cerebro, red celular y GPS |
| Antena LTE y antena GPS activa (suelen venir con la placa) | Señal |
| SIM de datos (Claro o Altice) con un plan pequeño | Internet del módulo |
| Convertidor 12 V → 5 V (3 A, con protección), fusible en línea de 2 A y un *fuse tap* | Energía desde la caja de fusibles |
| Divisor de voltaje 100 kΩ / 22 kΩ | Medir la batería de 12 V (pin 35) |
| MPU-6050 (opcional) | Despertar al sentir movimiento o golpes (pin 34) |
| **Solo fase 3:** módulo de 4 a 5 relés de 3.3 V (u optoacopladores) y una **llave de repuesto** | Pulsar los botones de la llave |
| Caja para imprimir en 3D (o una caja ABS IP65 comprada) y prensaestopas PG7 | Ver [`hardware/caja`](../hardware/caja/README.md) |

## Conexiones (por defecto en `config.example.h`)

| Señal | Pin ESP32 |
|---|---|
| 12 V (por el divisor) | 35 |
| Interrupción del MPU-6050 | 34 |
| Energía de la llave (relé) | 13 |
| Botón cerrar | 14 |
| Botón abrir | 15 |
| Botón baúl | 2 |
| Botón de encendido (si el control lo tiene) | 18 |

**La llave de repuesto no lleva pila.** El relé del pin 13 le da energía solo durante el comando
(unos 2 segundos). Así, con la llave escondida dentro del carro, nadie puede entrar y arrancarlo
con el sistema sin llave.

## Configurar y subir

1. Instala [PlatformIO](https://platformio.org/) (extensión de VS Code o `pip install platformio`).
2. Copia `include/config.example.h` como `include/config.h` y llena:
   - `APN` de tu operadora.
   - `FIREBASE_HOST`, `DEVICE_ID` (largo y aleatorio) y `DEVICE_KEY` (ver `firebase/README.md`).
   - Fase 3: `COMMAND_HMAC_KEY_HEX` (genérala en la app, en Ajustes del módulo → Generar clave),
     `REMOTE_ACTIONS_ENABLED 1` y, solo si se comprobó la secuencia del control,
     `REMOTE_START_ENABLED 1`.
3. **Certificado raíz.** Crea `include/root_ca.h` con el certificado raíz de Google Trust Services
   (GTS Root R1, de <https://pki.goog/repository/>):
   ```c
   #define ROOT_CA_PEM "-----BEGIN CERTIFICATE-----\n...\n-----END CERTIFICATE-----\n"
   ```
   Sin este archivo la conexión va cifrada pero sin verificar el servidor. Los comandos siguen
   protegidos por su firma, pero no lo instales así en el carro.
4. Compila y sube:
   ```powershell
   pio run -t upload
   ```
   ```powershell
   pio device monitor
   ```

`config.h` y `root_ca.h` están en `.gitignore`: nunca se suben al repositorio.

## Cómo funciona

- **Carro encendido** (12 V ≥ 13.2 V): reporta cada 30 s, guarda un punto del recorrido cada
  minuto y revisa comandos cada 10 s.
- **Carro apagado**: reporta cada 10 min y revisa comandos cada 20 s. Tras **2 horas** apagado
  duerme y despierta cada **15 min** (o al sentir movimiento) para reportar y revisar comandos.
  Mientras duerme, un comando puede tardar hasta 15 min en llegar; como los comandos vencen a los
  2 minutos, hay que repetirlo cuando el módulo despierte.
- **Alertas:** el carro se movió más de 150 m estando apagado, vibración con el carro apagado,
  batería de 12 V por debajo de 11.9 V y fin de carga (aproximado: el voltaje de 12 V vuelve a
  reposo después de 20 minutos alto con el carro quieto).
- **Comandos (fase 3):** cada uno trae `cmd`, `ts`, `nonce` y una firma HMAC-SHA256 de
  `"cmd|ts|nonce|DEVICE_ID"`. El módulo los rechaza si la firma no coincide, si tienen más de
  2 minutos, si ya los procesó o si el carro va a más de 3 km/h. Responde en `/acks/<id>`.

## Pruebas

La lógica pura (distancias, hora, mensaje firmado, reglas de comandos, fin de carga) está en
`lib/core` y tiene pruebas en `test/test_core`:

```powershell
pio test -e native
```

Hace falta un compilador de C++ para la PC (por ejemplo, MinGW en Windows). En la máquina donde
se escribió no había, así que **estas pruebas no se han corrido todavía**.

## Por confirmar en el carro

- Cómo se alimenta mejor el módulo (fusible con corriente permanente) y el consumo real dormido.
- Si el control del S08 DM tiene secuencia de encendido remoto y cuál es.
- Si el CAN del puerto OBD da algo útil detrás del gateway (el firmware no lo usa todavía).
