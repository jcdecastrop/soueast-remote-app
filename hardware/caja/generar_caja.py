"""
Genera la caja del módulo 4G para imprimir en 3D: base y tapa en STL.

Solo usa la biblioteca estándar de Python (y Pillow, opcional, para la vista previa).

    python generar_caja.py                # con espacio para los relés (fase 3)
    python generar_caja.py --sin-reles    # más corta, solo fase 2
    python generar_caja.py --vista        # además, dibuja vista_previa.png

Todas las medidas están en milímetros, en el diccionario MEDIDAS. Si tus piezas miden distinto,
cámbialas ahí y vuelve a generar.

Cómo está hecha: cada pared, el piso y la tapa son placas planas con agujeros (redondos o
rectangulares), y cada una es una malla cerrada. Las placas se tocan o se solapan un poco en las
esquinas; los rebanadores (Cura, PrusaSlicer, Bambu Studio, OrcaSlicer) las unen solos.
"""

import argparse
import math
import struct
from pathlib import Path

MEDIDAS = {
    "pared": 2.4,          # grosor de las paredes
    "piso": 2.4,           # grosor del piso
    "tapa": 2.4,           # grosor de la tapa
    "largo": 140.0,        # largo interior (eje X)
    "ancho_reles": 125.0,  # ancho interior con el compartimento de relés (eje Y)
    "ancho_sin_reles": 95.0,
    "alto": 40.0,          # alto interior
    "fila_placa": 55.0,    # ancho de la fila de la LilyGO (111 x 33 x 20 mm según el manual)
    "poste_d": 9.0,        # postes de las esquinas para los tornillos de la tapa
    "poste_agujero_d": 2.6,  # para tornillo M3 autorroscante (4.0 si usas insertos de calor)
    "tapa_agujero_d": 3.4,   # paso de tornillo M3
    "prensaestopa_d": 12.5,  # agujero para prensaestopa PG7
    "oreja_agujero_d": 4.5,  # orejas para atornillar o amarrar la caja al carro
    "holgura_tapa": 0.4,
    "segmentos": 16,       # segmentos por cuarto de círculo
}

MARGEN = 1.0  # espacio mínimo entre un agujero redondo y lo que lo rodea


# --------------------------------------------------------------------------- Mallas


class Malla:
    def __init__(self):
        self.tris = []

    def agregar(self, otra):
        self.tris.extend(otra.tris)
        return self

    def guardar_stl(self, ruta, nombre):
        with open(ruta, "wb") as f:
            f.write(nombre.encode("ascii")[:80].ljust(80, b" "))
            f.write(struct.pack("<I", len(self.tris)))
            for a, b, c in self.tris:
                n = normal(a, b, c)
                f.write(struct.pack("<12fH", *n, *a, *b, *c, 0))


def normal(a, b, c):
    ux, uy, uz = b[0] - a[0], b[1] - a[1], b[2] - a[2]
    vx, vy, vz = c[0] - a[0], c[1] - a[1], c[2] - a[2]
    nx, ny, nz = uy * vz - uz * vy, uz * vx - ux * vz, ux * vy - uy * vx
    m = math.sqrt(nx * nx + ny * ny + nz * nz) or 1.0
    return nx / m, ny / m, nz / m


def _clave(p):
    return (round(p[0], 4), round(p[1], 4))


