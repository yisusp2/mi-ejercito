"""Anatomia del Devorador Abisal: huesos y piezas de malla en rejilla.  x = izquierda, y = arriba, z = al frente, en bloques."""
import numpy as np

CENTRO = 3.0                      # altura del eje del cuerpo sobre la base de la entidad
# ---------- Huesos ----------
# Cada articulacion de la espalda tiene dos capas: la de las acciones (_a) y la de la natacion, que se suman.
ESPINA = [("lomo1", -2.5), ("lomo2", -5.5), ("cola1", -8.5), ("cola2", -11.0), ("cola3", -13.5), ("cola4", -15.8), ("cola5", -17.8), ("caudal", -19.3)]
HUESOS = [("raiz", None, (0, CENTRO, 0)), ("raiz_g", "raiz", (0, CENTRO, 0)), ("raiz_a", "raiz_g", (0, CENTRO, 0)), ("pecho", "raiz_a", (0, CENTRO, .5)),
          ("cuello_a", "pecho", (0, 3.0, 2.9)), ("cuello", "cuello_a", (0, 3.0, 2.9)), ("cabeza_a", "cuello", (0, 3.0, 5.0)), ("cabeza", "cabeza_a", (0, 3.0, 5.0)),
          ("mandibula_a", "cabeza", (0, 2.45, 5.5)), ("mandibula", "mandibula_a", (0, 2.45, 5.5))]
_p = "pecho"
for n, z in ESPINA:
    HUESOS += [(n+"_a", _p, (0, CENTRO+.05, z)), (n, n+"_a", (0, CENTRO+.05, z))]; _p = n
HUESOS += [("dorsal", "pecho", (0, 5.4, -1.5)), ("dorsal2", "lomo2", (0, 5.0, -6.5))]
for s, x in (("I", 1), ("D", -1)):
    HUESOS += [("aleta%s_g" % s, "pecho", (x*2.65, 1.65, 1.3)), ("aleta%s_a" % s, "aleta%s_g" % s, (x*2.65, 1.65, 1.3)), ("aleta"+s, "aleta%s_a" % s, (x*2.65, 1.65, 1.3)),
               ("aleta2"+s, "aleta"+s, (x*4.0, 1.12, .5)), ("aleta3"+s, "aleta2"+s, (x*5.0, .62, -.9)), ("pelvica"+s, "lomo2", (x*1.5, 1.6, -7.0))]
    for k in range(4): HUESOS.append(("branquia%d%s" % (k+1, s), "cuello" if k < 2 else "pecho", (x*2.75, 2.9, 4.75-k*.70)))
INDICE = {n: i for i, (n, _, _) in enumerate(HUESOS)}

def norm(v): return v/np.maximum(np.linalg.norm(v, axis=-1, keepdims=True), 1e-9)
def suave(x, a, b): t = np.clip((x-a)/(b-a), 0, 1); return t*t*(3-2*t)
def interp(z, tabla):
    from scipy.interpolate import PchipInterpolator
    t = np.array(sorted(tabla), float); return PchipInterpolator(t[:, 0], t[:, 1:])(z)

# ---------- Pesos ----------
_TRAMOS = [("cabeza", 5.0), ("cuello", 2.9), ("pecho", -2.5)]+[(n, ESPINA[i+1][1] if i+1 < len(ESPINA) else -99) for i, (n, _) in enumerate(ESPINA)]
def pesos(z):
    """Reparto por la espalda: cada hueso manda en su tramo y se mezcla con el vecino en la articulacion."""
    z = np.atleast_1d(np.asarray(z, float)); w = np.zeros((len(z), len(HUESOS))); queda = np.ones(len(z))
    for n, fin in _TRAMOS:
        k = suave(z, fin-1.15, fin+1.15) if fin > -90 else np.ones(len(z))
        w[:, INDICE[n]] = queda*k; queda = queda*(1-k)
    return w
def rigido(n, *huesos):
    w = np.zeros((n, len(HUESOS)))
    for h, k in huesos: w[:, INDICE[h]] = k
    return w

