"""Pinta la coraza de la Gran Voragine: color de fondo, vetas, desgaste en los cantos, mugre en los huecos y arena posada encima."""
import importlib.util, os
import numpy as np
_s = importlib.util.spec_from_file_location("pintura_base", os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "dragon_sombrio", "pintura.py")); _b = importlib.util.module_from_spec(_s); _s.loader.exec_module(_b)
ruido, B4, rampa = _b.ruido, _b.B4, _b.rampa
PALETA = {
    "coraza": rampa("1c130f", "2c1e16", "40301f", "5a442b", "77603d", "947a50", "b09666", "cdb688"),     # hueso viejo y tostado
    "umbra": rampa("150d0c", "221513", "32201b", "462e24", "5d3f30", "78553f", "977153", "b6936f"),     # coraza vieja, casi carbonizada
    "roca": rampa("0e0b0b", "181312", "241d1a", "322924", "433830", "574a3f", "70604f"),                  # placas de debajo
    "escama": rampa("0c0909", "151010", "201817", "2d2220", "3c2e2a", "4f3e37"),
    "vientre": rampa("1d1413", "2f211d", "443128", "5c4535", "755b46", "90745b"),
    "espina": rampa("15100e", "241b16", "382b20", "54432f", "776345", "a08a63", "cdbb92", "efe3c4"),
    "mineral": rampa("0a2022", "103639", "17514f", "24716a", "3c968a", "69bda9", "a8e0cb"),
    "diente": rampa("3d3022", "66533a", "937c57", "bda67a", "ddcb9f", "f4ead0"),
    "encia": rampa("14070a", "261014", "3d1b1e", "582a2a", "753d39", "94564c"),
    "piel": rampa("120c0d", "1f1516", "30211f", "44302b", "5b4239", "74584b"),
    "ojo": rampa("3b1c02", "7d4604", "c47a10", "f0ab32", "ffdc86"),
    "luz": rampa("0c4a48", "1c7c74", "37aa9a", "7fdcc6", "c8fbea"),
}
ARENA = np.array([0xcf, 0xb7, 0x84], float)

def pinta(k, cara, nu, nv, r, tono=0.):
    V = k.cara(cara); u = (np.arange(nu)+.5)/nu; v = (np.arange(nv)+.5)/nv; U, W = np.meshgrid(u, v)
    L = V[1]+(V[0]-V[1])*U[..., None]+(V[2]-V[1])*W[..., None]; P = k.c+L @ k.R.T; N = np.cross(V[0]-V[1], V[1]-V[2]); N = k.R @ (N/max(np.linalg.norm(N), 1e-9))
    mat, _, op = k.mat.partition(":"); R = PALETA[mat]; n = len(R)-1
    borde = np.minimum(np.minimum(U*nu, (1-U)*nu), np.minimum(W*nv, (1-W)*nv)); dy = np.arange(nv)[:, None]; dx = np.arange(nu)[None]
    z = L[..., 2]/max(k.s[2], 1e-6); gr = ruido(P, 1+k.sem % 5, .035); md = ruido(P, 2, .12); fi = ruido(P, 3, .42); arena = np.zeros((nv, nu))
    s = .46+.10*N[1]+(gr-.5)*.34+(md-.5)*.18+(fi-.5)*.07+(r.random((nv, nu))-.5)*.05+tono
    if mat in ("coraza", "roca", "umbra"):
        s = s+.24*z                                                            # cada placa sale, sucia, de debajo de la anterior
        if min(nu, nv) > 5:
            veta = np.abs(ruido(P*[1, 1, .22], 5, .16)-.5); s = np.where(veta < .028, s-.20, np.where(veta < .055, s+.06, s))      # grietas largas
            hoyo = ruido(P, 9, .30); s = np.where(hoyo > .88, s-.14, s); s = np.where((hoyo > .84) & (hoyo <= .88), s+.06, s)        # picaduras
            s = np.where(borde < 1, s+.20, np.where(borde < 2.2, s+.05, np.where(borde < 4, s-.07, s)))                            # cantos gastados
            desc = ruido(P, 12, .09); s = np.where((desc > .70) & (borde < 9), s+.12, s)
            if "cicatriz" in op:
                for q in range(3): c = np.abs((L[..., 0]/k.s[0]-.18+q*.17)-.30*z-.05*np.sin(z*9+q)); s = np.where(c < .020, s-.30, np.where(c < .038, s+.20, s))
        arena = np.clip((N[1]-.25)*1.1, 0, 1)*np.clip((ruido(P, 21, .055)-.44)*3.2, 0, 1)*.75*(z < .35)
    elif mat == "escama":
        e = 8; f = (dx+(dy//e % 2)*(e//2)) % e; g = dy % e; s = s-.08+np.where(g < 2, .14, 0)-np.where((f == 0) | (g == e-1), .16, 0)
    elif mat == "vientre":
        s = s+.06+.18*z+.10*np.sin(L[..., 2]*.9); s = np.where(borde < 1.5, s-.14, s); arena = np.clip((ruido(P, 21, .07)-.55)*2.5, 0, 1)*.5
    elif mat == "piel": s = s+.10*np.sin(P[..., 2]*.55+2*md); s = np.where(fi > .72, s+.10, s)
    elif mat == "espina":
        a = (L[..., 2]+k.s[2]/2+k.sem*.7) % 6; s = s-.10+np.where(a < 1.2, -.12, .03)+(.34*(z+.5) if op == "punta" else .06*z); s = np.where(borde < 1, s+.08, s)
    elif mat == "mineral": s = s+.10+.30*z+.20*(r.random()-.5)+np.where(borde < 1, .18, 0)
    elif mat == "diente": s = s-.06+.42*(z+.1); s = np.where(np.abs(ruido(P*[1, 1, .3], 5, .5)-.5) < .05, s-.16, s)
    elif mat == "encia": s = s+.13*np.sin(P[..., 2]*.45+md*3)+(fi-.5)*.12
    elif mat == "ojo": c = np.hypot((U-.5)*2, (W-.5)*2); s = .95-.6*c; s = np.where((np.abs(U-.5) < .09) & (np.abs(W-.5) < .36) & (nu > 3), .0, s)
    elif mat == "luz": s = .85-.45*np.maximum(np.abs(U-.5), np.abs(W-.5))*2+(r.random((nv, nu))-.5)*.16
    if mat not in ("ojo", "luz"): s = s+(B4[dy % 4, dx % 4]-.5)*.07
    i = np.clip(np.round(np.clip(s, 0, 1)*n), 0, n).astype(int); c = R[i]; a = np.round(arena*4)/4; a = np.where(a*1.01 > B4[dy % 4, dx % 4]*.9+.02, a, 0)[..., None]*.72
    o = np.full((nv, nu, 4), 255.); o[..., :3] = c*(1-a)+(ARENA*(.72+.5*np.clip(s, 0, 1)[..., None]))*a; return np.clip(o, 0, 255)
