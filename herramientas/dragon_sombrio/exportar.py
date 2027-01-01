"""Escribe todo lo que lee el juego y los proyectos de Blockbench.   python3 exportar.py <carpeta assets/miejercito>
geo/entity/dragon_sombrio_<edad>.geo.json, animations/entity/dragon_sombrio_<edad>.animation.json, textures/entity/dragon_sombrio/<edad>.png y <edad>.bbmodel aqui al lado."""
import sys, os, json, uuid, base64, io
import numpy as np
from PIL import Image
import forma, montaje, animaciones
from cubos import CARAS, angulos
AQUI = os.path.dirname(os.path.abspath(__file__))
def num(x, d=3): x = round(float(x), d)+0.; return int(x) if x == int(x) else x
def ident(*t): return str(uuid.uuid5(uuid.NAMESPACE_URL, "miejercito/dragon_sombrio/"+"/".join(map(str, t))))

def geo(m, nombre):
    por = {h: [] for h in m.orden}; H = []
    for k in m.cubos:
        x, y, z = k.c-k.s/2; r = angulos(k.R); c = {"origin": [num(-(x+k.s[0])), num(y), num(z)], "size": [num(q) for q in k.s]}
        if np.abs(r).max() > .01: c["pivot"] = [num(-k.c[0]), num(k.c[1]), num(k.c[2])]; c["rotation"] = [num(-r[0], 2), num(-r[1], 2), num(r[2], 2)]
        c["uv"] = {n: {"uv": [q[0], q[1]], "uv_size": [q[2], q[3]]} for n, q in k.uv.items()}; por[k.hueso].append(c)
    for h in m.orden:
        pad, piv, rot = m.huesos[h]; b = {"name": h}
        if pad: b["parent"] = pad
        b["pivot"] = [num(-piv[0]), num(piv[1]), num(piv[2])]
        if np.any(rot): b["rotation"] = [num(-rot[0]), num(-rot[1]), num(rot[2])]
        if por[h]: b["cubes"] = por[h]
        H.append(b)
    return {"format_version": "1.12.0", "minecraft:geometry": [{"description": {"identifier": "geometry."+nombre, "texture_width": m.tam[0], "texture_height": m.tam[1], "visible_bounds_width": 22, "visible_bounds_height": 9, "visible_bounds_offset": [0, 3, 0]}, "bones": H}]}

def claves(T, V, eps):
    """Quita las claves que una recta ya explica."""
    deja = [0]; i = 0; n = len(T)
    while i < n-1:
        j = min(n-1, i+40)
        while j > i+1:
            u = (T[i+1:j]-T[i])/(T[j]-T[i]); e = np.abs(V[i]+(V[j]-V[i])*u[:, None]-V[i+1:j]).max()
            if e < eps: break
            j -= 1
        deja.append(j); i = j
    return deja
def pistas(a):
    """{hueso: {canal: [(t, v)]}} con los signos de Blockbench (X e Y de los giros y X de las posiciones van al reves)."""
    T, hs = a.muestras(); out = {}
    for h, q in hs.items():
        for c, i, s, eps, cero in (("rotation", 0, [-1, -1, 1], .3, 0), ("position", 3, [-1, 1, 1], .1, 0), ("scale", 6, [1, 1, 1], .006, 1)):
            V = q[:, i:i+3]
            if np.abs(V-cero).max() < 1e-3: continue
            if c == "rotation": V = np.degrees(np.unwrap(np.radians(V), axis=0))
            d = claves(T, V, eps)
            if np.abs(V-V[0]).max() < eps*.5: d = [0]
            out.setdefault(h, {})[c] = [(float(T[j]), V[j]*s) for j in d]
    return out
def animacion(L):
    out = {}
    for a, P in L:
        q = {"animation_length": num(a.dura, 4)}
        if a.bucle: q["loop"] = True if a.bucle is True else "hold_on_last_frame"
        q["bones"] = {h: {c: ({"vector": [num(x, 2 if c != "scale" else 3) for x in k[0][1]]} if len(k) == 1 else {("%g" % round(t, 4)) if t else "0.0": {"vector": [num(x, 2 if c != "scale" else 3) for x in v]} for t, v in k}) for c, k in cs.items()} for h, cs in P.items()}; out[a.nombre] = q
    return {"format_version": "1.8.0", "animations": out}