class Rejilla:
    """Una pieza: cuadricula de puntos con su material. `par` son dos coordenadas de superficie para pintar."""
    def __init__(s, malla, mat, p, w, par=None, texel=16, isla=None, detalle=0, gira=False, pliegue=False):
        s.malla, s.mat, s.p, s.w, s.texel, s.isla, s.detalle, s.gira = malla, mat, np.asarray(p, float), w, texel, isla, detalle, gira
        m, n = s.p.shape[:2]; s.par = par if par is not None else np.stack(np.meshgrid(np.linspace(0, 1, m), np.linspace(0, 1, n), indexing="ij"), -1)
        s.w = np.asarray(w, float).reshape(m, n, -1)
    def espejo(s):
        r = Rejilla(s.malla, s.mat, s.p*[-1, 1, 1], s.w.copy(), s.par, s.texel, s.isla or id(s), s.detalle, not s.gira); s.isla = r.isla
        for a, b, c in [(INDICE[n], INDICE[n.replace("I", "D")], 0) for n, _, _ in HUESOS if "I" in n]: r.w[..., [a, b]] = r.w[..., [b, a]]
        r.lado = -1; return r

P = []
def pon(r, doble=True):
    P.append(r)
    if doble: P.append(r.espejo())

# ---------- Cuerpo ----------
#        z     medio ancho, alto arriba, alto abajo, centro
CUERPO = [(6.2, 2.15, 1.80, 1.65, 3.05), (4.6, 2.66, 2.30, 2.16, 3.02), (3.0, 3.02, 2.78, 2.60, 3.0), (1.0, 3.28, 3.12, 2.84, 3.0), (-1.0, 3.26, 3.20, 2.78, 3.0),
          (-3.5, 2.95, 2.98, 2.54, 3.02), (-6.0, 2.50, 2.62, 2.22, 3.05), (-8.5, 2.02, 2.22, 1.86, 3.06), (-11, 1.55, 1.84, 1.50, 3.06), (-13.5, 1.14, 1.48, 1.18, 3.06),
          (-16, .80, 1.16, .90, 3.05), (-18, .55, .94, .74, 3.05), (-19.4, .36, .80, .64, 3.05), (-20.3, .10, .54, .44, 3.05)]
def cuerpo(z, a):
    """Punto de la piel: a = 0 en el vientre, 1 en el lomo."""
    z, a = np.broadcast_arrays(np.asarray(z, float), np.asarray(a, float)); W, T, B, C = np.moveaxis(interp(z, CUERPO), -1, 0)
    g = (a-.5)*np.pi; c, s = np.cos(g), np.sin(g)
    x = W*np.sign(c)*np.abs(c)**.86; y = np.where(s > 0, T*np.abs(s)**1.05, -B*np.abs(s)**.80)
    # Musculo del hombro y quilla a los lados de la cola
    x = x+.20*np.exp(-((z-1.2)/1.5)**2-((a-.40)/.13)**2)+.16*np.exp(-((a-.52)/.07)**2)*suave(-z, 11, 16)*(1-suave(-z, 18.6, 20))
    return np.stack([np.where(a*(1-a) < 1e-9, 0, x), C+y, z], -1)
def normal_cuerpo(z, a):
    e = 1e-3; du = cuerpo(z, np.clip(a+e, 0, 1))-cuerpo(z, np.clip(a-e, 0, 1)); dz = cuerpo(z+e, a)-cuerpo(z-e, a); n = np.cross(dz, du); return norm(n)*np.sign((n*(cuerpo(z, a)-[0, 3, 0])*[1, 1, 0]).sum(-1, keepdims=True)+1e-12)

def hash2(i, j, s=0): return (np.sin(i*127.1+j*311.7+s*74.7)*43758.5453) % 1

