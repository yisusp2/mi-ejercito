"""Convierte la anatomia en mallas: piel, placas de roca, cuernos, garras, dientes y mechones."""
import numpy as np
from skimage.measure import marching_cubes
from scipy.spatial import ConvexHull, cKDTree
import pyfqmr
import forma as F
from ruido import noise, cells

rng = np.random.default_rng(7)

def norm(v): return v/np.maximum(np.linalg.norm(v, axis=-1, keepdims=True), 1e-9)

def gradiente(f, p, e=.004):
    g = np.zeros_like(p)
    for i in range(3):
        d = np.zeros(3); d[i] = e
        g[:, i] = f(p+d)-f(p-d)
    return norm(g)

def rejilla(f, lo, hi, h):
    ax = [np.arange(a, b+h, h) for a, b in zip(lo, hi)]
    g = np.stack(np.meshgrid(*ax, indexing="ij"), -1)
    v = np.stack([f(s) for s in g])
    vert, tri, _, _ = marching_cubes(v, 0, spacing=(h,)*3)
    return vert+np.array(lo), tri[:, ::-1]

def orienta(v, t, n):
    """Caras hacia fuera, segun las normales."""
    c = np.cross(v[t[:, 1]]-v[t[:, 0]], v[t[:, 2]]-v[t[:, 0]])
    mal = (c*n[t].mean(1)).sum(1) < 0
    t = t.copy(); t[mal] = t[mal][:, ::-1]
    return t

def reduce(v, t, n):
    s = pyfqmr.Simplify(); s.setMesh(v, t)
    s.simplify_mesh(target_count=n, aggressiveness=5, preserve_border=True, verbose=False)
    v, t, _ = s.getMesh()
    return np.asarray(v, float), np.asarray(t, int)

class Pieza:
    def __init__(s, nombre, v, t, n, w, **k):
        s.nombre, s.v, s.t, s.n, s.w = nombre, v, t, n, w
        s.escala = k.get("escala", 1.0); s.tono = k.get("tono", 0)

def rigido(n, hueso):
    w = np.zeros((n, len(F.HUESOS))); w[:, F.INDICE[hueso]] = 1; return w

def alisa(v, t, w, veces):
    from scipy.sparse import coo_matrix, diags
    n = len(v); e = np.concatenate([t[:, [0, 1]], t[:, [1, 2]], t[:, [2, 0]]]); e = np.concatenate([e, e[:, ::-1]])
    a = coo_matrix((np.ones(len(e)), (e[:, 0], e[:, 1])), (n, n)).tocsr(); a.data[:] = 1
    a = diags(1/np.maximum(np.asarray(a.sum(1)).ravel(), 1)) @ a
    for _ in range(veces): w = .5*w + .5*(a @ w)
    return w

def piel(n_cuerpo, n_cabeza, n_mand):
    out = []
    v, t = rejilla(F.cuerpo, (-.62, -.02, -1.3), (.62, 1.62, .98), .017)
    w = alisa(v, t, F.pesos(v), 6)
    vi, ti = reduce(v, t, n_cuerpo)
    _, i = cKDTree(v).query(vi)
    n = gradiente(F.cuerpo, vi); out.append(Pieza("cuerpo", vi, orienta(vi, ti, n), n, w[i]))
    v, t = rejilla(F.cabeza, (-.36, .85, .72), (.36, 1.42, 1.46), .0095)
    vi, ti = reduce(v, t, n_cabeza); n = gradiente(F.cabeza, vi, .003)
    w = rigido(len(vi), "cabeza")
    for s, x in (("I", 1), ("D", -1)):
        k = np.clip((vi[:, 0]*x-.20)/.05, 0, 1); w[:, F.INDICE["oreja"+s]] = k; w[:, F.INDICE["cabeza"]] -= k
    k = np.clip((.92-vi[:, 2])/.16, 0, 1)*.6; w *= (1-k)[:, None]; w[:, F.INDICE["cuello"]] += k
    out.append(Pieza("cabeza", vi, orienta(vi, ti, n), n, w, escala=1.9))
    v, t = rejilla(F.mandibula, (-.2, .84, .95), (.2, 1.08, 1.41), .0085)
    vi, ti = reduce(v, t, n_mand); n = gradiente(F.mandibula, vi, .003)
    out.append(Pieza("mandibula", vi, orienta(vi, ti, n), n, rigido(len(vi), "mandibula"), escala=1.6))
    return out

