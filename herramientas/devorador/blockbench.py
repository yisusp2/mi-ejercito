"""Lee y escribe el proyecto de Blockbench (.bbmodel, formato 5 con armadura).
En Blockbench el animal mira a -Z y se mide en pixeles: (x, y, z) en bloques pasa a (-16x, 16y, -16z)."""
import json, uuid, base64, io
import numpy as np
from PIL import Image

def ident(*t): return str(uuid.uuid5(uuid.NAMESPACE_URL, "miejercito/devorador_abisal/"+"/".join(map(str, t))))
def a_bb(p): return np.asarray(p, float)*[-16, 16, -16]
def num(x, d=3): x = round(float(x), d)+0.; return int(x) if x == int(x) else x

def clave_vertice(i):                                                       # cuatro letras, como las que pone Blockbench
    l = "abcdefghijklmnopqrstuvwxyz0123456789"; s = ""
    for _ in range(4): s = l[i % 36]+s; i //= 36
    return "v"+s[1:] if s[0] == "a" else s

def escribe(archivo, huesos, mallas, anims, tex, luz, relativo=True):
    sitio = {n: a_bb(p) for n, _, p in huesos}; hijos = {}; elementos = []; arm = ident("armadura"); pesos = {n: {} for n, _, _ in huesos}
    for n, p, _ in huesos: hijos.setdefault(p, []).append(n)
    for m, (V, W, Q) in mallas.items():
        u = ident("malla", m); K = [clave_vertice(i) for i in range(len(V))]
        for i, w in enumerate(W):
            b = np.argsort(-w)[:4]; w4 = np.where(w[b] < .03, 0, w[b]); w4 /= w4.sum()
            for j, x in zip(b, w4):
                if x > 0: pesos[huesos[j][0]][u[:6]+":"+K[i]] = num(x, 4)
        caras = {clave_vertice(i): {"uv": {K[a]: [num(t[0]), num(t[1])] for a, t in zip(f, uv)}, "vertices": [K[a] for a in f], "texture": 0} for i, (f, uv, _, _) in enumerate(Q)}
        elementos.append({"name": m, "color": 1, "origin": [0, 0, 0], "rotation": [0, 0, 0], "shading": "flat", "export": True, "visibility": True, "locked": False, "render_order": "default",
                          "allow_mirror_modeling": True, "vertices": {k: [num(x) for x in a_bb(p)] for k, p in zip(K, V)}, "faces": caras, "type": "mesh", "uuid": u})
    for n, p, _ in huesos:
        o = sitio[n]-(sitio[p] if relativo and p else 0); h = [ident("hueso", c) for c in hijos.get(n, [])]
        largo = max([np.linalg.norm(sitio[c]-sitio[n]) for c in hijos.get(n, [])]+[6])
        elementos.append({"isOpen": p is None, "uuid": ident("hueso", n), "type": "armature_bone", "name": n, "children": h, "origin": [num(x) for x in o], "rotation": [0, 0, 0], "length": num(min(largo, 40)), "width": 4,
                          "connected": False, "color": 3 if n.endswith("_a") else 5 if n.endswith("_g") else 0, "vertex_weights": pesos[n], "export": True, "locked": False, "visibility": True})
    raices = [ident("malla", m) for m in mallas]+[ident("hueso", n) for n in hijos[None]]
    elementos.append({"isOpen": True, "uuid": arm, "type": "armature", "name": "devorador_abisal", "children": raices, "origin": [0, 0, 0], "export": True, "locked": False, "visibility": True})
    def rama(n): return {"uuid": ident("hueso", n), "isOpen": False, "children": [rama(c) for c in hijos.get(n, [])]}
    arbol = [{"uuid": arm, "isOpen": True, "children": [ident("malla", m) for m in mallas]+[rama(n) for n in hijos[None]]}]
    A = []
    for a in anims:
        an = {}
        for h, can in a.h.items():
            kf = [{"channel": c, "data_points": [{k: str(num(x)) for k, x in zip("xyz", v)}], "uuid": ident("clave", a.nombre, h, c, t), "time": t, "color": -1, "interpolation": "catmullrom"} for c, tv in can.items() for t, v in sorted(tv.items())]
            an[ident("hueso", h)] = {"name": h, "type": "armature_bone", "keyframes": kf}
        A.append({"uuid": ident("anim", a.nombre), "name": a.nombre, "loop": "loop" if a.bucle is True else "hold" if a.bucle else "once", "override": False, "length": a.dura, "snapping": 24, "selected": False, "anim_time_update": "", "blend_weight": "", "start_delay": "", "loop_delay": "", "animators": an})
    T = []
    for i, (nom, im) in enumerate((("devorador_abisal.png", tex), ("devorador_abisal_brillo.png", luz))):
        b = io.BytesIO(); Image.fromarray(im).save(b, "PNG", optimize=True); h, w = im.shape[:2]
        T.append({"name": nom, "folder": "entity/devorador_abisal", "namespace": "miejercito", "id": str(i), "width": w, "height": h, "uv_width": w, "uv_height": h, "particle": False, "use_as_default": i == 0, "visible": True, "internal": True, "saved": True, "uuid": ident("textura", i),
                  "source": "data:image/png;base64,"+base64.b64encode(b.getvalue()).decode()})
    json.dump({"meta": {"format_version": "5.0", "model_format": "free", "box_uv": False}, "name": "devorador_abisal", "model_identifier": "devorador_abisal", "visible_box": [1, 1, 0], "resolution": {"width": tex.shape[1], "height": tex.shape[0]},
               "elements": elementos, "groups": [], "outliner": arbol, "textures": T, "animations": A}, open(archivo, "w"), separators=(",", ":"))