def piezas():
    P.clear()
    # Tronco y cola
    z = np.r_[np.linspace(6.2, -6, 13), np.linspace(-7, -18, 11), [-19, -19.8, -20.3]]; a = np.linspace(0, 1, 10); Z, A = np.meshgrid(z, a, indexing="ij")
    p = cuerpo(Z, A); i, j = np.indices(Z.shape)
    bul = (hash2(i, j)-.5)*.10*suave(Z, -19, -14)*(A > .02)*(A < .98); p = p+normal_cuerpo(Z, np.clip(A, .01, .99))*bul[..., None]
    pon(Rejilla("cuerpo", "piel", p, pesos(Z.ravel()), np.stack([Z, A], -1)))
    craneo(); mandibula(); branquias(); aletas(); placas(); espolones()
    return P

# ---------- Cabeza ----------
LABIO = [(4.4, 2.35), (5.5, 2.42), (6.6, 2.28), (7.8, 2.02), (9.0, 2.00), (10.2, 2.16), (11.3, 2.22), (12.2, 2.06), (13.0, 2.02)]
#          z    ancho  alto
CRANEO = [(4.4, 2.50, 2.35), (5.5, 2.74, 2.52), (6.5, 2.82, 2.58), (7.5, 2.56, 2.36), (8.5, 2.22, 2.02), (9.5, 1.92, 1.66), (10.5, 1.68, 1.40), (11.5, 1.46, 1.20), (12.3, 1.12, .98), (12.85, .62, .62)]
QUIJADA = [(5.0, 2.50, 1.50), (6.0, 2.64, 1.62), (7.0, 2.50, 1.46), (8.0, 2.18, 1.22), (9.0, 1.88, 1.04), (10.0, 1.66, .96), (11.0, 1.50, .98), (11.8, 1.22, .96), (12.35, .70, .66)]
OJO, R_OJO = np.array([1.93, 3.66, 8.20]), .34
def craneo():
    z = np.array([4.4, 5.1, 5.9, 6.7, 7.4, 8.0, 8.6, 9.3, 10.1, 10.9, 11.6, 12.3, 12.85]); a = np.linspace(0, 1, 9); Z, A = np.meshgrid(z, a, indexing="ij")
    W, H = np.moveaxis(interp(Z, CRANEO), -1, 0); Y = interp(Z, LABIO)[..., 0]; g = A*np.pi/2
    x = W*np.cos(g)**.80; y = Y+H*np.sin(g)**.92
    ceja = np.exp(-((Z-8.0)/1.05)**2-((A-.56)/.10)**2); cuenca = np.exp(-((Z-8.2)/.62)**2-((A-.40)/.11)**2)
    morro = np.exp(-((Z-12.0)/.55)**2-((A-.55)/.2)**2); cresta = np.exp(-((A-.80)/.09)**2)*suave(Z, 4.6, 6)*(1-suave(Z, 10.5, 12))
    belfo = np.exp(-(A/.10)**2)*(.10+.10*np.cos(Z*3.1)); surco = np.exp(-((A-.27)/.07)**2)*suave(Z, 8.6, 9.4)*(1-suave(Z, 11.6, 12.4))
    x = x+ceja*.50-cuenca*.34+belfo-surco*.14+morro*.08; y = y+ceja*.20+morro*.16+cresta*.17-np.exp(-((A-1)/.10)**2)*.12*suave(Z, 5, 7)
    x[:, -1] = 0; p = np.stack([x, y, Z], -1)
    w = rigido(Z.size, ("cabeza", 1)); k = (1-suave(Z.ravel(), 4.3, 5.9))*.6; w *= (1-k)[:, None]; w[:, INDICE["cuello"]] += k
    pon(Rejilla("cabeza", "craneo", p, w, np.stack([Z, A], -1), gira=True))
    _punta("cabeza", "craneo", p[-1], (0, 2.10, 12.98), "cabeza", 0)
    # Paladar
    b = np.linspace(0, 1, 5); pa = np.zeros((len(z), 5, 3))
    for i in range(len(z)):
        x0, y0 = p[i, 0, 0], p[i, 0, 1]; pa[i] = np.stack([x0*(1-b), y0+(.10+.34*b)*np.sqrt(H[i, 0])*np.minimum(b*4, 1)*(1-suave(z[i], 11.8, 12.85)), np.full(5, z[i])], 1)
    pon(Rejilla("cabeza", "boca", pa, w.reshape(len(z), 9, -1)[:, :5], np.stack(np.meshgrid(z, b, indexing="ij"), -1), gira=True))
    dientes("cabeza", "cabeza", p[:, 0], z, -1)
    # Ojos: hundidos bajo la ceja
    u, v = np.meshgrid(np.linspace(0, 1, 5), np.linspace(0, 1, 9), indexing="ij"); e = norm(np.array([.92, .04, .40])); r = norm(np.cross([0, 1, 0], e)); t = np.cross(e, r); th = u*1.5; ph = v*2*np.pi
    q = OJO+R_OJO*(np.cos(th)[..., None]*e+np.sin(th)[..., None]*(np.cos(ph)[..., None]*r+np.sin(ph)[..., None]*t))
    pon(Rejilla("ojos", "ojo", q, rigido(q.shape[0]*q.shape[1], ("cabeza", 1)), np.stack([u, v], -1), texel=26))

