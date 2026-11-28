# Caja del módulo 4G (impresión 3D)

Caja de dos piezas, base y tapa, para el módulo 4G del carro: la LilyGO T-SIM7600G-H, el
convertidor de 12 V a 5 V y, si se usa la fase 3, el módulo de relés.

![Vista previa](vista_previa.png)

| Versión | Por fuera (sin orejas) | Archivos |
|---|---|---|
| **Con relés** (fases 2 y 3) | 145 × 130 × 45 mm | `stl/caja_base.stl`, `stl/caja_tapa.stl` |
| **Sin relés** (solo fase 2) | 145 × 100 × 45 mm | `stl/caja_base_sin_reles.stl`, `stl/caja_tapa_sin_reles.stl` |

> **Diseño sin probar con las piezas reales.** Las medidas de la LilyGO (111 × 33 × 20 mm) son las
> del manual, y las del módulo de relés (unos 75 × 55 mm) son típicas. Mide tus piezas antes de
> imprimir y, si hace falta, ajusta `MEDIDAS` en `generar_caja.py` (ver abajo).

## Qué trae

- **Base:**
  - **Piso:** ranuras en pares para fijar cada pieza con **amarras plásticas** (de hasta 4 mm de
    ancho). Así no hace falta saber dónde van los huecos de montaje de cada placa.
  - **Paredes largas:** rejillas de ventilación arriba, lejos de donde se junta el agua.
  - **Pared corta:** agujeros de 12.5 mm para **prensaestopas PG7**, que sellan el paso de los
    cables. Hay dos en la versión con relés (12 V de entrada y cables a la llave) y uno en la que
    no los tiene.
  - **Esquinas:** postes para tornillos **M3**. El hueco de 2.6 mm es para tornillo autorroscante;
    si prefieres insertos de calor, cambia `poste_agujero_d` a 4.0.
  - **Lados cortos:** orejas con agujero de 4.5 mm, para atornillar la caja o amarrarla al arnés
    del carro.
- **Tapa:** con una pestaña que la centra sobre la base. Va con 4 tornillos M3 × 8 mm.

## Cómo imprimirla

- **Material:** **PETG** o **ASA**. **No uses PLA:** dentro de un carro al sol pasa de 60 °C y el
  PLA se deforma.
- **Orientación:** la base con el piso sobre la cama; la tapa plana, con la pestaña hacia arriba.
- **Ajustes:**
  - Capa de 0.2 mm, 3 perímetros y 20 % de relleno.
  - Sin soportes: las rejillas y los agujeros son pequeños y salen bien sin ellos.
- **Tiempo aproximado:** unas 6 a 8 horas la base y 2 horas la tapa, según la impresora.
- **Si el rebanador avisa de errores en la malla:** cada pared es una pieza cerrada y se solapan un
  poco en las esquinas. Cura, PrusaSlicer, Bambu Studio y OrcaSlicer las unen solos. Si tu
  rebanador se queja, usa su opción de reparar.

## Cómo armarla

1. **Prensaestopas:** pásalos por los agujeros de la pared corta y apriétalos con su tuerca por
   dentro.
2. **LilyGO:** amárrala en la fila larga, junto a la pared con prensaestopas. El portapilas
   18650 de abajo queda apoyado en el piso. **No le pongas pila**: el módulo se alimenta del carro.
3. **Relés:** el módulo de relés tiene soldaduras por debajo, así que ponle una almohadilla de
   cinta doble cara de espuma antes de amarrarlo.
4. **Convertidor y piezas pequeñas:**
   - El convertidor de 12 V a 5 V va en el espacio de al lado de los relés, amarrado o con cinta
     doble cara.
   - El divisor de voltaje y el MPU-6050 van con cinta doble cara. **El MPU-6050 tiene que quedar
     bien pegado**, para que sienta las vibraciones del carro.
5. **Antenas:**
   - Las antenas van **dentro** de la caja: el plástico deja pasar la señal.
   - **GPS:** pega la antena GPS (el cuadrito de cerámica) por dentro de la tapa, con la cara de
     cerámica hacia afuera.
   - **LTE:** pégala en una pared, lejos de la placa.
6. **Dónde ponerla en el carro:**
   - Con la tapa mirando hacia el cielo, debajo de un plástico y **no** debajo de metal, para que
     el GPS tenga señal. Por ejemplo, detrás del tablero o debajo de la bandeja trasera.
   - Que no quede donde le dé el sol directo ni donde le pueda caer agua.

## Qué más comprar

| Pieza | Ejemplo en Amazon |
|---|---|
| Prensaestopas PG7 (cables de 3 a 6.5 mm) | [AMPELE, 20 unidades](https://www.amazon.com/AMPELE-Plastic-Waterproof-Adjustable-Connectors/dp/B08TCFM4C7) |
| Tornillos M3 × 8 mm autorroscantes (o insertos de calor M3) | En cualquier ferretería |
| Amarras plásticas pequeñas y cinta doble cara de espuma | En cualquier ferretería |

**Si prefieres no imprimir:** una caja comprada de ABS IP65 de unos 160 × 110 mm también sirve.
Por ejemplo, [esta de Raculety de 160 × 110 × 90 mm](https://us.amazon.com/clp/B09YD3C8WP), que ya
trae orejas. Los agujeros para los prensaestopas los abres con un taladro y una broca escalonada.

## Cambiar las medidas

Todas las medidas están en el diccionario `MEDIDAS` al principio de `generar_caja.py`. Después de
cambiarlas, vuelve a generar los archivos. Solo hace falta Python 3; Pillow solo se usa para la
vista previa.

```powershell
python generar_caja.py --vista
```

```powershell
python generar_caja.py --sin-reles --vista
```