def esfera(c, r, a, b, tapa=None):
    v = []
    for i in range(a+1):
        th = np.pi*i/a
        for j in range(b):
            ph = 2*np.pi*j/b; v.append((np.sin(th)*np.cos(ph), np.cos(th), np.sin(th)*np.sin(ph)))
    v = np.array(v); t = []
    for i in range(a):
        for j in range(b):
            p, q = i*b+j, i*b+(j+1) % b
            t += [(p, q, q+b), (p, q+b, p+b)]
    return v*r+np.array(c), np.array(t), v

def ojos(det):
    out = []
    for s, x in (("I", 1), ("D", -1)):
        c = np.array(F.OJO)*(x, 1, 1)
        v, t, n = esfera((0, 0, 0), 1, det, det+2)
        v = v[:, [0, 2, 1]]; n = n[:, [0, 2, 1]]                       # polo hacia delante
        keep = v[t][:, :, 2].mean(1) > .1
        a = norm(np.array([[x*.42, -.03, 1.0]]))[0]                       # mira algo hacia fuera
        R = np.stack([norm(np.cross([[0, 1, 0]], a[None]))[0], np.zeros(3), a], 1); R[:, 1] = np.cross(R[:, 2], R[:, 0])
        vv = v @ R.T*F.R_OJO+c; nn = n @ R.T
        out.append(Pieza("ojo"+s, vv, orienta(vv, t[keep], nn), nn, rigido(len(vv), "cabeza"), escala=4.0, tono=5))
        # parpado: medio casquete que gira sobre el centro del ojo
        keep = v[t][:, :, 1].mean(1) > .12
        vv = v @ R.T*(F.R_OJO*1.10)+c
        out.append(Pieza("parpado"+s, vv, orienta(vv, t[keep], nn), nn, rigido(len(vv), "parpado"+s), escala=1.3, tono=1))
    return out

def tubo(c, r, lados, giro=0., plano=1., relieve=None):
    """Tubo que sigue una curva; cierra en punta."""
    c = np.array(c, float); m = len(c); d = norm(np.gradient(c, axis=0))
    u = norm(np.cross(d[0], [.3, .2, 1.])); v, n = [], []
    for i in range(m):
        u = norm(u - d[i]*(u @ d[i])); w = np.cross(d[i], u)
        for j in range(lados):
            a = 2*np.pi*j/lados + giro*i
            k = np.cos(a)*u + plano*np.sin(a)*w
            q = r[i]*(1+(relieve(i, j) if relieve else 0))
            v.append(c[i]+k*q); n.append(norm(np.cos(a)*u+np.sin(a)*w/plano))
    t = []
    for i in range(m-1):
        for j in range(lados):
            p, q = i*lados+j, i*lados+(j+1) % lados
            t += [(p, q, q+lados), (p, q+lados, p+lados)]
    v, n, t = np.array(v), np.array(n), np.array(t)
    return v, orienta(v, t, n), n

def curva(p, m):
    from scipy.interpolate import CubicSpline
    p = np.array(p, float); s = np.r_[0, np.cumsum(np.linalg.norm(np.diff(p, axis=0), axis=1))]
    return CubicSpline(s, p)(np.linspace(0, s[-1], m))

CUERNO_ALTO = [(.10, 1.25, 1.00), (.17, 1.345, .985), (.29, 1.405, .975), (.405, 1.485, .985), (.455, 1.61, 1.01), (.43, 1.735, 1.045), (.375, 1.83, 1.075)]
CUERNO_BAJO = [(.13, 1.215, 1.02), (.23, 1.215, 1.02), (.36, 1.175, 1.04), (.50, 1.185, 1.075), (.60, 1.27, 1.11), (.625, 1.385, 1.14), (.595, 1.49, 1.165)]

