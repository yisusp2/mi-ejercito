"""Anatomia del Quebrantacumbres: huesos y volumenes (campos de distancia). x izquierda, y arriba, z al frente; en bloques."""
import numpy as np

HUESOS = [  # nombre, padre, pivote
    ("raiz", None, (0, 0, 0)), ("cuerpo", "raiz", (0, .98, -.10)),
    ("cadera", "cuerpo", (0, .96, -.42)), ("pecho", "cuerpo", (0, 1.0, .12)),
    ("cuello", "pecho", (0, 1.08, .58)), ("cabeza", "cuello", (0, 1.10, .90)), ("mandibula", "cabeza", (0, 1.015, 1.03)),
    ("cola1", "cadera", (0, 1.06, -.82)), ("cola2", "cola1", (0, .96, -1.0)), ("cola3", "cola2", (0, .80, -1.11))]
for s, x in (("I", 1), ("D", -1)):
    HUESOS += [("cuerno"+s, "cabeza", (x*.14, 1.25, 1.0)), ("oreja"+s, "cabeza", (x*.19, 1.13, .99)), ("parpado"+s, "cabeza", (x*.098, 1.147, 1.150)),
               ("hombro"+s, "pecho", (x*.27, 1.06, .36)), ("brazo"+s, "hombro"+s, (x*.32, .90, .42)), ("antebrazo"+s, "brazo"+s, (x*.355, .53, .30)),
               ("mano"+s, "antebrazo"+s, (x*.355, .17, .41)), ("dedosM"+s, "mano"+s, (x*.355, .07, .54)),
               ("muslo"+s, "cadera", (x*.25, .88, -.55)), ("pierna"+s, "muslo"+s, (x*.31, .55, -.36)), ("cana"+s, "pierna"+s, (x*.30, .28, -.68)),
               ("pie"+s, "cana"+s, (x*.30, .10, -.60)), ("dedosP"+s, "pie"+s, (x*.30, .06, -.47))]
ANCHO = 1.13  # el cuerpo es mas ancho que alto de pecho
HUESOS = [(n, p, (x*(ANCHO if n[-1] in "ID" and n[:-1] not in ("cuerno", "oreja", "parpado") else 1), y, z)) for n, p, (x, y, z) in HUESOS]
INDICE = {n: i for i, (n, _, _) in enumerate(HUESOS)}
PIV = np.array([p for _, _, p in HUESOS], float)

def smin(a, b, k):
    h = np.clip(.5 + .5*(b-a)/k, 0, 1)
    return b + (a-b)*h - k*h*(1-h)
def smax(a, b, k): return -smin(-a, -b, k)
def elip(p, c, r):
    r = np.array(r, float); q = p - np.array(c, float)
    k0 = np.sqrt(((q/r)**2).sum(-1)); k1 = np.sqrt(((q/(r*r))**2).sum(-1)) + 1e-9
    return k0*(k0-1)/k1
def cono(p, a, b, ra, rb):
    a, b = np.array(a, float), np.array(b, float); ba = b-a; pa = p-a
    t = np.clip((pa @ ba)/(ba @ ba), 0, 1)
    return np.sqrt(((pa - t[..., None]*ba)**2).sum(-1)) - (ra + (rb-ra)*t)
def caja(p, c, m, r):
    q = np.abs(p - np.array(c, float)) - np.array(m, float)
    return np.sqrt((np.maximum(q, 0)**2).sum(-1)) + np.minimum(q.max(-1), 0) - r

def _abs(p):
    q = p.copy(); q[..., 0] = np.sqrt(q[..., 0]**2 + 1e-6); return q

