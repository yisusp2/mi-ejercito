"""Vistas previas sin abrir el juego.   python3 vista.py salida.png edad giro,alza,dist[,cx,cy,cz] ..."""
import sys, os
import numpy as np
AQUI = os.path.dirname(os.path.abspath(__file__)); sys.path.append(AQUI+"/../quebrantacumbres")
import visor, forma, montaje

def foto(m, tex, giro, alza, dist, centro=(0, 3.3, 0), pose=None, tam=(900, 620), brillo=1.06, **k):
    v, n, uv, c, q = montaje.escena(m, tex, pose); c = np.where(c > 9, c, brillo); return visor.pinta(v, n, uv, c, q, tex, giro=giro, alza=alza, dist=dist, centro=centro, tam=tam, suelo=False, fondo=(150, 165, 175), **k)
if __name__ == "__main__":
    p = {e["nombre"]: e for e in forma.EDADES}[sys.argv[2]]; m = forma.dragon(p); tex, alto = montaje.hornea(m); print(len(m.cubos), "cubos,", len(m.orden), "huesos, textura", m.tam, "usada", alto)
    P = []
    for a in sys.argv[3:]: q = [float(x) for x in a.split(",")]; P.append(foto(m, tex, q[0], q[1], q[2], tuple(q[3:6]) if len(q) > 3 else (0, 3.3, 0)))
    visor.hoja(P, 2, sys.argv[1])