def cuernos(m, lados):
    out = []
    for s, x in (("I", 1), ("D", -1)):
        for c, r0, q in ((CUERNO_ALTO, .082, 0), (CUERNO_BAJO, .070, 1)):
            k = np.array(c)*(x, 1, 1); u = np.linspace(0, 1, m)
            r = r0*(1-u**1.35)*(.93+.07*np.cos(u*3)) + .002
            anillo = lambda i, j: (.075*((i % 2)*2-1)*(1-u[i])**.6 + .05*np.sin(j*2.4+i*.9+q)) if 0 < i < m-2 else 0
            v, t, n = tubo(curva(k, m), r, lados, .06, .86, anillo)
            out.append(Pieza("cuerno%s%d" % (s, q), v, t, n, rigido(len(v), "cuerno"+s), escala=1.0, tono=2))
    return out

def garras(m, lados):
    out = []
    for s, x in (("I", 1), ("D", -1)):
        for (cx, y, z, dxs, L, R, h) in ((.355, .068, .690, (-.105, -.036, .036, .105), .112, .0275, "dedosM"), (.30, .056, -.342, (-.085, -.029, .029, .085), .085, .0225, "dedosP")):
            for dx in dxs:
                b = np.array([(cx+dx)*x*F.ANCHO, y, z-abs(dx)*.45])
                ab = dx*x*.9
                c = [b, b+(ab*.12, .022, L*.33), b+(ab*.3, .004, L*.70), b+(ab*.42, -y+.004, L)]
                u = np.linspace(0, 1, m)
                v, t, n = tubo(curva(c, m), R*(1-u**1.5)+.0012, lados, 0, .8)
                out.append(Pieza("garra", v, t, n, rigido(len(v), h+s), escala=.9, tono=3))
    return out

def dientes(m, lados):
    out = []
    def uno(b, p, r, h):
        b, p = np.array(b), np.array(p); u = np.linspace(0, 1, m)
        c = curva([b, b+(p-b)*.55+np.array([0, 0, .006]), p], m)
        v, t, n = tubo(F.real(c), r*(1-u**1.6)+.0008, lados)
        out.append(Pieza("diente", v, t, n, rigido(len(v), h), escala=1.0, tono=4))
    for x in (1, -1):
        uno((.056*x, 1.000, 1.362), (.063*x, .888, 1.372), .0165, "cabeza")       # colmillo de arriba
        for i, (dx, z, l) in enumerate(((.012, 1.388, .030), (.033, 1.384, .036))): uno((dx*x, .992, z), (dx*x, .992-l, z+.002), .0085, "cabeza")
        for i in range(3): uno((.066*x, .994, 1.315-i*.045), (.068*x, .952-(i == 1)*.008, 1.315-i*.045), .012, "cabeza")
        uno((.047*x, .935, 1.338), (.058*x, 1.032, 1.352), .0145, "mandibula")     # colmillo de abajo
        for i, dx in enumerate((.010, .028)): uno((dx*x, .945, 1.352), (dx*x, .985, 1.358), .0075, "mandibula")
        for i in range(3): uno((.058*x, .945, 1.285-i*.045), (.060*x, .992, 1.285-i*.045), .011, "mandibula")
    return out

def lengua(a, b):
    v, t, n = esfera((0, 0, 0), 1, a, b)
    v = F.real(v*(.036, .015, .115)+np.array([0, .957, 1.225])); v[:, 1] += np.clip(v[:, 2]-1.25, 0, 1)*.10
    n = norm(n/np.array([.036, .015, .115]))
    return [Pieza("lengua", v, orienta(v, t, n), n, rigido(len(v), "mandibula"), escala=1.0, tono=6)]

def sobre(f, o, d):
    """Punto de la piel visto desde fuera en la direccion d."""
    o, d = np.array(o, float), norm(np.array(d, float)); s = 1.6
    for _ in range(90): s -= f((o+d*s)[None])[0]*.8
    q = o+d*s; return q, gradiente(f, q[None])[0]