def cuerpo(p):
    p = _abs(p); p[..., 0] /= ANCHO
    d = elip(p, (0, .97, .24), (.39, .42, .46))
    d = smin(d, elip(p, (0, 1.27, .20), (.25, .25, .40)), .16)          # giba
    d = smin(d, elip(p, (0, .92, -.20), (.33, .33, .44)), .14)
    d = smin(d, elip(p, (0, .97, -.55), (.29, .30, .33)), .12)
    d = smin(d, elip(p, (0, .84, .56), (.26, .28, .20)), .12)
    d = smin(d, cono(p, (0, 1.12, .48), (0, 1.10, .90), .33, .22), .12)
    d = smin(d, elip(p, (.27, 1.02, .38), (.17, .32, .24)), .07)         # hombro
    d = smin(d, elip(p, (.20, .87, -.55), (.18, .29, .26)), .07)         # anca
    # pata delantera
    a = cono(p, (.31, .90, .42), (.355, .54, .31), .175, .14)
    a = smin(a, elip(p, (.35, .70, .28), (.10, .17, .11)), .06)
    f = cono(p, (.355, .53, .31), (.355, .17, .41), .14, .118)
    f = smin(f, elip(p, (.375, .43, .35), (.115, .16, .13)), .06)
    a = smin(a, f, .06)
    m = elip(p, (.355, .09, .49), (.155, .115, .18))
    for dx in (-.105, -.036, .036, .105):
        m = smin(m, elip(p, (.355+dx, .062, .635-abs(dx)*.35), (.040, .055, .085)), .022)
    d = smin(d, smin(a, m, .06), .08)
    # pata trasera
    t = cono(p, (.24, .86, -.54), (.31, .56, -.37), .205, .13)
    t = smin(t, cono(p, (.31, .55, -.37), (.30, .28, -.67), .125, .073), .06)
    t = smin(t, elip(p, (.305, .47, -.53), (.085, .13, .10)), .06)       # gemelo
    t = smin(t, cono(p, (.30, .28, -.67), (.30, .11, -.60), .072, .085), .05)
    m = elip(p, (.30, .075, -.52), (.12, .085, .155))
    for dx in (-.085, -.029, .029, .085):
        m = smin(m, elip(p, (.30+dx, .052, -.40-abs(dx)*.3), (.034, .047, .07)), .02)
    d = smin(d, smin(t, m, .05), .08)
    c = smin(cono(p, (0, 1.06, -.80), (0, .95, -1.01), .10, .065), cono(p, (0, .95, -1.01), (0, .72, -1.12), .065, .04), .04)
    return np.maximum(smin(d, c, .07), .004-p[..., 1])

OJO, R_OJO = (.098, 1.147, 1.150), .037
def boca(p):  # hueco entre el paladar y la mandibula
    return caja(p, (0, .985, 1.24), (.062, .018, .15), .025)

CORTE, LARGO_CARA, ANCHO_CARA = 1.10, .74, .20
def plano(p):   # del espacio real al plano en que esta dibujada la cara
    q = np.array(p, float); k = np.clip((q[..., 2]-1.05)/.12, 0, 1)
    q[..., 0] = q[..., 0]/(1+ANCHO_CARA*k); q[..., 2] = np.where(q[..., 2] > CORTE, CORTE+(q[..., 2]-CORTE)/LARGO_CARA, q[..., 2]); return q
def real(p):
    q = np.array(p, float); q[..., 2] = np.where(q[..., 2] > CORTE, CORTE+(q[..., 2]-CORTE)*LARGO_CARA, q[..., 2])
    k = np.clip((q[..., 2]-1.05)/.12, 0, 1); q[..., 0] = q[..., 0]*(1+ANCHO_CARA*k); return q

