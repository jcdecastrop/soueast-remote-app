// Pruebas de la lógica pura del módulo: `pio test -e native`
#include <unity.h>

#include "core.h"

using namespace s08;

void setUp() {}
void tearDown() {}

void test_distance() {
    // Santo Domingo: Parque Independencia → Malecón (~1.1 km)
    double d = distanceMeters(18.4719, -69.8923, 18.4625, -69.8930);
    TEST_ASSERT_DOUBLE_WITHIN(60.0, 1050.0, d);
    TEST_ASSERT_DOUBLE_WITHIN(0.01, 0.0, distanceMeters(18.5, -69.9, 18.5, -69.9));
}

void test_epoch() {
    TEST_ASSERT_EQUAL_INT64(0, epochFromUtc(1970, 1, 1, 0, 0, 0));
    TEST_ASSERT_EQUAL_INT64(1798416000LL, epochFromUtc(2026, 12, 28, 0, 0, 0));
    TEST_ASSERT_EQUAL_INT64(951782400LL, epochFromUtc(2000, 2, 29, 0, 0, 0));
}

void test_message_and_hex() {
    TEST_ASSERT_EQUAL_STRING("unlock|1798416000|abc123|dev1", commandMessage("unlock", 1798416000LL, "abc123", "dev1").c_str());
    const uint8_t b[] = {0x00, 0xAB, 0x0F};
    TEST_ASSERT_EQUAL_STRING("00ab0f", toHex(b, 3).c_str());
    TEST_ASSERT_TRUE(constantTimeEquals("abc", "abc"));
    TEST_ASSERT_FALSE(constantTimeEquals("abc", "abd"));
    TEST_ASSERT_FALSE(constantTimeEquals("abc", "abcd"));
}

void test_command_rules() {
    CommandCheck ok{Command::Unlock, 1000, 1030, true, false, 0.0, true, false};
    TEST_ASSERT_EQUAL(Verdict::Ok, checkCommand(ok));

    CommandCheck c = ok;
    c.signatureOk = false;
    TEST_ASSERT_EQUAL(Verdict::BadSignature, checkCommand(c));
    c = ok; c.now = 1000 + 300;
    TEST_ASSERT_EQUAL(Verdict::Expired, checkCommand(c));
    c = ok; c.alreadySeen = true;
    TEST_ASSERT_EQUAL(Verdict::Replayed, checkCommand(c));
    c = ok; c.speedKmh = 20;
    TEST_ASSERT_EQUAL(Verdict::Moving, checkCommand(c));
    c = ok; c.actionsEnabled = false;
    TEST_ASSERT_EQUAL(Verdict::Disabled, checkCommand(c));
    c = ok; c.command = Command::Start;
    TEST_ASSERT_EQUAL(Verdict::StartDisabled, checkCommand(c));
    c.startEnabled = true;
    TEST_ASSERT_EQUAL(Verdict::Ok, checkCommand(c));
    TEST_ASSERT_EQUAL(Command::Unknown, parseCommand("abrir"));
}

void test_charge_end() {
    ChargeEndDetector d;
    // 30 minutos con el DC-DC activo (13.8 V) y quieto, luego vuelve a 12.6 V
    for (uint32_t m = 0; m < 30; m++) TEST_ASSERT_FALSE(d.update(m, 13.8f, false));
    TEST_ASSERT_TRUE(d.charging());
    TEST_ASSERT_TRUE(d.update(31, 12.6f, false));
    // Un pico corto no cuenta como carga
    for (uint32_t m = 40; m < 45; m++) d.update(m, 13.8f, false);
    TEST_ASSERT_FALSE(d.update(46, 12.6f, false));
}

int main(int, char**) {
    UNITY_BEGIN();
    RUN_TEST(test_distance);
    RUN_TEST(test_epoch);
    RUN_TEST(test_message_and_hex);
    RUN_TEST(test_command_rules);
    RUN_TEST(test_charge_end);
    return UNITY_END();
}
