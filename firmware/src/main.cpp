// Módulo 4G del S08 DM: ubicación, alertas (fase 2) y acciones remotas con relés (fase 3).
//
// Qué hace:
// - Reporta ubicación GPS, velocidad y voltaje de 12 V a Firebase Realtime Database por HTTPS.
// - Alertas: el carro se movió estando apagado, batería de 12 V baja y carga terminada (aproximado).
// - Duerme para no descargar la batería de 12 V: tras 2 h apagado despierta cada 15 min.
// - Fase 3 (solo si REMOTE_ACTIONS_ENABLED): ejecuta comandos firmados con HMAC-SHA256 pulsando
//   los botones de una llave de repuesto con relés. La llave solo recibe energía durante el comando.
//
// No se ha probado en hardware. Revisa el README de esta carpeta antes de instalarlo.

#include <Arduino.h>
#include <ArduinoHttpClient.h>
#include <ArduinoJson.h>
#include <Preferences.h>
#include <SSLClient.h>
#include <TinyGsmClient.h>
#include <esp_sleep.h>
#include <mbedtls/md.h>

#include "config.h"
#include "core.h"

#define FW_VERSION "0.1.0"

#if __has_include("root_ca.h")
#include "root_ca.h"  // define ROOT_CA_PEM con el certificado raíz de Google (ver README)
#endif

HardwareSerial SerialAT(1);
TinyGsm modem(SerialAT);
TinyGsmClient gsm(modem, 0);
SSLClient secure(&gsm);
HttpClient http(secure, FIREBASE_HOST, 443);
Preferences prefs;

// Se conservan durante el sueño profundo.
RTC_DATA_ATTR double parkedLat = 0, parkedLon = 0;
RTC_DATA_ATTR bool parkedValid = false;
RTC_DATA_ATTR bool movedAlerted = false;
RTC_DATA_ATTR bool lowBatteryAlerted = false;
RTC_DATA_ATTR uint32_t offMinutes = 0;
RTC_DATA_ATTR uint32_t sleepCycles = 0;
RTC_DATA_ATTR s08::ChargeEndDetector chargeDetector;

struct Fix {
    bool valid = false;
    float lat = 0, lon = 0, speedKmh = 0, accuracy = 0;
    int sats = 0;
};

Fix lastFix;
float lastV12 = 0;
bool running = false;
uint32_t lastReportMs = 0, lastHistoryMs = 0, lastCommandsMs = 0, lastFixMs = 0, lastMinuteMs = 0;
String lastCommandKey;

// ---------------------------------------------------------------- Utilidades

float readV12() {
    uint32_t mv = 0;
    for (int i = 0; i < 8; i++) mv += analogReadMilliVolts(PIN_12V_ADC);
    return (mv / 8.0f) / 1000.0f * V12_DIVIDER * V12_CALIBRATION;
}

bool hexToBytes(const char* hex, uint8_t* out, size_t len) {
    if (strlen(hex) != len * 2) return false;
    for (size_t i = 0; i < len; i++) {
        char b[3] = {hex[2 * i], hex[2 * i + 1], 0};
        out[i] = static_cast<uint8_t>(strtoul(b, nullptr, 16));
    }
    return true;
}

std::string hmacHex(const std::string& message) {
    uint8_t key[32];
    if (!hexToBytes(COMMAND_HMAC_KEY_HEX, key, sizeof(key))) return "";
    uint8_t out[32];
    const mbedtls_md_info_t* info = mbedtls_md_info_from_type(MBEDTLS_MD_SHA256);
    mbedtls_md_hmac(info, key, sizeof(key), reinterpret_cast<const uint8_t*>(message.data()), message.size(), out);
    return s08::toHex(out, sizeof(out));
}

/** Hora UTC en segundos según la red celular. 0 si no se sabe. */
int64_t nowUtc() {
    int y, mo, d, h, mi, s;
    float tz;
    if (!modem.getNetworkTime(&y, &mo, &d, &h, &mi, &s, &tz)) return 0;
    if (y < 2024) return 0;
    return s08::epochFromUtc(y, mo, d, h, mi, s) - static_cast<int64_t>(tz * 3600);
}

// ---------------------------------------------------------------- Módem y red

