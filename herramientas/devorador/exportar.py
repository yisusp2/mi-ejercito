"""Convierte el proyecto de Blockbench en lo que lee el juego.   python3 exportar.py <carpeta assets/miejercito> [proyecto.bbmodel]
Escribe el esqueleto (.geo.json) y las animaciones (.animation.json) para GeckoLib, la malla con piel (.malla) y las dos texturas."""
import sys, os, json, gzip, struct, io
import numpy as np
from PIL import Image
from blockbench import Proyecto, valor, num

AQUI = os.path.dirname(os.path.abspath(__file__)); PASO = 1/40.                # cada cuanto se mide la curva al convertirla

def esqueleto(p):
    h = []
    for n, padre, q, r, _ in p.huesos:
        b = {"name": n}
        if padre: b["parent"] = padre
        b["pivot"] = [num(-q[0]), num(q[1]), num(q[2])]
        if np.any(r): b["rotation"] = [num(-r[0]), num(-r[1]), num(r[2])]
        h.append(b)
    return {"format_version": "1.12.0", "minecraft:geometry": [{"description": {"identifier": "geometry.devorador_abisal", "texture_width": p.tam[0], "texture_height": p.tam[1], "visible_bounds_width": 40, "visible_bounds_height": 14, "visible_bounds_offset": [0, 3, 0]}, "bones": h}]}

def animaciones(p):
    out = {}
    for n, dura, bucle, hs in p.anims:
        a = {"animation_length": num(dura, 4)}
        if bucle != "once": a["loop"] = True if bucle == "loop" else "hold_on_last_frame"
        a["bones"] = {}
        for h, cs in hs.items():
            b = a["bones"][h] = {}
            for c, k in cs.items():
                ts = [q[0] for q in k]; curva = any(q[2] == "catmullrom" for q in k) and len(k) > 2
                if curva:
                    m = [ts[0]]
                    for t0, t1 in zip(ts, ts[1:]): z = max(1, int(np.ceil((t1-t0)/PASO))); m += [t0+(t1-t0)*i/z for i in range(1, z+1)]
                    ts = m
                v = np.array([valor(k, t) for t in ts])
                # Quita las claves que una recta ya explica
                deja = [0]; i = 0
                while i < len(ts)-1:
                    j = len(ts)-1
                    while j > i+1:
                        u = (np.array(ts[i+1:j])-ts[i])/(ts[j]-ts[i]); e = np.abs(v[i]+(v[j]-v[i])*u[:, None]-v[i+1:j]).max()
                        if e < (.05 if c == "rotation" else .04): break
                        j -= 1
                    deja.append(j); i = j
                s = np.array([-1, -1, 1] if c == "rotation" else [-1, 1, 1] if c == "position" else [1, 1, 1]); b[c] = {("%g" % round(ts[i], 4)) if ts[i] else "0.0": {"vector": [num(x, 2) for x in v[i]*s]} for i in deja}
        out[n] = a
    return {"format_version": "1.8.0", "animations": out}

def malla(p, luz):
    V, N, W, E, UV, Q, B = [], [], [], [], [], [], []; nv = ne = 0
    for nombre, v, w, caras in p.mallas:
        n = np.zeros_like(v); v = v/16.
        for f, uv, k in caras:
            a = v[f]; c = np.cross(a[2]-a[0], a[-1]-a[1] if len(f) > 3 else a[1]-a[0])*(1 if len(f) > 3 else -1)
            for i in f: n[i] += c
            t = np.array([uv[q] for q in k], float); E += [i+nv for i in f]; UV += list(t/np.array(p.tam)); g = list(range(ne, ne+len(f))); Q.append(g+[g[-1]]*(4-len(g))); ne += len(f)
            lo, hi = np.floor(t.min(0)).astype(int), np.ceil(t.max(0)).astype(int); B.append(luz[max(lo[1], 0):hi[1]+1, max(lo[0], 0):hi[0]+1, :3].max(initial=0) > 24)
        V.append(v); N.append(n/np.maximum(np.linalg.norm(n, axis=1, keepdims=True), 1e-9)); W.append(w); nv += len(v)
    V, N, W = map(np.concatenate, (V, N, W)); Q, B = np.array(Q), np.array(B); Q = np.r_[Q[B], Q[~B]]; o = io.BytesIO()
    o.write(struct.pack(">4sB", b"MJM1", len(p.huesos))); ix = {h[0]: i for i, h in enumerate(p.huesos)}
    for n, padre, q, _, _ in p.huesos: b = n.encode(); o.write(struct.pack(">B", len(b))+b+struct.pack(">b3f", ix[padre] if padre else -1, *(q/16)))
    o.write(struct.pack(">B", 1)+struct.pack(">5i", len(V), len(E), len(Q), 0, int(B.sum()))); i = np.argsort(-W, 1, kind="stable")[:, :4]; w = np.take_along_axis(W, i, 1); w /= w.sum(1, keepdims=True)
    o.write(V.astype(">f4").tobytes()+N.astype(">f4").tobytes()+i.astype("u1").tobytes()+w.astype(">f4").tobytes()+np.zeros((len(V), 2), ">f4").tobytes())
    o.write(np.array(E, ">i4").tobytes()+np.array(UV, ">f4").tobytes()+np.full((len(E), 3), 255, "u1").tobytes()+Q.astype(">i4").tobytes())
    return o.getvalue(), len(V), len(Q), int(B.sum())

if __name__ == "__main__":
    base = sys.argv[1]; p = Proyecto(sys.argv[2] if len(sys.argv) > 2 else AQUI+"/devorador_abisal.bbmodel")
    def abre(r, m="w"): os.makedirs(os.path.dirname(base+"/"+r), exist_ok=True); return open(base+"/"+r, m)
    json.dump(esqueleto(p), abre("geo/entity/devorador_abisal.geo.json"), indent=1); json.dump(animaciones(p), abre("animations/entity/devorador_abisal.animation.json"), separators=(",", ":"))
    luz = np.zeros((p.tam[1], p.tam[0], 4), np.uint8)
    for n, b in p.texturas.items():
        q = "textures/entity/devorador_abisal/"+("brillo" if "brillo" in n else "piel")+".png"; abre(q, "wb").write(b)
        if "brillo" in n: luz = np.array(Image.open(io.BytesIO(b)).convert("RGBA"))
    d, v, c, g = malla(p, luz)
    with gzip.GzipFile(base+"/criaturas/devorador_abisal.malla", "wb", mtime=0) as f: f.write(d)
    print(len(p.huesos), "huesos,", v, "vertices,", c, "caras (%d con luz)," % g, len(p.anims), "animaciones")