def placa(x0, y0, x1, y1, agujeros, grosor, transformar):
    """
    Placa rectangular con agujeros, extruida `grosor` en su eje local W, y llevada a 3D con
    `transformar(u, v, w) -> (x, y, z)`.

    Agujeros: ("c", cx, cy, r) redondo, o ("r", ax0, ay0, ax1, ay1) rectangular. No deben tocarse.
    Se parte en una cuadrícula que pasa por los bordes de cada agujero (y por el centro de los
    redondos), así las celdas vecinas comparten exactamente los mismos vértices y la malla queda
    cerrada.
    """
    n = MEDIDAS["segmentos"]
    xs, ys = {x0, x1}, {y0, y1}
    for h in agujeros:
        if h[0] == "c":
            _, cx, cy, r = h
            assert x0 < cx - r - MARGEN and cx + r + MARGEN < x1, "agujero fuera de la placa (x)"
            assert y0 < cy - r - MARGEN and cy + r + MARGEN < y1, "agujero fuera de la placa (y)"
            xs |= {cx - r - MARGEN, cx, cx + r + MARGEN}
            ys |= {cy - r - MARGEN, cy, cy + r + MARGEN}
        else:
            _, ax0, ay0, ax1, ay1 = h
            assert x0 < ax0 < ax1 < x1 and y0 < ay0 < ay1 < y1, "ranura fuera de la placa"
            xs |= {ax0, ax1}
            ys |= {ay0, ay1}
    xs, ys = sorted(xs), sorted(ys)

    tapa = []  # triángulos 2D en sentido antihorario
    for i in range(len(xs) - 1):
        for j in range(len(ys) - 1):
            a, b, c, d = xs[i], ys[j], xs[i + 1], ys[j + 1]
            mx, my = (a + c) / 2, (b + d) / 2
            poligono = None
            hueco = False
            for h in agujeros:
                if h[0] == "r":
                    if h[1] <= mx <= h[3] and h[2] <= my <= h[4]:
                        hueco = True
                elif abs(mx - h[1]) <= h[3] + MARGEN and abs(my - h[2]) <= h[3] + MARGEN:
                    poligono = _cuarto(a, b, c, d, h, n)
            if hueco:
                continue
            if poligono is None:
                poligono = [(a, b), (c, b), (c, d), (a, d)]
            v0 = poligono[0]
            for k in range(1, len(poligono) - 1):
                tapa.append((v0, poligono[k], poligono[k + 1]))

    # Bordes que usa un solo triángulo: son el contorno exterior y el de los agujeros.
    cuenta = {}
    for t in tapa:
        for k in range(3):
            p, q = t[k], t[(k + 1) % 3]
            cuenta.setdefault(frozenset((_clave(p), _clave(q))), []).append((p, q))
    m = Malla()
    voltear = _determinante(transformar) < 0

    def tri(p, q, r):
        if voltear:
            q, r = r, q
        m.tris.append((p, q, r))

    for p, q, r in tapa:
        tri(transformar(p[0], p[1], 0), transformar(r[0], r[1], 0), transformar(q[0], q[1], 0))
        tri(transformar(p[0], p[1], grosor), transformar(q[0], q[1], grosor), transformar(r[0], r[1], grosor))
    for usos in cuenta.values():
        if len(usos) != 1:
            continue
        p, q = usos[0]  # en el sentido del triángulo: el sólido queda a la izquierda
        a0, b0 = transformar(p[0], p[1], 0), transformar(q[0], q[1], 0)
        a1, b1 = transformar(p[0], p[1], grosor), transformar(q[0], q[1], grosor)
        tri(a0, b0, b1)
        tri(a0, b1, a1)
    return m


def _cuarto(a, b, c, d, h, n):
    """Celda que contiene un cuarto de agujero redondo: polígono que se puede abanicar desde v0."""
    _, cx, cy, r = h
    # La esquina de la celda opuesta al centro del agujero.
    ex = a if abs(a - cx) > abs(c - cx) else c
    ey = b if abs(b - cy) > abs(d - cy) else d
    assert abs(abs(ex - cx) - (r + MARGEN)) < 1e-6 and abs(abs(ey - cy) - (r + MARGEN)) < 1e-6, \
        "otra línea de la cuadrícula cruza un agujero redondo: sepáralos más"
    sx = 1 if ex > cx else -1
    sy = 1 if ey > cy else -1
    # Arco del cuarto de círculo, del punto en el eje Y al punto en el eje X.
    arco = [(cx + sx * r * math.sin(t), cy + sy * r * math.cos(t)) for t in (k * math.pi / 2 / n for k in range(n + 1))]
    poligono = [(ex, ey), (cx, ey)] + arco + [(ex, cy)]
    # Que quede antihorario.
    area = sum(poligono[k][0] * poligono[(k + 1) % len(poligono)][1] - poligono[(k + 1) % len(poligono)][0] * poligono[k][1] for k in range(len(poligono)))
    if area < 0:
        poligono = [poligono[0]] + poligono[1:][::-1]
    return poligono


def _determinante(transformar):
    o = transformar(0, 0, 0)
    cols = [[transformar(*e)[i] - o[i] for i in range(3)] for e in ((1, 0, 0), (0, 1, 0), (0, 0, 1))]
    (a, b, c), (d, e, f), (g, h, i) = cols
    return a * (e * i - f * h) - b * (d * i - f * g) + c * (d * h - e * g)


def caja_xy(x0, y0, z0, x1, y1, z1, agujeros=()):
    return placa(x0, y0, x1, y1, list(agujeros), z1 - z0, lambda u, v, w: (u, v, z0 + w))


def placa_xz(x0, z0, x1, z1, y0, y1, agujeros=()):
    return placa(x0, z0, x1, z1, list(agujeros), y1 - y0, lambda u, v, w: (u, y0 + w, v))


def placa_yz(y0, z0, y1, z1, x0, x1, agujeros=()):
    return placa(y0, z0, y1, z1, list(agujeros), x1 - x0, lambda u, v, w: (x0 + w, u, v))


