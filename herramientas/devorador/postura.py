"""Coloca la malla exportada en una postura, con las mismas cuentas que el juego, y la dibuja."""
import json, gzip, struct, io, os, sys
import numpy as np
from PIL import Image
import vista
class Modelo:
    def __init__(s, base):
        g = json.load(open(base+"/geo/entity/devorador_abisal.geo.json"))["minecraft:geometry"][0]; s.b = g["bones"]; s.a = json.load(open(base+"/animations/entity/devorador_abisal.animation.json"))["animations"]
        d = gzip.open(base+"/criaturas/devorador_abisal.malla").read(); o = 5; n = d[4]; s.n = []
        for _ in range(n): l = d[o]; s.n.append(d[o+1:o+1+l].decode()); o += 1+l+13
        o += 1; nv, ne, nq, _, s.g = struct.unpack(">5i", d[o:o+20]); o += 20
        def toma(t, k): nonlocal o; r = np.frombuffer(d, t, k, o); o += r.nbytes; return r.astype(float if "f" in t else int)
        s.v = toma(">f4", nv*3).reshape(-1, 3); toma(">f4", nv*3); s.i = toma("u1", nv*4).reshape(-1, 4); s.w = toma(">f4", nv*4).reshape(-1, 4); toma(">f4", nv*2); s.e = toma(">i4", ne); s.uv = toma(">f4", ne*2).reshape(-1, 2); toma("u1", ne*3); s.q = toma(">i4", nq*4).reshape(-1, 4)
        s.t = np.array(Image.open(base+"/textures/entity/devorador_abisal/piel.png").convert("RGBA"))
    def canal(s, k, t):
        ts = [float(x) for x in k]; v = [x["vector"] for x in k.values()]; return np.array([np.interp(t, ts, [q[i] for q in v]) for i in range(3)])
    def pon(s, *anims):
        R = {b["name"]: np.zeros(3) for b in s.b}; T = {b["name"]: np.zeros(3) for b in s.b}
        for n, t in anims:
            a = s.a[n]; t = t % a["animation_length"] if a.get("loop") is True else min(t, a["animation_length"])
            for h, c in a["bones"].items():
                if "rotation" in c: R[h] = s.canal(c["rotation"], t)*[-1, -1, 1]
                if "position" in c: T[h] = s.canal(c["position"], t)*[-1, 1, 1]
        M = {}
        for b in s.b:
            n = b["name"]; p = np.array(b["pivot"])*[-1, 1, 1]/16; x, y, z = np.radians(R[n]); cx, sx, cy, sy, cz, sz = np.cos(x), np.sin(x), np.cos(y), np.sin(y), np.cos(z), np.sin(z)
            r = np.array([[cz, -sz, 0], [sz, cz, 0], [0, 0, 1]]) @ np.array([[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]]) @ np.array([[1, 0, 0], [0, cx, -sx], [0, sx, cx]])
            m = np.eye(4); m[:3, :3] = r; m[:3, 3] = p+T[n]/16-r @ p; M[n] = M[b["parent"]] @ m if "parent" in b else m
        K = np.stack([M[n] for n in s.n]); h = np.c_[s.v, np.ones(len(s.v))]; return sum(s.w[:, [k]]*np.einsum("nij,nj->ni", K[s.i[:, k]], h)[:, :3] for k in range(4))
    def dibuja(s, v, giro=90, **k):
        p = v[s.e[s.q]]*[-1, 1, -1]; n = np.cross(p[:, 2]-p[:, 0], p[:, 3]-p[:, 1]); d = (s.q[:, 2] == s.q[:, 3]); n[d] = np.cross(p[d, 1]-p[d, 0], p[d, 2]-p[d, 0]); n /= np.maximum(np.linalg.norm(n, axis=1, keepdims=True), 1e-9); m = len(p)
        return vista.visor.pinta(p.reshape(-1, 3), np.repeat(n, 4, 0), s.uv[s.q].reshape(-1, 2), np.full((m*4, 3), 1.5), np.arange(m*4).reshape(-1, 4), s.t, giro=giro, suelo=False, **k)