def cabeza(p):
    p = _abs(plano(p))
    d = elip(p, (0, 1.16, .99), (.205, .185, .21))
    d = smin(d, elip(p, (.135, 1.06, 1.06), (.09, .115, .13)), .05)      # carrillo
    d = smin(d, caja(p, (0, 1.055, 1.25), (.070, .035, .10), .055), .05)  # hocico
    d = smin(d, cono(p, (0, 1.185, 1.10), (0, 1.115, 1.335), .070, .048), .045)
    d = smin(d, elip(p, (.068, 1.018, 1.315), (.068, .064, .082)), .022)   # belfos
    d = smin(d, cono(p, (.022, 1.186, 1.190), (.150, 1.230, 1.12), .044, .048), .024)  # ceja
    d = smin(d, elip(p, (.082, 1.085, 1.185), (.05, .035, .055)), .03)      # pomulo
    d = smax(d, -elip(p, (.103, 1.148, 1.19), (.050, .030, .045)), .014)
    d = smin(d, elip(p, (0, 1.108, 1.385), (.054, .032, .034)), .014)
    d = smin(d, elip(p, (.044, 1.098, 1.385), (.032, .030, .032)), .012)
    d = smax(d, -elip(p, (.036, 1.094, 1.412), (.017, .013, .024)), .008)
    d = smax(d, -cono(p, (0, 1.07, 1.43), (0, 1.00, 1.41), .007, .008), .012)
    d = smax(d, -boca(p), .012)
    d = smax(d, .972 - p[..., 1] + .05*np.clip(p[..., 2]-1.0, -1, 0), .02)
    q = p - np.array([.0, 0, 0])
    o = elip(q, (.235, 1.115, .97), (.085, .042, .026))                 # oreja
    return smin(d, o, .03)

def mandibula(p):
    p = _abs(plano(p))
    d = caja(p, (0, .930, 1.20), (.062, .012, .12), .036)
    d = smin(d, elip(p, (0, .925, 1.315), (.068, .042, .052)), .03)
    d = smin(d, cono(p, (.105, 1.01, 1.03), (.075, .935, 1.14), .042, .036), .03)
    d = smax(d, -caja(p, (0, .985, 1.20), (.038, .022, .125), .016), .012)
    return d

OJO = tuple(real(np.array([OJO]))[0])
HUESOS = [(n, p, tuple(np.array(OJO)*((1 if n[-1] == "I" else -1), 1, 1)) if n.startswith("parpado") else q) for n, p, q in HUESOS]
PIV = np.array([p for _, _, p in HUESOS], float)

SEGMENTOS = {  # tramo que manda cada hueso sobre la piel, y su grosor
    "cadera": ((0, .97, -.34), (0, .97, -.70), .30), "cuerpo": ((0, .95, .02), (0, .95, -.28), .33), "pecho": ((0, 1.05, .12), (0, 1.05, .46), .38),
    "cuello": ((0, 1.10, .62), (0, 1.10, .85), .26), "cola1": ((0, 1.05, -.86), (0, .97, -.98), .07), "cola2": ((0, .95, -1.01), (0, .83, -1.08), .05),
    "cola3": ((0, .80, -1.10), (0, .70, -1.12), .045)}
_LADO = {"hombro": ((.27, 1.12, .38), (.30, .96, .40), .19), "brazo": ((.32, .88, .42), (.35, .57, .32), .15), "antebrazo": ((.355, .50, .31), (.355, .21, .40), .115),
         "mano": ((.355, .12, .43), (.355, .08, .53), .12), "dedosM": ((.355, .06, .59), (.355, .05, .70), .10),
         "muslo": ((.24, .86, -.54), (.31, .59, -.39), .18), "pierna": ((.31, .52, -.38), (.30, .31, -.64), .10),
         "cana": ((.30, .25, -.665), (.30, .14, -.615), .075), "pie": ((.30, .08, -.58), (.30, .07, -.50), .10), "dedosP": ((.30, .05, -.43), (.30, .04, -.34), .08)}

def pesos(p):
    """Pesos de piel: cada hueso atrae lo que tiene cerca, con transicion suave en las articulaciones."""
    w = np.zeros((len(p), len(HUESOS))); p = p/np.array([ANCHO, 1, 1])
    def pon(n, a, b, r):
        d = np.maximum(cono(p, a, b, r, r) + r*.75, .004)/r
        w[:, INDICE[n]] = np.maximum(d, .05)**-7.0
    for n, (a, b, r) in SEGMENTOS.items(): pon(n, a, b, r)
    for n, (a, b, r) in _LADO.items():
        for s, x in (("I", 1), ("D", -1)):
            pon(n+s, (a[0]*x, a[1], a[2]), (b[0]*x, b[1], b[2]), r)
            w[:, INDICE[n+s]] *= np.clip(.5 + p[:, 0]*x/.10, 0, 1)
    return w/w.sum(1, keepdims=True)