def _punta(malla, mat, borde, c, hueso, arriba):
    c = np.array(c, float); m = (borde+c)/2+[0, 0, .10]; m[-1, 0] = 0; p = np.stack([borde, m, np.repeat(c[None], len(borde), 0)])
    pon(Rejilla(malla, mat, p, rigido(p.shape[0]*p.shape[1], (hueso, 1)), np.stack(np.meshgrid([12.9, 12.95, 13], np.linspace(0, 1, len(borde)), indexing="ij"), -1)))

def mandibula():
    z = np.array([5.0, 5.8, 6.6, 7.4, 8.2, 9.0, 9.8, 10.6, 11.3, 11.9, 12.35]); a = np.linspace(0, 1, 7); Z, A = np.meshgrid(z, a, indexing="ij")
    W, D = np.moveaxis(interp(Z, QUIJADA), -1, 0); W = W*.95; Y = interp(Z, LABIO)[..., 0]-.05; g = A*np.pi/2
    x = W*np.cos(g)**.72; y = Y-D*np.sin(g)**.90; mento = np.exp(-((Z-11.5)/.6)**2-((A-.72)/.25)**2); borde = np.exp(-((A-.45)/.13)**2)*(1-suave(Z, 8, 10.5))
    y = y-mento*.22-borde*.10; x = x+borde*.12+np.exp(-(A/.12)**2)*.08*np.cos(Z*2.6+1); x[:, -1] = 0; p = np.stack([x, y, Z], -1)
    w = rigido(Z.size, ("mandibula", 1))
    pon(Rejilla("mandibula", "quijada", p, w, np.stack([Z, A], -1)))
    c = np.array([0, 1.92, 12.50]); m = (p[-1]+c)/2+[0, 0, .08]; m[-1, 0] = 0; q = np.stack([p[-1], m, np.repeat(c[None], 7, 0)])
    pon(Rejilla("mandibula", "quijada", q, rigido(21, ("mandibula", 1)), np.stack(np.meshgrid([12.4, 12.5, 12.6], a, indexing="ij"), -1), gira=True))
    b = np.linspace(0, 1, 5); s = np.zeros((len(z), 5, 3))
    for i in range(len(z)):
        x0, y0 = p[i, 0, 0], p[i, 0, 1]; hondo = .42*D[i, 0]*np.minimum(b*3, 1); len_ = .30*np.exp(-((b-1)/.28)**2)*suave(z[i], 5, 6.5)*(1-suave(z[i], 10.3, 11.3))
        s[i] = np.stack([x0*(1-b), y0-hondo+len_*D[i, 0]*1.2, np.full(5, z[i])], 1)
    pon(Rejilla("mandibula", "lengua", s, w.reshape(len(z), 7, -1)[:, :5], np.stack(np.meshgrid(z, b, indexing="ij"), -1)))
    dientes("mandibula", "mandibula", p[:, 0], z, 1)
    # Piel de la mejilla: une las dos mandibulas y se estira al abrir la boca
    zz = np.array([5.0, 5.8, 6.6, 7.2]); W2 = interp(zz, CRANEO)[:, 0]; y = interp(zz, LABIO)[:, 0]; t = np.linspace(0, 1, 4); q = np.zeros((4, 4, 3)); w = np.zeros((4, 4, len(HUESOS)))
    for j, k in enumerate(t):
        dentro = .16+.30*np.sin(k*np.pi)+.10*np.arange(4)
        q[:, j] = np.stack([W2*(.97-.03*k)-dentro*.5, y+.16-.34*k, zz], 1); w[:, j, INDICE["cabeza"]] = 1-k; w[:, j, INDICE["mandibula"]] = k
    pon(Rejilla("mandibula", "mejilla", q, w.reshape(16, -1)))

