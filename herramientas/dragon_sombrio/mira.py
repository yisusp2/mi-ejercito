"""Hoja de posturas.   python3 mira.py salida.png edad giro,alza,dist,cx,cy,cz anim:t ..."""
import sys
import numpy as np
import forma, montaje, animaciones
from vista import foto, visor
if __name__ == "__main__":
    p = {e["nombre"]: e for e in forma.EDADES}[sys.argv[2]]; m = forma.dragon(p); tex, _ = montaje.hornea(m); A = {a.nombre: a for a in animaciones.todas(p)}; q = [float(x) for x in sys.argv[3].split(",")]; P = []
    from PIL import ImageDraw
    for s in sys.argv[4:]:
        n, t = s.split(":")[:2]; g = q[:]
        if s.count(":") > 1: g[0] = float(s.split(":")[2])
        k = A[n].f(float(t)); im = foto(m, tex, g[0], g[1], g[2], tuple(g[3:6]), {h: v for h, v in k.items()}, tam=(640, 460)); ImageDraw.Draw(im).text((8, 6), s, fill=(0, 0, 0)); P.append(im)
    visor.hoja(P, 3, sys.argv[1])
