"""El animal entero sobre una trayectoria de mentira, para ver como encajan los anillos.   python3 cadena.py salida.png giro,alza,dist,cx,cy,cz ..."""
import sys
import numpy as np
import forma, montaje, animaciones
from cubos import marco
sys.path.append(forma.AQUI+"/../quebrantacumbres"); import visor
LARGO = 230.; N = 38; RADIO = [(0, 7.3), (.06, 7.9), (.16, 8.8), (.40, 9.0), (.62, 7.4), (.80, 5.2), (1, 3.0)]
def radio(u): return np.interp(u, *zip(*RADIO))
def pieza(i): u = i/(N-1); return "cuello" if i < 3 else "punta" if i == N-1 else "cola" if u > .66 else "torso_viejo" if i % 4 == 2 else "torso"
NOMINAL = dict(cuello=7.9, torso=8.7, torso_viejo=8.7, cola=5.6, punta=3.2)
def arma(cam, camino, gesto="erguida", t=.3, desde=0, suelo=None):
    G = forma.todo(); T = {n: montaje.hornea(m, 1024 if n == "cabeza" else 512)[0] for n, m in G.items()}; pose = {a.nombre: a for a in animaciones.todas()}[gesto].f(t)
    alto = sum(x.shape[0] for x in T.values()); A = np.zeros((alto, 1024, 4), np.uint8); V = []; NN = []; UV = []; C = []; Q = []; y = 0; o = 0; E = {}
    for n, m in G.items():
        x = T[n]; A[y:y+x.shape[0], :x.shape[1]] = x; v, nn, uv, c, q = montaje.escena(m, x, pose if n == "cabeza" else None); uv = uv*[x.shape[1]/1024, x.shape[0]/alto]+[0, y/alto]; E[n] = (v, nn, uv, c, q); y += x.shape[0]
    def mete(n, s, k):
        nonlocal o
        p, d = camino(s); R = marco(-d, (0, 1, 0)) ; v, nn, uv, c, q = E[n]; V.append(v*2*k @ R.T+p); NN.append(nn @ R.T); UV.append(uv); C.append(c); Q.append(q+o); o += len(v)
    mete("cabeza", 0, np.ones(3))
    for i in range(desde, N): n = pieza(i); k = radio(i/(N-1))/NOMINAL[n]; mete(n, 3+i*6.05, np.array([k, k, 1]))
    V, NN, UV, C, Q = (np.concatenate(x) for x in (V, NN, UV, C, Q)); print(len(Q), "caras"); P = []
    for g in cam: P.append(visor.pinta(V, NN, UV, np.where(C > 9, C, 1.05), Q, A, giro=g[0], alza=g[1], dist=g[2], centro=tuple(g[3:6]), tam=(1000, 640), suelo=False, fondo=(176, 186, 190)))
    return P
def arco(s):
    """Sale del suelo, se alza y cuelga la cabeza; el resto, tendido."""
    pts = arco.p; i = min(int(s), len(pts)-2); f = s-i; p = pts[i]*(1-f)+pts[i+1]*f; d = pts[max(0, i-1)]-pts[min(len(pts)-1, i+2)]; return p, d/np.linalg.norm(d)
p = np.array([0., 30, -34]); P = [p]; 
for s in range(260):
    a = np.radians(np.interp(s, [0, 20, 60, 75, 110], [-50, -5, 85, 60, 0])) ; g = np.radians(np.interp(s, [75, 130, 190, 260], [0, 50, -60, 20])); d = np.array([np.sin(g)*np.cos(a), np.sin(a), -np.cos(g)*np.cos(a)]); P.append(P[-1]-d)
arco.p = np.array(P)
if __name__ == "__main__": visor.hoja(arma([[float(x) for x in a.split(",")] for a in sys.argv[2:]], arco), 2, sys.argv[1])
