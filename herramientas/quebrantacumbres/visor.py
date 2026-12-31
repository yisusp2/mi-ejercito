"""Pintor por software con la misma luz que usa el juego para las criaturas."""
import numpy as np
from numba import njit
from PIL import Image

@njit(cache=True)
def _raster(P, UV, N, C, tris, tex, W, H, img, zb, luz):
    th, tw = tex.shape[0], tex.shape[1]
    for t in range(len(tris)):
        a, b, c = tris[t]
        x0, y0, x1, y1, x2, y2 = P[a, 0], P[a, 1], P[b, 0], P[b, 1], P[c, 0], P[c, 1]
        A = (x1-x0)*(y2-y0)-(x2-x0)*(y1-y0)
        if abs(A) < 1e-9: continue
        for y in range(max(0, int(min(y0, y1, y2))), min(H-1, int(max(y0, y1, y2))+1)+1):
            for x in range(max(0, int(min(x0, x1, x2))), min(W-1, int(max(x0, x1, x2))+1)+1):
                px, py = x+.5, y+.5
                w1 = ((px-x0)*(y2-y0)-(x2-x0)*(py-y0))/A; w2 = ((x1-x0)*(py-y0)-(px-x0)*(y1-y0))/A; w0 = 1-w1-w2
                if w0 < -1e-6 or w1 < -1e-6 or w2 < -1e-6: continue
                iz = w0*P[a, 2]+w1*P[b, 2]+w2*P[c, 2]                      # 1/z
                if iz <= zb[y, x]: continue
                q0, q1, q2 = w0*P[a, 2]/iz, w1*P[b, 2]/iz, w2*P[c, 2]/iz
                u = q0*UV[a, 0]+q1*UV[b, 0]+q2*UV[c, 0]; v = q0*UV[a, 1]+q1*UV[b, 1]+q2*UV[c, 1]
                tx = tex[min(th-1, max(0, int(v*th))), min(tw-1, max(0, int(u*tw)))]
                if tx[3] < 26: continue
                zb[y, x] = iz
                l = q0*luz[a]+q1*luz[b]+q2*luz[c]
                for k in range(3): img[y, x, k] = tx[k]*(q0*C[a, k]+q1*C[b, k]+q2*C[c, k])*(l if C[a, 0] < 9 else .1)

def pinta(v, n, uv, c, q, tex, giro=30, alza=12, dist=4.2, centro=(0, .9, .1), fov=36, tam=(760, 640), ss=2, fondo=(134, 150, 168), suelo=True):
    W, H = tam[0]*ss, tam[1]*ss
    a, b = np.radians(giro), np.radians(alza)
    f = -np.array([np.sin(a)*np.cos(b), np.sin(b), np.cos(a)*np.cos(b)]); r = np.cross(f, [0, 1, 0]); r /= np.linalg.norm(r); u = np.cross(r, f)
    cam = np.array(centro)-f*dist
    if suelo:
        k = len(v); s = np.array([[-6, 0, -6], [6, 0, -6], [6, 0, 6], [-6, 0, 6.]])
        v = np.r_[v, s]; n = np.r_[n, [[0, 1, 0]]*4]; uv = np.r_[uv, [[.999, .999]]*4]; c = np.r_[c, [[.45, .45, .44]]*4]; q = np.r_[q, [[k, k+1, k+2, k+3]]]
        tex = tex.copy(); tex[-3:, -3:] = 255
    d = v-cam; z = d @ f; e = H/2/np.tan(np.radians(fov/2))
    z = np.maximum(z, .05); P = np.stack([W/2+(d @ r)/z*e, H/2-(d @ u)/z*e, 1/z], 1)
    L0, L1 = np.array([.2, 1, -.7]), np.array([-.2, 1, .7]); L0 /= np.linalg.norm(L0); L1 /= np.linalg.norm(L1)
    luz = np.minimum(1, .6*(np.maximum(0, n @ L0)+np.maximum(0, n @ L1))+.4)
    img = np.zeros((H, W, 3)); img[:] = fondo; img *= np.linspace(1.12, .82, H)[:, None, None]; zb = np.zeros((H, W))
    q = np.asarray(q); t = np.r_[q[:, [0, 1, 2]], q[:, [0, 2, 3]]] if q.shape[1] == 4 else q
    _raster(P, uv, n, c, t.astype(np.int64), tex.astype(np.float64), W, H, img, zb, luz)
    return Image.fromarray(np.clip(img, 0, 255).astype(np.uint8)).resize(tam, Image.LANCZOS)

def hoja(imgs, col, f):
    w, h = imgs[0].size; k = Image.new("RGB", (w*col, h*((len(imgs)+col-1)//col)))
    for i, m in enumerate(imgs): k.paste(m, (i % col*w, i//col*h))
    k.save(f)
