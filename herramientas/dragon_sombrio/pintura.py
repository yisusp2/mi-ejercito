"""Pinta cada cara segun su material, su sitio y hacia donde mira. Todo por tonos contados, como las texturas del juego."""
import numpy as np
def rampa(*h): return np.array([[int(x[i:i+2], 16) for i in (0, 2, 4)] for x in h], float)
PALETA = {
    "placa": rampa("07090f", "0c0f18", "121723", "192030", "222b3f", "2e3a52", "40506b", "5a6d8a"),
    "carbon": rampa("0b0b0e", "121317", "1a1c22", "23262d", "2e323b", "3b404b", "4d5460", "666e7b"),
    "escama": rampa("06080e", "0a0e18", "101624", "171f33", "202b45", "2c3a58"),
    "flanco": rampa("0a0814", "110d20", "19132f", "231a42", "2f2357", "3f3070"),
    "vientre": rampa("140d1f", "1e142d", "2a1d3e", "382850", "493664", "5e4979"),
    "membrana": rampa("0d0817", "150d25", "1f1336", "2b1b4a", "392460", "4b3179", "63459a"),
    "cuerno": rampa("08080b", "0f0f14", "18181f", "23232b", "31313a", "44434c", "5f5d64", "827f82"),
    "garra": rampa("070709", "0e0e12", "17171c", "222228", "333339", "4c4b50", "6e6b6c"),
    "boca": rampa("16060f", "260b1b", "3a1129", "521a39", "6e284b", "8d3d5e"),
    "diente": rampa("5d5646", "857c66", "ada386", "cfc6a6", "e9e2c6"),
    "ojo": rampa("2c6a00", "58a800", "8fe21a", "bdff4d", "e8ffa8"),
    "luz": rampa("3d1180", "6a22c4", "9b45f0", "c47dff", "ecc9ff"),
    "negro": rampa("030305", "050508", "08080c"),
    "cascara": rampa("08070d", "0f0d17", "171423", "211c31", "2d2642", "3e3558", "554a74"),
}
B4 = np.array([[0, 8, 2, 10], [12, 4, 14, 6], [3, 11, 1, 9], [15, 7, 13, 5]])/16.

def ruido(P, sem, f):
    """Ruido de valores en 3D, para que las manchas pasen de un cubo al vecino."""
    q = P*f+sem*17.3; i = np.floor(q).astype(np.int64); t = q-i; t = t*t*(3-2*t); s = 0
    for a in (0, 1):
        for b in (0, 1):
            for c in (0, 1):
                h = (i[..., 0]+a)*374761393+(i[..., 1]+b)*668265263+(i[..., 2]+c)*2147483647; h = (h ^ (h >> 13))*1274126177; h = ((h ^ (h >> 16)) & 0xffff)/65535.
                s = s+h*(t[..., 0] if a else 1-t[..., 0])*(t[..., 1] if b else 1-t[..., 1])*(t[..., 2] if c else 1-t[..., 2])
    return s

def pinta(k, cara, nu, nv, r, tono=0.):
    """Devuelve (nv, nu, 4). La u crece hacia la esquina 0 y la v hacia abajo."""
    V = k.cara(cara); u = (np.arange(nu)+.5)/nu; v = (np.arange(nv)+.5)/nv; U, W = np.meshgrid(u, v)
    L = V[1]+(V[0]-V[1])*U[..., None]+(V[2]-V[1])*W[..., None]; P = k.c+L @ k.R.T; N = np.cross(V[0]-V[1], V[1]-V[2]); N = k.R @ (N/max(np.linalg.norm(N), 1e-9))
    mat, _, op = k.mat.partition(":"); R = PALETA[mat]; n = len(R)-1; A = np.full((nv, nu), 255.)
    borde = np.minimum(np.minimum(U*nu, (1-U)*nu), np.minimum(W*nv, (1-W)*nv)); dy = np.arange(nv)[:, None]; dx = np.arange(nu)[None]
    s = 0.48+.14*N[1]+.03*abs(N[2])+(ruido(P, 1, .09)-.5)*.24+(ruido(P, 2, .33)-.5)*.16+(r.random((nv, nu))-.5)*.05+tono
    z = L[..., 2]/max(k.s[2], 1e-6)                                            # -.5 delante, +.5 detras
    if mat in ("placa", "carbon"):
        s = s+.30*z                                                          # cada placa sale de debajo de la anterior
        if min(nu, nv) > 3:
            s = np.where(borde < 1, s+.10+.12*(z > .2), s); s = np.where((borde >= 1) & (borde < 2), s-.07, s)
            a = ruido(P*[1, 1, .35], 5, .55); s = np.where(a > .78, s-.14, s); s = np.where(a < .13, s+.10, s)   # vetas y desconchones
    elif mat in ("escama", "flanco"):
        e = 4 if op != "fina" else 3; f = (dx+(dy//e % 2)*(e//2)) % e; g = dy % e; s = s-.10+np.where(g == 0, .15, 0)-np.where((f == 0) | (g == e-1), .13, 0)
    elif mat == "vientre":
        s = s+.10+.22*z; s = np.where(borde < 1, s-.16, s)
    elif mat == "cuerno":
        a = (L[..., 2]+k.s[2]/2+k.sem*.7) % 3.2; s = s-.05+np.where(a < .9, -.12, .03)+(.10 if abs(N[1]) > .6 else 0)
        if op == "punta": s = s+.24*(z+.5)
    elif mat == "garra": s = s-.08+.34*(z+.5)
    elif mat == "diente": s = s+.12-.25*(z < -.2)
    elif mat == "boca": s = s+.05*np.sin(L[..., 2]*1.3)
    elif mat == "ojo":
        s = .62+.25*(r.random((nv, nu))-.5)+.25*(W < .35); c = L[..., 2]-k.s[2]*.02; s = np.where((np.abs(c) < (.55 if k.s[2] < 6 else .22*k.s[2])) & (np.abs(W-.5) < .42) & (k.s[2] > 1.6) & (abs(N[0]) > .5), .0, s)
        if k.s[2] >= 6: s = np.where((c < -.05*k.s[2]) & (c > -.24*k.s[2]) & (W < .42) & (W > .14), 1., s)   # brillo en el ojo redondo de la cria
    elif mat == "luz":
        c = np.maximum(np.abs(U-.5)*(nu > 2), np.abs(W-.5)*(nv > 2))*2; s = .92-.62*c+(r.random((nv, nu))-.5)*.16
    elif mat == "cascara":
        s = s-.02+(ruido(P, 9, .8)-.5)*.3
    if mat != "ojo" and mat != "luz":
        s = s+(B4[dy % 4, dx % 4]-.5)*.07
    i = np.clip(np.round(np.clip(s, 0, 1)*n), 0, n).astype(int); o = np.zeros((nv, nu, 4)); o[..., :3] = R[i]; o[..., 3] = A
    return o
