"""Pinta la lamina de texturas de las piezas de las razas (orejas, colas, cuernos, alas, barbas). Gris: el juego la tine.

    python3 herramientas/razas/lamina.py     ->  textures/entity/razas.png   (cuatro por cuatro casillas de 16 pixeles)
"""
import os
import numpy as np
from PIL import Image

T = 16
r = np.random.default_rng(11)
sheet = np.zeros((64, 64, 4), np.uint8)
sheet[..., 3] = 255


def put(i, v):
    v = np.clip(v, 0, 1)
    y, x = i // 4 * T, i % 4 * T
    sheet[y:y + T, x:x + T, :3] = (v[..., None] * 255).astype(np.uint8)


yy, xx = np.mgrid[0:T, 0:T]
noise = lambda a: r.normal(0, a, (T, T))
# FUR: pelo corto, a mechones
fur = 0.90 + noise(0.035)
for _ in range(26):
    x, y, n = r.integers(0, T), r.integers(0, T), r.integers(2, 4)
    for k in range(n):
        fur[(y + k) % T, x] -= 0.10 * (1 - k / n)
put(0, fur)
# LONG_FUR: pelo largo, hebras con brillo
long = np.empty((T, T))
for x in range(T):
    long[:, x] = 0.84 + r.normal(0, 0.07) + 0.06 * np.sin(np.arange(T) * 0.7 + r.uniform(0, 6))
long += noise(0.02)
put(1, long)
# FEATHER: canon al centro y barbas en diagonal; a lo largo de x
feather = 0.95 - 0.10 * ((xx + np.abs(yy % 8 - 3)) % 3 == 0) + noise(0.012)
feather[yy % 8 == 3] = 0.74
feather[yy % 8 == 7] -= 0.10
put(2, feather)
# DOWN: plumon en escamas blandas
down = 0.95 + noise(0.015)
down[(yy % 4 == 3)] -= 0.08
down[(yy % 4 == 2) & ((xx + 2 * (yy // 4)) % 4 == 0)] -= 0.07
down[(yy % 4 == 0) & ((xx + 2 * (yy // 4)) % 4 == 2)] += 0.05
put(3, down)
# HORN: anillos y vetas
horn = 0.86 + noise(0.02) + 0.09 * np.sin(xx * 1.1) * 0.4
horn[yy % 4 == 0] -= 0.14
put(4, horn)
# SMOOTH: piel
put(5, 0.95 + noise(0.012))
# BRAID: trenza
braid = 0.90 + noise(0.015)
braid[(xx + yy) % 4 == 0] -= 0.20
braid[(xx - yy) % 4 == 2] -= 0.09
put(6, braid)
put(7, np.ones((T, T)))
out = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../../src/main/resources/assets/miejercito/textures/entity/razas.png")
Image.fromarray(sheet).save(out)
