#include "core.h"

#include <math.h>

namespace s08 {

double distanceMeters(double lat1, double lon1, double lat2, double lon2) {
    const double r = 6371000.0;
    const double toRad = M_PI / 180.0;
    double dLat = (lat2 - lat1) * toRad;
    double dLon = (lon2 - lon1) * toRad;
    double a = sin(dLat / 2) * sin(dLat / 2) +
               cos(lat1 * toRad) * cos(lat2 * toRad) * sin(dLon / 2) * sin(dLon / 2);
    return 2 * r * atan2(sqrt(a), sqrt(1 - a));
}

int64_t epochFromUtc(int year, int month, int day, int hour, int minute, int second) {
    // Algoritmo "days from civil" de Howard Hinnant.
    year -= month <= 2;
    const int64_t era = (year >= 0 ? year : year - 399) / 400;
    const unsigned yoe = static_cast<unsigned>(year - era * 400);
    const unsigned doy = (153 * (month + (month > 2 ? -3 : 9)) + 2) / 5 + day - 1;
    const unsigned doe = yoe * 365 + yoe / 4 - yoe / 100 + doy;
    const int64_t days = era * 146097 + static_cast<int64_t>(doe) - 719468;
    return days * 86400 + hour * 3600 + minute * 60 + second;
}

std::string commandMessage(const std::string& cmd, int64_t ts, const std::string& nonce, const std::string& deviceId) {
    return cmd + "|" + std::to_string(ts) + "|" + nonce + "|" + deviceId;
}

std::string toHex(const uint8_t* data, size_t len) {
    static const char* digits = "0123456789abcdef";
    std::string out;
    out.reserve(len * 2);
    for (size_t i = 0; i < len; i++) {
        out.push_back(digits[data[i] >> 4]);
        out.push_back(digits[data[i] & 0x0F]);
    }
    return out;
}

bool constantTimeEquals(const std::string& a, const std::string& b) {
    if (a.size() != b.size()) return false;
    unsigned char diff = 0;
    for (size_t i = 0; i < a.size(); i++) diff |= static_cast<unsigned char>(a[i] ^ b[i]);
    return diff == 0;
}

Command parseCommand(const std::string& name) {
    if (name == "lock") return Command::Lock;
    if (name == "unlock") return Command::Unlock;
    if (name == "trunk") return Command::Trunk;
    if (name == "start") return Command::Start;
    if (name == "stop") return Command::Stop;
    return Command::Unknown;
}

Verdict checkCommand(const CommandCheck& c) {
    if (c.command == Command::Unknown) return Verdict::Unknown;
    if (!c.signatureOk) return Verdict::BadSignature;
    int64_t age = c.now - c.ts;
    if (age > 120 || age < -120) return Verdict::Expired;
    if (c.alreadySeen) return Verdict::Replayed;
    if (!c.actionsEnabled) return Verdict::Disabled;
    if (c.speedKmh > 3.0) return Verdict::Moving;
    if ((c.command == Command::Start || c.command == Command::Stop) && !c.startEnabled) return Verdict::StartDisabled;
    return Verdict::Ok;
}

const char* verdictText(Verdict v) {
    switch (v) {
        case Verdict::Ok: return "Hecho";
        case Verdict::BadSignature: return "Firma inválida";
        case Verdict::Expired: return "Comando vencido (revisa la hora del teléfono)";
        case Verdict::Replayed: return "Comando repetido";
        case Verdict::Moving: return "El carro se está moviendo";
        case Verdict::Disabled: return "Acciones remotas desactivadas en el módulo";
        case Verdict::StartDisabled: return "Encendido remoto desactivado en el módulo";
        case Verdict::Unknown: return "Comando desconocido";
    }
    return "?";
}

bool isRunning(const PowerInput& p) { return p.v12 >= p.runningThreshold; }

bool ChargeEndDetector::update(uint32_t minutesNow, float v12, bool moving) {
    lastMinute_ = minutesNow;
    if (moving) {
        highSince_ = -1;
        return false;
    }
    if (v12 >= 13.2f) {
        if (highSince_ < 0) highSince_ = static_cast<int32_t>(minutesNow);
        return false;
    }
    if (v12 < 12.9f && highSince_ >= 0) {
        bool wasLong = (minutesNow - static_cast<uint32_t>(highSince_)) >= 20;
        highSince_ = -1;
        return wasLong;
    }
    return false;
}

}  // namespace s08