def dientes(malla, hueso, labio, z, dy):
    from scipy.interpolate import CubicSpline
    f = CubicSpline(z, labio); arriba = dy < 0
    zs = [7.15, 7.75, 8.25, 8.85, 9.35, 9.95, 10.45, 11.0, 11.5, 11.95, 12.35, 12.7] if arriba else [7.45, 8.0, 8.55, 9.1, 9.65, 10.2, 10.75, 11.25, 11.65, 12.0, 12.25]
    for n, zz in enumerate(zs):
        h = hash2(n, 3 if arriba else 8); largo = (.38+.40*h)*(1+.80*(n % 4 == 1)) if arriba else (.24+.24*h)*(1 if zz < 11.8 else .85); r = .10+.085*largo
        b = f(zz)+np.array([-.10, .05*-dy, 0]); fuera = norm(np.array([1, 0, .15+.9*suave(zz, 11.4, 12.7)])); inc = .20+.20*hash2(n, 5)+(0 if arriba else .10); ang = (hash2(n, 6)-.5)*.35
        eje = norm(fuera*inc+np.array([0, dy, 0])+np.array([0, 0, ang])); rec = norm(fuera*-.55+np.array([0, dy, -.25])); u = norm(np.cross(eje, [0, 0, 1.])); v = np.cross(eje, u); g = []
        for i, t in enumerate((0, .45, .8, 1)):
            c = b+eje*largo*t+rec*largo*.16*t*t; k = r*(1, .80, .42, .03)[i]
            g.append([c+k*(np.cos(q)*u+.8*np.sin(q)*v) for q in np.linspace(0, 2*np.pi, 6)])
        pon(Rejilla("dientes", "diente", np.array(g), rigido(24, (hueso, 1)), texel=16, isla="diente%d" % (n % 3), detalle=1))

# ---------- Branquias ----------
def branquias():
    """Cuatro tapas en media luna que se solapan hacia atras; debajo asoman los filamentos."""
    for k in range(4):
        z0 = 4.55-k*.70; t = np.linspace(.27-.01*k, .66-.03*k, 8); u = np.array([0, .45, .85, 1.0]); g = np.zeros((8, 4, 3)); q = (t-t[0])/(t[-1]-t[0]); alto = np.sin(q*np.pi)**.8
        for j, e in enumerate(u):
            z = z0+.55-e*(.30+.78*alto)-.35*q; g[:, j] = cuerpo(z, t)+normal_cuerpo(z, t)*(.04+.30*alto*(e*(1.25-.5*e)))[:, None]
        m = np.tile([.0, .55, .95, 1.], 8); w = pesos(g[..., 2].ravel())*(1-m)[:, None]; w[:, INDICE["branquia%dI" % (k+1)]] += m
        pon(Rejilla("branquias", "branquia", g, w, gira=True))
        d = g.copy(); n = normal_cuerpo(g[..., 2], np.repeat(t[:, None], 4, 1)); d = g-n*np.array([0, .03, .10, .16])[None, :, None]*alto[:, None, None]; d[:, 3, 2] += .10
        pon(Rejilla("branquias", "filamento", d, w))