def anillo(cx, cy, z0, z1, r_ext, r_int):
    """Poste hueco (tubo)."""
    m = Malla()
    pasos = MEDIDAS["segmentos"] * 4
    for k in range(pasos):
        t0, t1 = 2 * math.pi * k / pasos, 2 * math.pi * (k + 1) / pasos
        e0 = (cx + r_ext * math.cos(t0), cy + r_ext * math.sin(t0))
        e1 = (cx + r_ext * math.cos(t1), cy + r_ext * math.sin(t1))
        i0 = (cx + r_int * math.cos(t0), cy + r_int * math.sin(t0))
        i1 = (cx + r_int * math.cos(t1), cy + r_int * math.sin(t1))
        for z, arriba in ((z0, False), (z1, True)):
            q = [(*e0, z), (*e1, z), (*i1, z), (*i0, z)]
            if not arriba:
                q = q[::-1]
            m.tris += [(q[0], q[1], q[2]), (q[0], q[2], q[3])]
        m.tris += [((*e0, z0), (*e1, z0), (*e1, z1)), ((*e0, z0), (*e1, z1), (*e0, z1))]
        m.tris += [((*i0, z0), (*i1, z1), (*i1, z0)), ((*i0, z0), (*i0, z1), (*i1, z1))]
    return m


# --------------------------------------------------------------------------- Caja


def construir(con_reles=True):
    M = MEDIDAS
    t, f, h = M["pared"], M["piso"], M["alto"]
    L = M["largo"]
    W = M["ancho_reles"] if con_reles else M["ancho_sin_reles"]
    Lo, Wo, Ho = L + 2 * t, W + 2 * t, f + h
    rp = M["poste_d"] / 2
    postes = [(t + rp, t + rp), (Lo - t - rp, t + rp), (Lo - t - rp, Wo - t - rp), (t + rp, Wo - t - rp)]

    # Ranuras para amarras plásticas en el piso (4.5 x 2.2 mm), en pares a los lados de cada pieza.
    def par(x, y, separacion):
        return [("r", x - 2.25, y - separacion / 2 - 1.1, x + 2.25, y - separacion / 2 + 1.1),
                ("r", x - 2.25, y + separacion / 2 - 1.1, x + 2.25, y + separacion / 2 + 1.1)]

    ranuras = []
    y_placa = t + M["fila_placa"] / 2
    for x in (30, 75, 120):
        ranuras += par(t + x, y_placa, 50)        # LilyGO
    y2 = t + M["fila_placa"] + (W - M["fila_placa"]) / 2
    if con_reles:
        for x in (20, 60):
            ranuras += par(t + x, y2, 62)         # módulo de relés (~75 x 55)
        ranuras += par(t + 114, y2, 36)           # convertidor 12 V → 5 V
    else:
        for x in (45, 95):
            ranuras += par(t + x, y2, 30)         # convertidor 12 V → 5 V

    base = Malla()
    base.agregar(caja_xy(0, 0, 0, Lo, Wo, f, ranuras))

    # Paredes largas con ventilación arriba (ranuras verticales, lejos del agua del piso).
    rejillas = []
    x = 30.0
    while x + 3 <= Lo - 30:
        rejillas.append(("r", x, Ho - 22, x + 3, Ho - 8))
        x += 8
    base.agregar(placa_xz(0, 0, Lo, Ho, 0, t, rejillas))
    base.agregar(placa_xz(0, 0, Lo, Ho, Wo - t, Wo, rejillas))

    # Pared corta izquierda: dos prensaestopas (12 V de entrada y cables de la llave).
    rg = M["prensaestopa_d"] / 2
    zg = f + 18
    glands = [("c", Wo * 0.3, zg, rg), ("c", Wo * 0.7, zg, rg)] if con_reles else [("c", Wo * 0.5, zg, rg)]
    base.agregar(placa_yz(t - 0.01, 0, Wo - t + 0.01, Ho, 0, t, glands))
    base.agregar(placa_yz(t - 0.01, 0, Wo - t + 0.01, Ho, Lo - t, Lo))

    for cx, cy in postes:
        base.agregar(anillo(cx, cy, 0, Ho, rp, M["poste_agujero_d"] / 2))

    # Orejas a los lados cortos, al nivel del piso.
    ro = M["oreja_agujero_d"] / 2
    for signo in (-1, 1):
        x_borde = 0 if signo < 0 else Lo
        xa, xb = (x_borde - 16, x_borde + 0.5) if signo < 0 else (x_borde - 0.5, x_borde + 16)
        base.agregar(caja_xy(xa, Wo / 2 - 15, 0, xb, Wo / 2 + 15, 3, [("c", x_borde + signo * 8, Wo / 2, ro)]))

    # Tapa (se imprime así, plana, con la pestaña hacia arriba).
    tp = M["tapa"]
    tapa = Malla()
    tapa.agregar(caja_xy(0, 0, 0, Lo, Wo, tp, [("c", cx, cy, M["tapa_agujero_d"] / 2) for cx, cy in postes]))
    g = M["holgura_tapa"]
    e = 1.6  # grosor de la pestaña que centra la tapa
    hp = 4.0
    d = t + rp * 2 + 2  # la pestaña se corta antes de los postes
    tapa.agregar(caja_xy(d, t + g, tp - 0.01, Lo - d, t + g + e, tp + hp))
    tapa.agregar(caja_xy(d, Wo - t - g - e, tp - 0.01, Lo - d, Wo - t - g, tp + hp))
    tapa.agregar(caja_xy(t + g, d, tp - 0.01, t + g + e, Wo - d, tp + hp))
    tapa.agregar(caja_xy(Lo - t - g - e, d, tp - 0.01, Lo - t - g, Wo - d, tp + hp))

    return base, tapa, (Lo, Wo, Ho)