def mosaico(f, semillas, lados, seed):
    """Placas que nacen de la propia piel: cada una llega hasta su vecina y deja solo una grieta. Alzadas por detras, como tejas."""
    r = np.random.default_rng(seed); out = []
    Q = [sobre(f, o, d) for o, d, *_ in semillas]
    for i, (o, d, tam, alto, w, atras) in enumerate(semillas):
        q, n = Q[i]; u = np.array(atras, float); u = norm(u-n*(u @ n)); e = np.cross(n, u); R = []
        for j in range(lados):
            t = 2*np.pi*(j+r.uniform(-.25, .25))/lados; k = u*np.cos(t)+e*np.sin(t)
            rad = tam*r.uniform(.88, 1.12)*(1+.18*np.cos(t))
            for m, (p, _) in enumerate(Q):                                  # mediatriz con cada vecina
                if m == i: continue
                v = p-q; c = v @ k
                if c > 1e-6: rad = min(rad, (v @ v)*(tam/(tam+semillas[m][2]))/c-.006)
            R.append((k, max(rad, tam*.3)))
        aros = []
        for esc, al in ((1.02, -.35), (1.0, .42), (.72, .92), (0, 1.0)):
            ps = np.array([q+k*rad*esc for k, rad in R]) if esc else q[None].copy()
            for _ in range(3): ps -= gradiente(f, ps)*f(ps)[:, None]
            nn = norm(gradiente(f, ps)*.6+n*.4); inc = ((ps-q) @ u)/tam
            ps = ps+nn*(np.ones(len(ps))*alto*(al+(.38*inc if al > 0 else 0)+(r.uniform(-.10, .10, len(ps)) if al > 0 else 0)))[:, None]
            aros.append(ps)
        v, t, nn = [], [], []; dentro = q-n*alto*2
        def cara(ps):                                                       # normal plana y vertices propios: roca partida
            ps = np.array(ps); m = np.cross(ps[1]-ps[0], ps[-1]-ps[0])+np.cross(ps[2]-ps[1], ps[0]-ps[1]); m = m/(np.linalg.norm(m)+1e-12)
            if m @ (ps.mean(0)-dentro) < 0: m = -m; ps = ps[::-1]
            k = len(v); v.extend(ps); nn.extend([m]*len(ps)); t.append((k, k+1, k+2))
            if len(ps) == 4: t.append((k, k+2, k+3))
        for j in range(lados):
            k = (j+1) % lados
            cara((aros[0][j], aros[0][k], aros[1][k], aros[1][j])); cara((aros[1][j], aros[1][k], aros[2][k], aros[2][j])); cara((aros[2][j], aros[2][k], aros[3][0]))
        out.append(Pieza("placa", np.array(v), np.array(t), np.array(nn), w(q, len(v)), escala=1.05, tono=2))
        out[-1].centro, out[-1].radio = q, tam
    return out