def espolones():
    """Puas de hueso que barren hacia atras desde la nuca y el angulo de la mandibula."""
    cu = [("cabeza", .7), ("cuello", .3)]
    for b, d, L, r0, h in (((1.50, 4.72, 5.2), (.34, .52, -1), 2.3, .34, cu), ((2.30, 3.95, 5.1), (.62, .26, -1), 1.9, .30, cu), ((2.60, 3.05, 5.0), (.74, -.02, -1), 1.45, .25, cu),
                           ((2.50, 1.75, 5.9), (.60, -.30, -1), 1.35, .24, [("mandibula", 1)]), ((2.20, 1.15, 6.9), (.50, -.62, -1), .95, .19, [("mandibula", 1)])):
        b, d = np.array(b, float), norm(np.array(d, float)); u = norm(np.cross(d, [0, 1., 0])); v = np.cross(u, d); g = []
        for t in (-.22, .18, .50, .78, 1.0):
            c = b+d*L*t+np.array([0, .30, -.10])*L*max(t, 0)**2*.55; k = r0*(1.15 if t < 0 else max(.02, (1-t)**.8)); g.append([c+k*(np.cos(o)*u+1.25*np.sin(o)*v) for o in np.linspace(0, 2*np.pi, 7)])
        pon(Rejilla("placas", "espolon", np.array(g), rigido(35, *h), isla="espolon%d" % round(L*10)))

# ---------- Aletas ----------
def aleta(malla, f, m, n, grosor, pesos_, texel=16, dos=True):
    """Aleta con radios: f(u, v) da la hoja (u raiz-punta, v borde de ataque-de salida)."""
    u, v = np.meshgrid(np.linspace(0, 1, m), np.linspace(0, 1, n), indexing="ij"); p = f(u, v); du, dv = np.gradient(p, axis=0), np.gradient(p, axis=1); nn = norm(np.cross(du, dv))
    g = grosor*(1-u*.82)*np.sin(np.clip(v*.86+.10, 0, 1)*np.pi)**.7; g = g*(v < .999)*(v > .001)+.0; g[-1] = 0; radio = (np.arange(n) % 2)*.45+.72; g = g*radio[None]
    a, b = p+nn*g[..., None], p-nn*g[..., None]; w = pesos_(u.ravel(), v.ravel(), p.reshape(-1, 3)); par = np.stack([u, v], -1)
    A = Rejilla(malla, "aleta", a, w, par, texel); B = Rejilla(malla, "aleta", b, w, par, texel, gira=True); A.isla = B.isla = "isla_"+malla+str(len(P))
    pon(A, dos); pon(B, dos)

def _mezcla(z, *c):
    """Interpola bordes de una hoja por puntos de control."""
    c = np.array(c, float); from_ = np.linspace(0, 1, len(c)); return np.stack([np.interp(z, from_, c[:, i]) for i in range(3)], -1)
def _curva(z, *c):
    from scipy.interpolate import CubicSpline
    c = np.array(c, float); return CubicSpline(np.linspace(0, 1, len(c)), c)(z)

def _roto(v, n, k, s): return k*(.5+.5*np.cos(v*np.pi*2*n+s))