void modemPowerOn() {
    pinMode(PIN_MODEM_FLIGHT, OUTPUT);
    digitalWrite(PIN_MODEM_FLIGHT, HIGH);
    pinMode(PIN_MODEM_PWRKEY, OUTPUT);
    digitalWrite(PIN_MODEM_PWRKEY, HIGH);
    delay(300);
    digitalWrite(PIN_MODEM_PWRKEY, LOW);
    SerialAT.begin(115200, SERIAL_8N1, PIN_MODEM_RX, PIN_MODEM_TX);
    delay(3000);
}

bool connectNetwork() {
    if (modem.isGprsConnected()) return true;
    Serial.println("Iniciando módem…");
    if (!modem.testAT(10000)) {
        modem.restart();
    }
    if (!modem.waitForNetwork(60000L)) {
        Serial.println("Sin red celular");
        return false;
    }
    if (!modem.gprsConnect(APN, APN_USER, APN_PASS)) {
        Serial.println("No se pudo conectar los datos (revisa el APN)");
        return false;
    }
#ifdef ROOT_CA_PEM
    secure.setCACert(ROOT_CA_PEM);
#else
    // Sin certificado raíz la conexión va cifrada pero sin verificar el servidor. Los comandos
    // siguen protegidos por su firma HMAC, pero pon root_ca.h antes de usarlo en el carro.
    secure.setInsecure();
#endif
    http.connectionKeepAlive();
    modem.enableGPS();
    return true;
}

// ---------------------------------------------------------------- Firebase (REST)

String path(const char* sub) { return String("/devices/") + DEVICE_ID + "/" + sub + ".json"; }

int fbSend(const char* method, const String& url, const String& body) {
    int code;
    if (strcmp(method, "PUT") == 0) {
        code = http.put(url, "application/json", body);
    } else {
        code = http.post(url, "application/json", body);
    }
    if (code == 0) code = http.responseStatusCode();
    http.skipResponseHeaders();
    String resp = http.responseBody();
    if (code < 200 || code >= 300) Serial.printf("Firebase %s %s → %d %s\n", method, url.c_str(), code, resp.c_str());
    return code;
}

void addCommon(JsonDocument& doc) {
    doc["ts"][".sv"] = "timestamp";
    doc["k"] = DEVICE_KEY;
}

void reportStatus() {
    JsonDocument doc;
    addCommon(doc);
    if (lastFix.valid) {
        doc["lat"] = lastFix.lat;
        doc["lon"] = lastFix.lon;
        doc["spd"] = lastFix.speedKmh;
        doc["acc"] = lastFix.accuracy;
        doc["sats"] = lastFix.sats;
    }
    doc["v12"] = roundf(lastV12 * 100) / 100;
    doc["running"] = running;
    doc["charging"] = chargeDetector.charging();
    doc["sleeping"] = sleepCycles > 0;
    doc["rssi"] = modem.getSignalQuality();
    doc["fw"] = FW_VERSION;
    doc["actions"] = REMOTE_ACTIONS_ENABLED == 1;
    String body;
    serializeJson(doc, body);
    fbSend("PUT", path("status"), body);
}

void reportHistory() {
    if (!lastFix.valid) return;
    JsonDocument doc;
    addCommon(doc);
    doc["lat"] = lastFix.lat;
    doc["lon"] = lastFix.lon;
    doc["spd"] = lastFix.speedKmh;
    String body;
    serializeJson(doc, body);
    fbSend("POST", path("history"), body);
}

void sendAlert(const char* type, const String& message) {
    Serial.printf("Alerta %s: %s\n", type, message.c_str());
    JsonDocument doc;
    addCommon(doc);
    doc["type"] = type;
    doc["msg"] = message;
    if (lastFix.valid) {
        doc["lat"] = lastFix.lat;
        doc["lon"] = lastFix.lon;
    }
    String body;
    serializeJson(doc, body);
    fbSend("POST", path("alerts"), body);
}

void sendAck(const String& id, bool ok, const char* message) {
    JsonDocument doc;
    addCommon(doc);
    doc["ok"] = ok;
    doc["msg"] = message;
    String body;
    serializeJson(doc, body);
    fbSend("PUT", String("/devices/") + DEVICE_ID + "/acks/" + id + ".json", body);
}

// ---------------------------------------------------------------- GPS