def placas(lados=8):
    piel_ = lambda q, k: np.repeat(F.pesos(q[None]), k, 0)
    fijo = lambda h: (lambda q, k: rigido(k, h))
    atras = (0, 0, -1); S = []
    for z, t, h in ((.47, .115, .050), (.29, .135, .062), (.09, .14, .062), (-.11, .13, .054), (-.29, .12, .046), (-.46, .11, .042), (-.61, .095, .036), (-.74, .075, .030)):
        S.append(((0, .95, z), (0, 1, 0), t, h, piel_, atras))
    for x in (1, -1):
        for z, a, t, h in ((.40, 42, .115, .050), (.20, 44, .13, .058), (-.01, 44, .13, .055), (-.21, 44, .12, .046), (-.39, 44, .105, .040), (-.55, 44, .09, .034)):
            S.append(((0, .98, z), (x*np.sin(np.radians(a)), np.cos(np.radians(a)), 0), t, h, piel_, (x*.3, -.2, -1)))
        for y, z, d, t, h in ((1.20, .33, (1, .42, 0), .115, .055), (1.03, .40, (1, .10, .15), .115, .055), (1.02, .20, (1, .12, -.15), .10, .046), (.86, .42, (1, -.05, .2), .095, .044), (.86, .26, (1, 0, -.25), .08, .036)):
            S.append(((.08*x, y, z), (d[0]*x, d[1], d[2]), t, h, piel_, (0, -1, -.3)))
        for y, z, t, h in ((.98, -.50, .085, .032), (.84, -.54, .085, .034), (.71, -.52, .07, .028)):
            S.append(((.05*x, y, z), (x, .1, 0), t, h, piel_, (0, -1, -.1)))
    out = mosaico(F.cuerpo, S, lados, 5); S = []
    for s, x in (("I", 1), ("D", -1)):
        for y, t in ((.44, .065), (.33, .058), (.235, .048)):
            S.append(((.36*x*F.ANCHO, y, .36), (x*.35, .08, 1), t, .026, fijo("antebrazo"+s), (0, -1, 0)))
    out += mosaico(F.cuerpo, S, lados-1, 6); S = []
    for x in (1, -1):
        S += [((.0, 1.16, 1.0), (x*.36, .80, 1.0), .050, .017, fijo("cabeza"), (0, .6, -1)), ((.0, 1.16, 1.0), (x*.62, 1, .55), .062, .024, fijo("cabeza"), (0, .3, -1)),
              ((.0, 1.12, 1.0), (x*1, .55, .52), .045, .016, fijo("cabeza"), (x, .3, -.5))]
    S += [((0, 1.14, 1.0), (0, .60, 1), .040, .013, fijo("cabeza"), (0, .6, -1)), ((0, 1.15, 1.0), (0, 1, .85), .055, .022, fijo("cabeza"), (0, .3, -1)), ((0, 1.15, 1.0), (0, 1, .25), .07, .030, fijo("cabeza"), (0, .1, -1))]
    return out+mosaico(F.cabeza, S, lados-1, 8)

def cristales(lados=5):
    """Pequenas formaciones minerales que brotan entre las placas."""
    out = []; r = np.random.default_rng(3)
    for (o, d, h, k) in (((.10, 1.0, .16), (.35, 1, 0), "pecho", 4), ((-.13, 1.0, .33), (-.4, 1, .1), "pecho", 4), ((.12, .98, -.20), (.45, 1, 0), "cuerpo", 3), ((-.08, .98, -.38), (-.3, 1, 0), "cadera", 3),
                         ((.12, 1.08, .32), (1, .35, .05), "hombroI", 3), ((-.12, 1.08, .32), (-1, .35, .05), "hombroD", 3)):
        q, n = sobre(F.cuerpo, o, d)
        for i in range(k):
            e = norm(n+r.normal(0, .33, 3)); L = r.uniform(.07, .15); R = L*r.uniform(.17, .25); b = q+r.normal(0, .035, 3)*(1, .2, 1)-e*.02
            v, t, nn = tubo([b, b+e*L*.72, b+e*L], [R, R*.88, .001], lados, r.uniform(0, 1))
            v = v[t].reshape(-1, 3); m = norm(np.cross(v[1::3]-v[0::3], v[2::3]-v[0::3])); ok = np.linalg.norm(np.cross(v[1::3]-v[0::3], v[2::3]-v[0::3]), axis=1) > 1e-9
            v = v.reshape(-1, 3, 3)[ok].reshape(-1, 3); m = np.repeat(m[ok], 3, 0)
            out.append(Pieza("cristal", v, np.arange(len(v)).reshape(-1, 3), m, rigido(len(v), h) if h[0] == "h" else np.repeat(F.pesos(q[None]), len(v), 0), tono=7))
    return out