def aletas():
    def pectoral(u, v):
        a = _curva(u, (2.55, 1.85, 3.05), (3.60, 1.50, 2.85), (4.75, 1.00, 1.65), (5.60, .50, -.35), (6.0, .05, -2.9))
        b = _curva(u, (2.60, 1.45, -.95), (3.35, 1.10, -1.95), (4.25, .75, -2.80), (5.10, .40, -3.35), (5.88, .0, -3.5))
        p = a*(1-v[..., None])+b*v[..., None]; p[..., 1] += .28*np.sin(v*np.pi)*(1-u*.6); p[..., 2] -= _roto(u, 5, .42, 0)*v**4*(u > .05)*(u < .97); return p
    def wp(u, v, p):
        w = np.zeros((len(u), len(HUESOS))); k2 = suave(u, .22, .46); k3 = suave(u, .56, .80); k0 = 1-suave(u, 0, .12)
        w[:, INDICE["aleta3I"]] = k3; w[:, INDICE["aleta2I"]] = (1-k3)*k2; w[:, INDICE["aletaI"]] = (1-k3)*(1-k2)*(1-k0); w[:, INDICE["pecho"]] = (1-k3)*(1-k2)*k0; return w
    aleta("aletas", pectoral, 11, 9, .34, wp)
    def pelvica(u, v):
        a = _curva(u, (1.45, 1.85, -6.3), (2.35, 1.25, -7.1), (3.05, .70, -8.5)); b = _curva(u, (1.25, 1.65, -7.9), (1.95, 1.05, -8.5), (2.95, .62, -8.95)); p = a*(1-v[..., None])+b*v[..., None]; p[..., 2] -= _roto(u, 3, .22, 0)*v**4*(u > .05)*(u < .97); return p
    def wv(u, v, p):
        w = pesos(p[:, 2]); k = suave(u, 0, .25); w *= (1-k)[:, None]; w[:, INDICE["pelvicaI"]] += k; return w
    aleta("aletas", pelvica, 5, 6, .16, wv)
    # Vela dorsal: espinas inclinadas con la membrana recogida entre ellas
    def dorsal(u, v):
        z = .9-v*9.3; base = cuerpo(z, np.ones_like(z)); alto = 3.05*np.sin(np.clip(v*.90+.06, 0, 1)*np.pi)**.62*(1-.42*v); punta = alto*(1-.26*(.5-.5*np.cos(v*np.pi*2*7)))
        p = base.copy(); p[..., 1] += u*punta-.18*(1-u); p[..., 2] -= u*u*1.25+u*.35; return p
    def wd(u, v, p):
        z = .9-v*9.3; w = pesos(z); k = u*.85; d2 = suave(-z, 3.5, 6.5); w *= (1-k)[:, None]; w[:, INDICE["dorsal"]] += k*(1-d2); w[:, INDICE["dorsal2"]] += k*d2; return w
    aleta("aletas", dorsal, 5, 15, .15, wd, dos=False)
    for i in range(8):                                                   # puntas de las espinas
        v = i/7.; uu = np.array([0., .5, 1.]); q = dorsal(uu, np.full(3, v)); d = norm(q[2]-q[1]); c = q[2]; L = .62*(1-.5*v); g = []
        for t, r in ((-.5, .10), (.25, .075), (1, .008)): g.append([c+d*L*t+r*np.array([np.cos(o), 0, np.sin(o)]) for o in np.linspace(0, 2*np.pi, 5)])
        pon(Rejilla("aletas", "espina", np.array(g), wd(np.full(15, 1.), np.full(15, v), np.zeros((15, 3))), isla="espina", detalle=1), False)
    def anal(u, v):
        z = -12.2-v*3.2; p = cuerpo(z, np.zeros_like(z)); p[..., 1] -= u*1.15*np.sin(np.clip(v*.8+.15, 0, 1)*np.pi)*(1-.25*(.5-.5*np.cos(v*np.pi*6)))-.12*(1-u); p[..., 2] -= u*.9; return p
    aleta("aletas", anal, 3, 7, .09, lambda u, v, p: pesos(-12.2-v*3.2), dos=False)
    # Caudal: dos lobulos desiguales, el de abajo mas largo, con radios
    def caudal(u, v):
        t = v*2-1; s = np.abs(t); y = CENTRO+.05+np.where(t > 0, .70, -.56)*np.minimum(s*2.2, 1)*(1-u)+np.where(t > 0, 3.75, -4.15)*np.sin(np.minimum(s, 1)*np.pi/2)**.95*u
        ataque = -18.6-5.2*np.minimum(s*1.02, 1)**1.25*u; z = -18.6-u*(2.9+np.where(t > 0, 2.3, 2.8)*s**1.9)-.34*u*(.5+.5*np.cos(t*np.pi*7)); z = z+(1-u)*.4*(s-.3)
        return np.stack([np.zeros_like(y), y, z], -1)
    aleta("aletas", caudal, 6, 15, .24, lambda u, v, p: rigido(len(u), ("caudal", 1))*suave(u, 0, .22)[:, None]+pesos(np.full(len(u), -18.8))*(1-suave(u, 0, .22))[:, None], dos=False)