void updateFix() {
    float lat, lon, speedKnots = 0, alt, acc = 0;
    int vsat = 0, usat = 0, y, mo, d, h, mi, s;
    if (modem.getGPS(&lat, &lon, &speedKnots, &alt, &vsat, &usat, &acc, &y, &mo, &d, &h, &mi, &s)) {
        lastFix.valid = true;
        lastFix.lat = lat;
        lastFix.lon = lon;
        lastFix.speedKmh = speedKnots * 1.852f;
        lastFix.accuracy = acc;
        lastFix.sats = usat;
    }
}

// ---------------------------------------------------------------- Fase 3: relés

void press(int pin, uint32_t ms) {
    digitalWrite(PIN_FOB_POWER, HIGH);  // la llave solo tiene energía durante el comando
    delay(700);
    digitalWrite(pin, HIGH);
    delay(ms);
    digitalWrite(pin, LOW);
    delay(500);
    digitalWrite(PIN_FOB_POWER, LOW);
}

void execute(s08::Command c) {
    switch (c) {
        case s08::Command::Lock: press(PIN_BTN_LOCK, 400); break;
        case s08::Command::Unlock: press(PIN_BTN_UNLOCK, 400); break;
        case s08::Command::Trunk: press(PIN_BTN_TRUNK, 1500); break;
        case s08::Command::Start:
            // Secuencia por confirmar en el control del S08: cerrar y luego mantener el botón de encendido.
            press(PIN_BTN_LOCK, 400);
            delay(800);
            press(PIN_BTN_START, 2500);
            break;
        case s08::Command::Stop: press(PIN_BTN_START, 2500); break;
        case s08::Command::Unknown: break;
    }
}

/** Lee los comandos nuevos (claves posteriores a la última procesada) y los ejecuta si son válidos. */
void checkCommands() {
    String url = path("commands");
    if (lastCommandKey.length() > 0) {
        url += "?orderBy=%22%24key%22&startAt=%22" + lastCommandKey + "%22&limitToFirst=5";
    } else {
        url += "?orderBy=%22%24key%22&limitToLast=5";
    }
    int code = http.get(url);
    if (code == 0) code = http.responseStatusCode();
    http.skipResponseHeaders();
    String body = http.responseBody();
    if (code != 200 || body == "null") return;

    JsonDocument doc;
    if (deserializeJson(doc, body)) return;
    int64_t now = nowUtc();
    for (JsonPair kv : doc.as<JsonObject>()) {
        String id = kv.key().c_str();
        if (id <= lastCommandKey) continue;
        JsonObject cmd = kv.value().as<JsonObject>();
        std::string name = cmd["cmd"] | "";
        int64_t ts = cmd["ts"] | 0;
        std::string nonce = cmd["nonce"] | "";
        std::string sig = cmd["sig"] | "";

        s08::CommandCheck check{};
        check.command = s08::parseCommand(name);
        check.ts = ts;
        check.now = now;
        check.signatureOk = s08::constantTimeEquals(hmacHex(s08::commandMessage(name, ts, nonce, DEVICE_ID)), sig);
        check.alreadySeen = false;  // las claves de Firebase son crecientes: se procesan en orden una sola vez
        check.speedKmh = lastFix.valid ? lastFix.speedKmh : 0;
        check.actionsEnabled = REMOTE_ACTIONS_ENABLED == 1;
        check.startEnabled = REMOTE_START_ENABLED == 1;

        s08::Verdict v = s08::checkCommand(check);
        if (v == s08::Verdict::Ok) execute(check.command);
        sendAck(id, v == s08::Verdict::Ok, s08::verdictText(v));

        lastCommandKey = id;
        prefs.putString("lastCmd", lastCommandKey);
    }
}

// ---------------------------------------------------------------- Alertas

void checkAlerts() {
    bool moving = lastFix.valid && lastFix.speedKmh > 5;

    if (lastV12 > 5 && lastV12 < V12_LOW_ALERT && !running && !lowBatteryAlerted) {
        sendAlert("bateria12v", String("Batería de 12 V baja: ") + String(lastV12, 1) + " V");
        lowBatteryAlerted = true;
    } else if (lastV12 >= V12_LOW_RECOVER) {
        lowBatteryAlerted = false;
    }

    if (running) {
        parkedValid = false;
        movedAlerted = false;
    } else if (lastFix.valid) {
        if (!parkedValid) {
            parkedLat = lastFix.lat;
            parkedLon = lastFix.lon;
            parkedValid = true;
        } else if (!movedAlerted && s08::distanceMeters(parkedLat, parkedLon, lastFix.lat, lastFix.lon) > MOVE_ALERT_METERS) {
            sendAlert("movimiento", "El carro se movió estando apagado (¿grúa o robo?)");
            movedAlerted = true;
        }
    }

    if (chargeDetector.update(offMinutes, lastV12, moving)) {
        sendAlert("carga", "La carga parece haber terminado");
    }
}