# ---------------------------------------------------------------- pelo
def corriente(p, cabeza):
    """Hacia donde cae el pelo en cada punto."""
    ax = np.sign(p[:, 0])*np.clip(np.abs(p[:, 0])/.2, 0, 1); z = p[:, 2]; y = p[:, 1]
    d = np.stack([ax*.35, -np.clip(1.55-y, .25, 1.2), -np.clip((1.0-y)*-1.6+.55, .12, 1.0)*np.ones_like(z)], 1)
    frente = np.clip((z-.42)/.2, 0, 1)*np.clip((1.0-y)/.15, 0, 1)
    d[:, 2] = d[:, 2]*(1-frente)-.02*frente
    if cabeza:   # melena que enmarca la cara
        r = p-np.array([0, 1.10, 1.05]); d = np.stack([r[:, 0]*3.2, r[:, 1]*2.4-.42, np.full(len(p), -.75)], 1)
        barba = np.clip((1.0-y)/.06, 0, 1)[:, None]; d = d*(1-barba)+np.array([[0, -1, .05]])*barba
    return norm(d)

def largo(p):
    x, y, z = np.abs(p[:, 0]), p[:, 1], p[:, 2]
    L = np.interp(z, [-1.2, -.8, -.45, -.10, .15, .45, .8], [.13, .12, .13, .20, .32, .40, .42])
    L *= np.interp(y, [.05, .20, .34, .55, .75, 1.2, 1.5], [0, .10, .42, .62, 1.0, 1.0, .72])
    atras = z < -.28
    L = np.where(atras & (y < .72), L*np.interp(y, [.2, .35, .72], [0, .55, 1]), L)
    panza = np.clip((.66-y)/.1, 0, 1)*np.clip((.22-x)/.08, 0, 1)*np.interp(z, [-.6, -.3, .5, .7], [0, 1, 1, 1])
    return np.maximum(L, panza*.17)

def en_malla(v, t, n, k, r):
    a = np.linalg.norm(np.cross(v[t[:, 1]]-v[t[:, 0]], v[t[:, 2]]-v[t[:, 0]]), axis=1)
    i = r.choice(len(t), k, p=a/a.sum()); u, w = r.random(k), r.random(k); m = u+w > 1; u[m], w[m] = 1-u[m], 1-w[m]
    b = np.stack([1-u-w, u, w], 1)
    return (v[t[i]]*b[..., None]).sum(1), norm((n[t[i]]*b[..., None]).sum(1)), i, b

def poisson(p, radio, maximo):
    arbol = cKDTree(p); vivo = np.ones(len(p), bool); el = []
    for i in range(len(p)):
        if not vivo[i]: continue
        el.append(i)
        for j in arbol.query_ball_point(p[i], radio[i]): vivo[j] = False
        if len(el) >= maximo: break
    return np.array(el)

