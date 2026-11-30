// Copia este archivo como config.h y pon tus datos. config.h no se sube al repositorio.
#pragma once

// ---------------------------------------------------------------- Red celular
// APN de la SIM. Claro RD suele usar "internet.ideasclaro.com.do"; Altice, "internet.altice.com.do".
// Confírmalo con tu operadora.
#define APN "internet.ideasclaro.com.do"
#define APN_USER ""
#define APN_PASS ""

// ---------------------------------------------------------------- Firebase
// Host de la Realtime Database, sin https:// ni barra final.
#define FIREBASE_HOST "tu-proyecto-default-rtdb.firebaseio.com"
// Identificador del módulo: largo y aleatorio (por ejemplo 32 caracteres hex).
#define DEVICE_ID "cambia-esto-por-un-id-aleatorio"
// Clave del módulo: la misma que pongas en /deviceKeys/<DEVICE_ID> en la base de datos.
#define DEVICE_KEY "cambia-esto-por-una-clave-larga"

// ---------------------------------------------------------------- Fase 3 (solo si no hay T-Box)
// Clave para firmar comandos (HMAC-SHA256), la misma que pongas en la app. 32 bytes en hex.
#define COMMAND_HMAC_KEY_HEX "0000000000000000000000000000000000000000000000000000000000000000"
// 1 para activar los relés sobre la llave de repuesto. 0 deja el módulo solo como localizador.
#define REMOTE_ACTIONS_ENABLED 0
// 1 solo si se comprobó que el control del S08 tiene secuencia de encendido remoto.
#define REMOTE_START_ENABLED 0

// ---------------------------------------------------------------- Pines (LilyGO T-SIM7600G-H)
#define PIN_MODEM_PWRKEY 4
#define PIN_MODEM_FLIGHT 25
#define PIN_MODEM_RX 26
#define PIN_MODEM_TX 27
#define PIN_MODEM_DTR 32
#define PIN_LED 12

// Voltaje de la batería de 12 V con divisor 100k/22k al pin ADC.
#define PIN_12V_ADC 35
#define V12_DIVIDER ((100.0f + 22.0f) / 22.0f)
#define V12_CALIBRATION 1.00f

// Acelerómetro (MPU-6050) con salida de interrupción para despertar al moverse. -1 si no hay.
#define PIN_MOTION_INT 34

// Relés (activos en alto) sobre la llave de repuesto.
#define PIN_FOB_POWER 13   // alimenta la llave solo durante un comando
#define PIN_BTN_LOCK 14
#define PIN_BTN_UNLOCK 15
#define PIN_BTN_TRUNK 2
#define PIN_BTN_START 18   // solo si REMOTE_START_ENABLED

// ---------------------------------------------------------------- Umbrales
#define V12_RUNNING 13.2f        // por encima: carro encendido (o cargando, con el DC-DC activo)
#define V12_LOW_ALERT 11.9f      // alerta de batería baja
#define V12_LOW_RECOVER 12.4f    // vuelve a alertar solo después de recuperarse
#define MOVE_ALERT_METERS 150.0f // distancia desde donde se estacionó para alertar movimiento
#define SLEEP_AFTER_OFF_MIN 120  // minutos con el carro apagado antes de empezar a dormir
#define SLEEP_WAKE_MIN 15        // cada cuánto despierta a reportar cuando duerme