class Proyecto:
    """Lo que hay en un .bbmodel, venga del generador o guardado a mano desde Blockbench. Todo en pixeles y mirando a -Z."""
    def __init__(s, archivo, relativo=True):
        d = json.load(open(archivo)); el = {e["uuid"]: e for e in d["elements"]}; s.huesos = []; s.tam = (d["resolution"]["width"], d["resolution"]["height"]); s.uuid = {}
        def baja(n, padre, o):
            e = el[n["uuid"] if isinstance(n, dict) else n]; hijos = n.get("children", []) if isinstance(n, dict) else []
            if e["type"] == "armature_bone":
                q = (o if relativo else 0)+np.array(e["origin"], float); s.uuid[e["uuid"]] = e["name"]; s.huesos.append((e["name"], padre, q, np.array(e.get("rotation", [0, 0, 0]), float), e.get("vertex_weights", {}))); padre, o = e["name"], q
            for c in hijos: baja(c, padre, o)
        for n in d["outliner"]: baja(n, None, np.zeros(3))
        ix = {h[0]: i for i, h in enumerate(s.huesos)}; s.mallas = []
        for e in d["elements"]:
            if e["type"] != "mesh" or not e.get("export", True): continue
            K = list(e["vertices"]); k = {c: i for i, c in enumerate(K)}; V = np.array([e["vertices"][c] for c in K], float)+np.array(e.get("origin", [0, 0, 0])); W = np.zeros((len(K), len(s.huesos)))
            for h in s.huesos:
                for c, x in h[4].items():
                    m, _, v = c.rpartition(":")
                    if v in k and (not m or m == e["uuid"][:6]): W[k[v], ix[h[0]]] = x
            t = W.sum(1); W[t <= 0, ix["pecho"]] = 1; W /= W.sum(1, keepdims=True)
            s.mallas.append((e["name"], V, W, [([k[c] for c in s.orden(f, e["vertices"])], f["uv"], [c for c in s.orden(f, e["vertices"])]) for f in e["faces"].values() if len(f["vertices"]) > 2]))
        s.anims = []
        for a in d.get("animations", []):
            h = {}
            for u, an in a.get("animators", {}).items():
                for kf in an.get("keyframes", []):
                    p = kf["data_points"][0]; h.setdefault(an["name"], {}).setdefault(kf["channel"], []).append((float(kf["time"]), [float(p.get(x, 0) or 0) for x in "xyz"], kf.get("interpolation", "linear")))
            s.anims.append((a["name"], a["length"], a["loop"], {b: {c: sorted(k, key=lambda q: q[0]) for c, k in cs.items()} for b, cs in h.items()}))
        s.texturas = {t["name"]: base64.b64decode(t["source"].split(",", 1)[1]) for t in d["textures"]}
    @staticmethod
    def orden(f, v):
        """Blockbench no guarda el orden de giro de los cuatro vertices: si el cuadrado se cruza, lo endereza."""
        c = f["vertices"]
        if len(c) < 4: return c
        p = [np.array(v[k], float) for k in c]
        def cruza(a, b, q, r): n = np.cross(b-a, q-a); m = np.cross(b-a, r-a); return n @ m < 0
        return c if not (cruza(p[0], p[1], p[2], p[3]) and cruza(p[2], p[3], p[0], p[1])) else [c[0], c[2], c[1], c[3]]

def valor(k, t):
    """Interpola igual que Blockbench (catmull-rom de three.js, o recta)."""
    ts = [q[0] for q in k]
    if t <= ts[0]: return np.array(k[0][1])
    if t >= ts[-1]: return np.array(k[-1][1])
    i = np.searchsorted(ts, t, "right")-1; u = (t-ts[i])/(ts[i+1]-ts[i]); b, c = np.array(k[i][1]), np.array(k[i+1][1])
    if k[i][2] != "catmullrom" and k[i+1][2] != "catmullrom": return b+(c-b)*u
    a = np.array(k[i-1][1]) if i > 0 else b; d = np.array(k[i+2][1]) if i+2 < len(k) else c
    v0, v1 = (c-a)*.5, (d-b)*.5; return (2*b-2*c+v0+v1)*u**3+(-3*b+3*c-2*v0-v1)*u*u+v0*u+b