// ---------------------------------------------------------------- Sueño

void goToSleep() {
    Serial.printf("Durmiendo %d min\n", SLEEP_WAKE_MIN);
    modem.gprsDisconnect();
    modem.poweroff();
    digitalWrite(PIN_MODEM_FLIGHT, LOW);
    sleepCycles++;
    esp_sleep_enable_timer_wakeup(static_cast<uint64_t>(SLEEP_WAKE_MIN) * 60ULL * 1000000ULL);
#if PIN_MOTION_INT >= 0
    esp_sleep_enable_ext0_wakeup(static_cast<gpio_num_t>(PIN_MOTION_INT), 1);
#endif
    esp_deep_sleep_start();
}

// ---------------------------------------------------------------- Arranque y ciclo

void setup() {
    Serial.begin(115200);
    pinMode(PIN_LED, OUTPUT);
    for (int pin : {PIN_FOB_POWER, PIN_BTN_LOCK, PIN_BTN_UNLOCK, PIN_BTN_TRUNK, PIN_BTN_START}) {
        pinMode(pin, OUTPUT);
        digitalWrite(pin, LOW);
    }
#if PIN_MOTION_INT >= 0
    pinMode(PIN_MOTION_INT, INPUT);
#endif
    prefs.begin("s08", false);
    lastCommandKey = prefs.getString("lastCmd", "");

    esp_sleep_wakeup_cause_t cause = esp_sleep_get_wakeup_cause();
    if (cause == ESP_SLEEP_WAKEUP_TIMER) offMinutes += SLEEP_WAKE_MIN;

    modemPowerOn();
    connectNetwork();

    lastV12 = readV12();
    running = s08::isRunning({lastV12, V12_RUNNING});

    // Despertó por el acelerómetro con el carro apagado: buscar GPS y avisar si se movió.
    if (cause == ESP_SLEEP_WAKEUP_EXT0 && !running) {
        uint32_t start = millis();
        while (millis() - start < 90000 && !lastFix.valid) {
            updateFix();
            delay(2000);
        }
        sendAlert("vibracion", "Se detectó movimiento o golpe con el carro apagado");
    }
}

void loop() {
    uint32_t now = millis();
    digitalWrite(PIN_LED, (now / 500) % 2);

    if (!connectNetwork()) {
        delay(10000);
        return;
    }

    lastV12 = readV12();
    bool wasRunning = running;
    running = s08::isRunning({lastV12, V12_RUNNING});
    if (running) {
        offMinutes = 0;
        sleepCycles = 0;
    }
    if (running != wasRunning) lastReportMs = 0;  // reporta enseguida al encender o apagar

    if (now - lastMinuteMs >= 60000) {
        lastMinuteMs = now;
        if (!running) offMinutes++;
    }

    if (now - lastFixMs >= 10000 || lastFixMs == 0) {
        lastFixMs = now;
        updateFix();
        checkAlerts();
    }

    uint32_t reportEvery = running ? 30000 : 600000;
    if (now - lastReportMs >= reportEvery || lastReportMs == 0) {
        lastReportMs = now;
        reportStatus();
    }
    if (running && now - lastHistoryMs >= 60000) {
        lastHistoryMs = now;
        reportHistory();
    }
    if (now - lastCommandsMs >= (running ? 10000 : 20000) || lastCommandsMs == 0) {
        lastCommandsMs = now;
        checkCommands();
    }

    // Tras un ciclo despierto por el temporizador, vuelve a dormir enseguida.
    bool wokeToReport = sleepCycles > 0 && now > 120000;
    if (!running && (offMinutes >= SLEEP_AFTER_OFF_MIN || wokeToReport)) {
        reportStatus();
        goToSleep();
    }
    delay(1000);
}