def mechones(piezas, rocas, maximo, tramos, ancho=1.0, dens=1.0, dobles=True):
    """Mechones curvos en forma de teja, que crecen de la piel y no atraviesan el cuerpo."""
    cuerpo, cab, mand = piezas[:3]; r = np.random.default_rng(21); M = []
    centros = np.array([q.centro for q in rocas]) if rocas else np.zeros((0, 3))
    radios = np.array([q.radio for q in rocas])
    f = lambda q: np.minimum(F.cuerpo(q), F.cabeza(q))
    for quien, pz, k in ((0, cuerpo, 26000), (1, cab, 16000), (2, mand, 5000)):
        p, n, i, b = en_malla(pz.v, pz.t, pz.n, k, r); w = (pz.w[pz.t[i]]*b[..., None]).sum(1)
        if quien == 0:
            L = largo(p); ok = (L > .035) & (F.cabeza(p) > .0)
            ok &= ~((p[:, 1] < .30))
        elif quien == 1:
            L = np.interp(p[:, 1], [.95, 1.05, 1.2, 1.35], [.38, .38, .33, .30])
            cara = np.clip((p[:, 2]-1.04)/.05, 0, 1)*(np.abs(p[:, 0]) < .15)
            ok = (p[:, 2] < 1.115) & (p[:, 2] > .80) & (cara < .5) & (np.abs(p[:, 0]) < .23)
            ok &= ~((p[:, 1] > 1.23) & (p[:, 2] > 1.02) & (np.abs(p[:, 0]) < .12))
        else:
            L = np.full(len(p), .25); L = np.where(p[:, 2] > 1.18, .42-np.abs(p[:, 0])*1.2, .27); ok = (n[:, 1] < -.05) & (p[:, 1] < .945)
        if len(centros):
            d = np.linalg.norm(p[:, None]-centros[None], axis=2)/radios[None]; ok &= d.min(1) > .80
            borde = np.clip((d.min(1)-.80)/.7, 0, 1); L = L*(.42+.58*borde)
        p, n, w, L = p[ok], n[ok], w[ok], L[ok]
        if len(centros):                                                    # el pelo no tapa la placa que tiene debajo
            fl = corriente(p, quien > 0); fl = norm(fl-n*(fl*n).sum(1, keepdims=True))
            for c, rd in zip(centros, radios):
                v_ = c-p; a = (v_*fl).sum(1); lat = np.linalg.norm(v_-fl*a[:, None], axis=1)
                tapa = (a > 0) & (lat < rd*1.05); L = np.where(tapa, np.minimum(L, np.maximum(np.where(p[:, 2] > .40, .15, .06), a-rd*.55)), L)
        rad = np.clip(L*.24, .036, .080)/np.sqrt(dens)
        s = poisson(p, rad, maximo)
        fl = corriente(p[s], quien > 0)
        for j, q in enumerate(s):
            M.append((p[q], n[q], fl[j], L[q]*r.uniform(.8, 1.22), w[q], quien, r.random(4)))
    P, N, T, UV, W, C, S = [], [], [], [], [], [], []
    base = np.array([m[0] for m in M]); nn = np.array([m[1] for m in M]); fl = np.array([m[2] for m in M]); L = np.array([m[3] for m in M]); az = np.array([m[6] for m in M])
    lado = norm(np.cross(fl, nn)); fl = norm(fl-nn*(fl*nn).sum(1, keepdims=True)*.85 + lado*((az[:, :1]-.5)*.55))
    lev = .22+.34*az[:, 1:2]; d = norm(fl*(1-lev)+nn*lev); q = base-nn*.012; cam = [q]; paso = (L/tramos)[:, None]
    for i in range(tramos):
        q = q+d*paso; e = f(q); piso = .012+.05*(i+1)/tramos*L/.25*(.4+az[:, 2])
        g = gradiente(f, q); q = q+g*np.maximum(piso-e, 0)[:, None]; cam.append(q)
        d = norm(d*.72+np.array([[0, -.30, 0]])*np.clip(L/.22, .2, 1.1)[:, None]+fl*.18+lado*((az[:, 3:4]-.5)*.5*np.sin(i*1.7+az[:, :1]*6)))
    cam = np.array(cam)                                                    # tramos+1, mechones, 3
    an = np.clip(L*.36, .052, .125)*ancho*(.85+.3*az[:, 0])
    var = (az[:, 2]*12).astype(int) % 12
    columnas = (-1, 0, 1) if dobles else (-1, 1)
    for m in range(len(M)):
        b0 = len(P)
        for i in range(tramos+1):
            t = i/tramos; e = norm(cam[min(i+1, tramos), m]-cam[max(i-1, 0), m]); u = norm(np.cross(e, nn[m])); up = np.cross(u, e)
            anch = an[m]*(.80+.35*np.sin(np.pi*min(t*1.15, 1)))*.5
            for c in columnas:
                P.append(cam[i, m]+u*c*anch-up*abs(c)*anch*.45*dobles)
                N.append(norm(up*.75+nn[m]*.5+u*c*.42)); UV.append(((var[m]+.5+c*.47)/12, t)); W.append(M[m][4]); S.append((t*t*L[m]*1.0, az[m, 0]))
                C.append((t, base[m, 1], base[m, 2], M[m][5]+az[m, 3]*.99))
        k = len(columnas)
        for i in range(tramos):
            for c in range(k-1):
                a = b0+i*k+c; T.append((a, a+1, a+1+k, a+k))
    return dict(v=np.array(P), n=np.array(N), q=np.array(T), uv=np.array(UV), w=np.array(W), c=np.array(C), s=np.array(S), k=len(M))