def bbmodel(m, nombre, tex, L, archivo):
    el = []; por = {h: [] for h in m.orden}
    for i, k in enumerate(m.cubos):
        a, b = k.c-k.s/2, k.c+k.s/2; u = ident(nombre, "cubo", i); por[k.hueso].append(u); F = {}
        for n in CARAS:
            if n in k.uv: x, y, w, h = k.uv[n]; F[n] = {"uv": [x+w, y+h, x, y] if n in ("up", "down") else [x, y, x+w, y+h], "texture": 0}
            else: F[n] = {"uv": [0, 0, 0, 0], "texture": None}
        el.append({"name": k.mat.split(":")[0], "box_uv": False, "rescale": False, "locked": False, "render_order": "default", "allow_mirror_modeling": True, "from": [num(x) for x in a], "to": [num(x) for x in b], "autouv": 0, "color": i % 8, "origin": [num(x) for x in k.c], "rotation": [num(x, 2) for x in angulos(k.R)], "faces": F, "type": "cube", "uuid": u})
    hijos = {}
    for h in m.orden: hijos.setdefault(m.huesos[h][0], []).append(h)
    def rama(h): _, p, r = m.huesos[h]; return {"name": h, "origin": [num(x) for x in p], "rotation": [num(x) for x in r], "color": 0, "uuid": ident(nombre, "hueso", h), "export": True, "mirror_uv": False, "isOpen": False, "locked": False, "visibility": True, "autouv": 0, "children": por[h]+[rama(c) for c in hijos.get(h, [])]}
    A = []
    for a, P in L:
        an = {ident(nombre, "hueso", h): {"name": h, "type": "bone", "keyframes": [{"channel": c, "data_points": [{q: str(num(x, 3)) for q, x in zip("xyz", v)}], "time": round(t, 4), "interpolation": "linear"} for c, k in cs.items() for t, v in k]} for h, cs in P.items()}
        A.append({"uuid": ident(nombre, "anim", a.nombre), "name": a.nombre, "loop": "loop" if a.bucle is True else "hold" if a.bucle else "once", "override": False, "length": a.dura, "snapping": 24, "selected": False, "anim_time_update": "", "blend_weight": "", "start_delay": "", "loop_delay": "", "animators": an})
    b = io.BytesIO(); Image.fromarray(tex).save(b, "PNG", optimize=True)
    T = [{"name": nombre+".png", "id": "0", "width": m.tam[0], "height": m.tam[1], "uv_width": m.tam[0], "uv_height": m.tam[1], "particle": False, "visible": True, "internal": True, "saved": True, "uuid": ident(nombre, "textura"), "source": "data:image/png;base64,"+base64.b64encode(b.getvalue()).decode()}]
    json.dump({"meta": {"format_version": "4.10", "model_format": "bedrock", "box_uv": False}, "name": nombre, "model_identifier": nombre, "visible_box": [22, 9, 3], "resolution": {"width": m.tam[0], "height": m.tam[1]}, "elements": el, "outliner": [rama(h) for h in hijos[None]], "textures": T, "animations": A}, open(archivo, "w"), separators=(",", ":"))

def saca(base, m, nombre, tex, L, png):
    for r in ("geo/entity", "animations/entity", os.path.dirname(png)): os.makedirs(base+"/"+r, exist_ok=True)
    L = [(a, pistas(a)) for a in L]; json.dump(geo(m, nombre), open(base+"/geo/entity/%s.geo.json" % nombre, "w"), separators=(",", ":")); json.dump(animacion(L), open(base+"/animations/entity/%s.animation.json" % nombre, "w"), separators=(",", ":")); Image.fromarray(tex).save(base+"/"+png, optimize=True); bbmodel(m, nombre, tex, L, AQUI+"/%s.bbmodel" % nombre)
    print("%-26s %4d cubos %3d huesos textura %s  geo %d KB  anim %d KB  (%d animaciones)" % (nombre, len(m.cubos), len(m.orden), m.tam, os.path.getsize(base+"/geo/entity/%s.geo.json" % nombre)//1024, os.path.getsize(base+"/animations/entity/%s.animation.json" % nombre)//1024, len(L)))
if __name__ == "__main__":
    for e in forma.EDADES:
        m = forma.dragon(e); tex, _ = montaje.hornea(m); L = animaciones.todas(e); saca(sys.argv[1], m, "dragon_sombrio_"+e["nombre"], tex, L, "textures/entity/dragon_sombrio/%s.png" % e["nombre"])
        for a in ("caminar", "correr", "acechar"): print("   ", a, "%.2f bloques por ciclo de %.2f s" % (animaciones.ZANCADA[a], next(x.dura for x in L if x.nombre == a)), end="")
        print("\n    lomo %.2f, cabeza %.1f, morro %s" % ((e["pecho"][1]+e["Wp"][1]/2)/16, m.H0[1]/16, np.round((m.H0+[0, 0, -35*e["cabeza"]*e["hocico"]])/16, 2)))
    import huevo; huevo.saca(sys.argv[1])
