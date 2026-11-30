// Lógica pura del módulo (sin hardware), para poder probarla en la PC con `pio test -e native`.
#pragma once

#include <stdint.h>
#include <string>

namespace s08 {

/** Distancia en metros entre dos coordenadas (fórmula de haversine). */
double distanceMeters(double lat1, double lon1, double lat2, double lon2);

/** Segundos desde 1970 (UTC) para una fecha y hora UTC. */
int64_t epochFromUtc(int year, int month, int day, int hour, int minute, int second);

/**
 * Mensaje que se firma con HMAC-SHA256 para cada comando de la app:
 * "<comando>|<ts en segundos>|<nonce>|<id del módulo>". La app arma el mismo texto.
 */
std::string commandMessage(const std::string& cmd, int64_t ts, const std::string& nonce, const std::string& deviceId);

/** Convierte bytes a hex en minúsculas. */
std::string toHex(const uint8_t* data, size_t len);

/** Compara dos textos en tiempo constante (para firmas). */
bool constantTimeEquals(const std::string& a, const std::string& b);

/** Comandos que entiende el módulo. */
enum class Command { Lock, Unlock, Trunk, Start, Stop, Unknown };
Command parseCommand(const std::string& name);

/** Por qué se rechaza un comando, o Ok. */
enum class Verdict { Ok, BadSignature, Expired, Replayed, Moving, Disabled, StartDisabled, Unknown };

struct CommandCheck {
    Command command;
    int64_t ts;          // hora del comando (segundos UTC)
    int64_t now;         // hora del módulo (segundos UTC)
    bool signatureOk;
    bool alreadySeen;    // id ya procesado
    double speedKmh;
    bool actionsEnabled;
    bool startEnabled;
};

/** Reglas de seguridad para ejecutar un comando: firma, vigencia de 2 minutos, sin repetir y carro quieto. */
Verdict checkCommand(const CommandCheck& c);

const char* verdictText(Verdict v);

/** Estado de energía según el voltaje de la batería de 12 V. */
struct PowerInput {
    float v12;
    float runningThreshold;
};
bool isRunning(const PowerInput& p);

/**
 * Detector de "carga terminada" (aproximado): con el carro apagado y quieto, el DC-DC mantiene
 * la batería de 12 V por encima de ~13.2 V mientras carga; cuando el voltaje vuelve a reposo
 * después de al menos 20 minutos alto, probablemente terminó la carga.
 */
class ChargeEndDetector {
public:
    /** Devuelve true una vez cuando detecta el fin de una carga. */
    bool update(uint32_t minutesNow, float v12, bool moving);
    bool charging() const { return highSince_ >= 0 && (lastMinute_ - highSince_) >= 20; }
private:
    int32_t highSince_ = -1;
    uint32_t lastMinute_ = 0;
};

}  // namespace s08
