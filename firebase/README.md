# Servidor en Firebase (fases 2 y 3)

El módulo 4G escribe su estado, recorrido y alertas en **Firebase Realtime Database**. La app lee
de ahí, y una **Cloud Function** manda las alertas al teléfono por **FCM**.

## 1. Crear el proyecto

1. En <https://console.firebase.google.com> crea un proyecto, por ejemplo `mi-s08`.
2. **Realtime Database** → Crear base de datos (en EE. UU.) → modo bloqueado.
3. **Authentication** → Método de acceso → activa **Anónimo**.
4. **Configuración del proyecto → Tus apps → Agregar app → Android**, con el paquete
   `com.s08companion.app`. No hace falta descargar `google-services.json`: copia de esa pantalla
   el **ID de la app**, la **clave de API**, el **ID del proyecto** y el **número del proyecto**.
5. Para las notificaciones, la función necesita el plan **Blaze** (pago por uso; el uso de un solo
   carro cabe en la capa gratuita, pero pide una tarjeta). Sin Blaze funciona todo menos los
   avisos push.

## 2. Datos iniciales en la base de datos

En la consola, Realtime Database → Datos, crea:

```
deviceKeys/
    <DEVICE_ID>: "<DEVICE_KEY>"     ← los mismos del config.h del firmware
owners/
    <DEVICE_ID>: "<tu uid>"         ← la app lo muestra en Ajustes del módulo
```

Para el `DEVICE_ID` y la `DEVICE_KEY`, usa textos largos y aleatorios. En PowerShell:

```powershell
-join ((1..32) | ForEach-Object { '{0:x}' -f (Get-Random -Maximum 16) })
```

## 3. Subir reglas y funciones

Con Node 20 y la CLI de Firebase:

```powershell
npm install -g firebase-tools
```

```powershell
firebase login
```

```powershell
firebase deploy --project mi-s08
```

Desde esta carpeta (`firebase/`), eso sube `database.rules.json` y las funciones de `functions/`.

## 4. Configurar la app

En la app: **Inicio → Ubicación y alertas → ⚙ (Ajustes del módulo)**. Pega los datos del paso 1,
la URL de la base de datos y el `DEVICE_ID`. Guarda, copia tu **uid** y ponlo en
`owners/<DEVICE_ID>` (paso 2). Cierra y abre la app.

Para la fase 3, toca **Generar clave**, cópiala a `COMMAND_HMAC_KEY_HEX` del firmware y guarda.

## Seguridad (resumen de las reglas)

- El módulo solo puede escribir si manda su `DEVICE_KEY`, que se compara con
  `deviceKeys/<id>`. Esa rama no la puede leer nadie desde fuera.
- Solo el dueño (`owners/<id>`) lee el estado, el recorrido y las alertas, y crea comandos.
- Los comandos son de solo creación y deben traer una firma de 64 caracteres. Quien los vea no
  puede falsificarlos: la clave HMAC solo está en el firmware y en la app (cifrada).
- `limpieza` borra a diario el recorrido de más de 30 días, las alertas de más de 90 días y los
  comandos viejos.

## Estructura

```
devices/<id>/status          último estado (ubicación, 12 V, encendido, durmiendo…)
devices/<id>/history/<push>  puntos del recorrido
devices/<id>/alerts/<push>   alertas (movimiento, vibracion, bateria12v, carga)
devices/<id>/commands/<push> comandos firmados de la app (fase 3)
devices/<id>/acks/<push>     respuesta del módulo a cada comando
tokens/<uid>/<token>         tokens FCM del teléfono
```