# --------------------------------------------------------------------------- Vista previa


def vista_previa(piezas, ruta):
    from PIL import Image, ImageDraw, ImageFont

    ancho, alto = 1600, 900
    img = Image.new("RGB", (ancho, alto), (245, 246, 248))
    dib = ImageDraw.Draw(img)
    try:
        fuente = ImageFont.truetype("arial.ttf", 30)
    except OSError:
        fuente = ImageFont.load_default()
    ang = math.radians(35)
    ele = math.radians(30)
    luz = normalizar((-0.4, -0.7, 0.9))

    def proyectar(p, ox, oy, s):
        x, y, z = p
        u = x * math.cos(ang) - y * math.sin(ang)
        v = (x * math.sin(ang) + y * math.cos(ang)) * math.sin(ele) - z * math.cos(ele)
        prof = (x * math.sin(ang) + y * math.cos(ang)) * math.cos(ele) + z * math.sin(ele)
        return ox + u * s, oy + v * s, prof

    for malla, ox, oy, s, color, titulo in piezas:
        caras = []
        for a, b, c in malla.tris:
            n = normal(a, b, c)
            pa, pb, pc = proyectar(a, ox, oy, s), proyectar(b, ox, oy, s), proyectar(c, ox, oy, s)
            # Quitar las caras que miran hacia atrás.
            area = (pb[0] - pa[0]) * (pc[1] - pa[1]) - (pc[0] - pa[0]) * (pb[1] - pa[1])
            if area >= 0:
                continue
            brillo = 0.45 + 0.55 * max(0.0, n[0] * luz[0] + n[1] * luz[1] + n[2] * luz[2])
            caras.append(((pa[2] + pb[2] + pc[2]) / 3, [pa[:2], pb[:2], pc[:2]], tuple(int(k * brillo) for k in color)))
        caras.sort(key=lambda c: c[0])
        for _, pts, col in caras:
            dib.polygon(pts, fill=col, outline=col)
        dib.text((ox, 70), titulo, fill=(40, 40, 40), font=fuente, anchor="mm")
    img.save(ruta)


def normalizar(v):
    m = math.sqrt(sum(k * k for k in v))
    return tuple(k / m for k in v)


def main():
    ap = argparse.ArgumentParser(description="Genera la caja del módulo 4G en STL.")
    ap.add_argument("--sin-reles", action="store_true", help="caja más corta, solo para la fase 2")
    ap.add_argument("--vista", action="store_true", help="dibuja vista_previa.png (necesita Pillow)")
    ap.add_argument("--salida", default=str(Path(__file__).parent / "stl"))
    a = ap.parse_args()

    salida = Path(a.salida)
    salida.mkdir(parents=True, exist_ok=True)
    sufijo = "_sin_reles" if a.sin_reles else ""
    base, tapa, (Lo, Wo, Ho) = construir(not a.sin_reles)
    base.guardar_stl(salida / f"caja_base{sufijo}.stl", "S08 caja base")
    tapa.guardar_stl(salida / f"caja_tapa{sufijo}.stl", "S08 caja tapa")
    print(f"Caja{' sin relés' if a.sin_reles else ''}: {Lo:.1f} x {Wo:.1f} x {Ho + MEDIDAS['tapa']:.1f} mm por fuera (sin orejas)")
    print(f"  base: {len(base.tris)} triángulos, tapa: {len(tapa.tris)} triángulos, en {salida}")

    if a.vista:
        s = 3.2 if not a.sin_reles else 3.6
        vista_previa(
            [
                (base, 450, 300, s, (110, 115, 125), "Base"),
                (tapa, 1170, 330, s, (90, 120, 200), "Tapa (se imprime así, pestaña arriba)"),
            ],
            salida.parent / f"vista_previa{sufijo}.png",
        )


if __name__ == "__main__":
    main()
