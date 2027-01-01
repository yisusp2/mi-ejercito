"""Vistas previas.   python3 mira.py salida.png pieza giro,alza,dist,cx,cy,cz[,anim:t] ..."""
import sys
import numpy as np
import forma, montaje
sys.path.append(forma.AQUI+"/../quebrantacumbres")
import visor
def foto(m, tex, g, pose=None, tam=(820, 620)): v, n, uv, c, q = montaje.escena(m, tex, pose); return visor.pinta(v, n, uv, np.where(c > 9, c, 1.05), q, tex, giro=g[0], alza=g[1], dist=g[2], centro=tuple(g[3:6]), tam=tam, suelo=False, fondo=(176, 186, 190))
if __name__ == "__main__":
    G = forma.todo(); m = G[sys.argv[2]]; tex, alto = montaje.hornea(m, 1024 if sys.argv[2] == "cabeza" else 512); print(len(m.cubos), "cubos", sum(len(k.uv) for k in m.cubos), "caras", len(m.orden), "huesos", m.tam, alto); P = []
    for a in sys.argv[3:]:
        q = a.split(","); pose = None
        if ":" in q[-1]: import animaciones; n, t = q.pop().split(":"); pose = {x.nombre: x for x in animaciones.todas()}[n].f(float(t))
        P.append(foto(m, tex, [float(x) for x in q], pose))
    visor.hoja(P, 2, sys.argv[1])