# ---------- Placas ----------
def placa(f, n, c, dz, da, alto, mat="placa", w=None, punta=.35, quilla=0., det=0):
    """Escudo que se apoya en una superficie: canto biselado, centro alzado y borde trasero en pico."""
    s = np.array([-1, -.72, 0, .72, 1]); S, T = np.meshgrid(s, s, indexing="ij"); z = c[0]-S*dz/2*(1+punta*np.maximum(S, 0)*(1-np.abs(T))); z = z+(.10*dz)*np.abs(T)*(S < 0); ancho = 1-.24*np.maximum(S, 0)-.14*np.maximum(-S, 0); a = c[1]+T*da/2*ancho
    borde = np.maximum(np.abs(S), np.abs(T)) > .9; h = np.where(borde, -.06, alto*(1-.22*np.maximum(np.abs(S), np.abs(T)))+quilla*(np.abs(T) < .1)*(.4+.6*(S+1)/2))
    a2 = np.where(a > 1, 2-a, a); p = f(z, np.clip(a2, 0, 1)); nn = n(z, np.clip(a2, 0.004, .996)); q = p+nn*h[..., None]; q[..., 0] = np.where(a > 1, -q[..., 0], q[..., 0])
    if abs(c[1]-1) < 1e-6: q[:, 2, 0] = 0
    ww = pesos(np.full(25, c[0])) if w is None else np.repeat(w[None], 25, 0)
    return Rejilla("placas", mat, q, ww, np.stack([S, T], -1), gira=False, detalle=det)

def _sup_craneo(z, a):
    W, H = np.moveaxis(interp(z, CRANEO), -1, 0); Y = interp(z, LABIO)[..., 0]; g = a*np.pi/2; cr = np.exp(-((a-.80)/.09)**2)*suave(z, 4.6, 6)*(1-suave(z, 10.5, 12))
    return np.stack([W*np.cos(g)**.80, Y+H*np.sin(g)**.92+cr*.17, z], -1)
def _nor_craneo(z, a):
    e = 1e-3; du = _sup_craneo(z, a+e)-_sup_craneo(z, np.maximum(a-e, 1e-4)); dz = _sup_craneo(z+e, a)-_sup_craneo(z-e, a); return -norm(np.cross(dz, du))

def placas():
    z = 3.4; i = 0                                                       # fila central, con quilla; bajo la vela son mas bajas
    while z > -18:
        k = np.clip((z+19)/22, .18, 1); bajo = -8.6 < z < .9; d = 1.05*k+.45
        if not bajo: pon(placa(cuerpo, normal_cuerpo, (z, 1.), d*1.25, .26, .20*k+.07, quilla=.34*k+.08), False)
        else: pon(placa(cuerpo, normal_cuerpo, (z, .915), d*1.25, .135, .17*k+.05))
        z -= d*.98; i += 1
    for fila, (a, da, al, z0, z1) in enumerate(((.805, .115, .17, 3.1, -14), (.69, .10, .12, 1.4, -11))):
        z = z0
        while z > z1:
            k = np.clip((z+19)/22, .2, 1); d = (1.0*k+.42)*(1+.25*hash2(int(z*10), fila)); pon(placa(cuerpo, normal_cuerpo, (z, a+.012*np.sin(z*2)), d*1.18, da, al*k+.05, det=fila)); z -= d*(1.0 if fila == 0 else 1.22)
    c = rigido(1, ("cabeza", 1))[0]; cu = rigido(1, ("cabeza", .55), ("cuello", .45))[0]
    for zz, a, dz, da, al, w, q in ((5.1, .80, 1.5, .34, .20, cu, .10), (6.5, .83, 1.5, .30, .19, c, .12), (7.75, .86, 1.2, .25, .15, c, .08), (8.9, .86, 1.15, .24, .12, c, .06), (10.0, .85, 1.0, .25, .10, c, .05),
                                    (5.2, .42, 1.5, .30, .17, cu, .05), (6.55, .50, 1.25, .25, .15, c, .05), (6.5, .22, 1.3, .22, .12, c, 0)):
        pon(placa(_sup_craneo, _nor_craneo, (zz, a), dz, da, al, w=w, quilla=q, punta=.22))
