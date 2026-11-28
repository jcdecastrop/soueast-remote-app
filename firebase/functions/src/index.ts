// Funciones del S08 DM:
// - alertaNueva: cuando el módulo escribe una alerta, manda una notificación push (FCM) al dueño.
// - limpieza: una vez al día borra historial, alertas y comandos viejos.
import { initializeApp } from "firebase-admin/app";
import { getDatabase } from "firebase-admin/database";
import { getMessaging } from "firebase-admin/messaging";
import { onValueCreated } from "firebase-functions/v2/database";
import { onSchedule } from "firebase-functions/v2/scheduler";
import { logger } from "firebase-functions/v2";

initializeApp();

const titles: Record<string, string> = {
  movimiento: "El carro se movió",
  vibracion: "Movimiento detectado",
  bateria12v: "Batería de 12 V baja",
  carga: "Carga terminada",
};

export const alertaNueva = onValueCreated("/devices/{dev}/alerts/{id}", async (event) => {
  const alert = event.data.val() as { type?: string; msg?: string; lat?: number; lon?: number };
  const dev = event.params.dev;
  const db = getDatabase();

  const owner = (await db.ref(`owners/${dev}`).get()).val() as string | null;
  if (!owner) {
    logger.warn(`Alerta sin dueño para ${dev}`);
    return;
  }
  const tokens = Object.keys((await db.ref(`tokens/${owner}`).get()).val() ?? {});
  if (tokens.length === 0) return;

  const type = alert.type ?? "alerta";
  const result = await getMessaging().sendEachForMulticast({
    tokens,
    notification: { title: titles[type] ?? "Alerta del S08 DM", body: alert.msg ?? "" },
    data: {
      type,
      lat: String(alert.lat ?? ""),
      lon: String(alert.lon ?? ""),
    },
    android: { priority: "high", notification: { channelId: "alertas" } },
  });

  // Borra tokens que ya no sirven (app desinstalada, token renovado).
  await Promise.all(
    result.responses.map((r, i) =>
      !r.success && r.error?.code === "messaging/registration-token-not-registered"
        ? db.ref(`tokens/${owner}/${tokens[i]}`).remove()
        : Promise.resolve(),
    ),
  );
});

export const limpieza = onSchedule({ schedule: "every day 04:00", timeZone: "America/Santo_Domingo" }, async () => {
  const db = getDatabase();
  const devices = Object.keys((await db.ref("devices").get()).val() ?? {});
  const now = Date.now();
  const day = 24 * 3600 * 1000;
  const limits: Record<string, number> = { history: 30 * day, alerts: 90 * day, commands: day, acks: 7 * day };

  for (const dev of devices) {
    for (const [child, maxAge] of Object.entries(limits)) {
      const ref = db.ref(`devices/${dev}/${child}`);
      const snap = await ref.get();
      const updates: Record<string, null> = {};
      snap.forEach((item) => {
        const v = item.val() as { ts?: number };
        // Los comandos guardan ts en segundos; el resto, en milisegundos.
        const ts = child === "commands" ? (v.ts ?? 0) * 1000 : (v.ts ?? 0);
        if (now - ts > maxAge) updates[item.key as string] = null;
      });
      if (Object.keys(updates).length > 0) await ref.update(updates);
    }
  }
});
