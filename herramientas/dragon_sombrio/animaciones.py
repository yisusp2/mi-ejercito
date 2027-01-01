"""Todas las animaciones, escritas como giros de cada hueso a lo largo del tiempo.
Giros en grados y en el sentido del modelo: X+ sube lo que apunta hacia delante (y baja la cola), Y+ gira a la izquierda, Z+ levanta el lado derecho.
Lo que va en '_der' se copia reflejado en '_izq'. El exportador las pasa a las claves que usan Blockbench y GeckoLib."""
import numpy as np
from cubos import giro as gira_, angulos
import forma
E = forma.ADULTO                                                            # la edad para la que se esta escribiendo; cada una tiene su juego de animaciones
def K(): return E["pecho"][1]/57.
S, C, PI = np.sin, np.cos, np.pi
def onda(t, f=0.): return S(2*PI*(t-f))
def suave(x): x = np.clip(x, 0, 1); return x*x*(3-2*x)
def tramo(t, *k):
    """Interpola claves (t, v) con entradas y salidas suaves."""
    if t <= k[0][0]: return np.asarray(k[0][1], float)
    for (a, x), (b, y) in zip(k, k[1:]):
        if t <= b: u = suave((t-a)/max(b-a, 1e-9)); return np.asarray(x, float)*(1-u)+np.asarray(y, float)*u
    return np.asarray(k[-1][1], float)

class Pose(dict):
    def g(s, h, x=0, y=0, z=0, solo=False):
        """Suma un giro; si el hueso es '_der' pone tambien el reflejado en '_izq'."""
        s.setdefault(h, [np.zeros(3), np.zeros(3), np.ones(3)])[0] += (x, y, z)
        if "_der" in h and not solo: s.setdefault(h.replace("_der", "_izq"), [np.zeros(3), np.zeros(3), np.ones(3)])[0] += (x, -y, -z)
        return s
    def p(s, h, x=0, y=0, z=0): s.setdefault(h, [np.zeros(3), np.zeros(3), np.ones(3)])[1] += np.array([x, y, z], float)*K(); return s
    def e(s, h, x=1, y=1, z=1, solo=False):
        s.setdefault(h, [np.zeros(3), np.zeros(3), np.ones(3)])[2][:] = (x, y, z)
        if "_der" in h and not solo: s.setdefault(h.replace("_der", "_izq"), [np.zeros(3), np.zeros(3), np.ones(3)])[2][:] = (x, y, z)
        return s

CU = ["cuello%d" % i for i in range(1, 7)]; CO = ["cola%d" % i for i in range(1, 10)]
def cuello(p, x=0, y=0, z=0, cabeza=(0, 0, 0), nivel=1.):
    """Dobla el cuello repartiendo el giro; con nivel=1 la cabeza compensa y sigue mirando al frente."""
    w = np.array([.10, .16, .20, .20, .18, .16])
    for h, k in zip(CU, w): p.g(h, x*k, y*k, z*k)
    p.g("cabeza", -x*nivel+cabeza[0], cabeza[1], cabeza[2])
def serpiente(p, t, amp=10, vert=3, base=0, lado=0, vueltas=1, punta=1.):
    """La ola de la cola: nace en la cadera y crece hacia la punta."""
    for i, h in enumerate(CO): k = .35+.65*i/8*punta; p.g(h, vert*onda(t*vueltas, .09*i+.2)*k+base/9, amp*onda(t*vueltas, .10*i)*k*.42+lado/9*(.6+.8*i/8), 0)
# Dedos plegados: cada uno gira sobre la mano hasta quedar casi paralelo a los demas
PLEGADA = {"ala_der": (13, -58, -66), "antebrazo_der": (0, 112, 0), "mano_der": (0, -104, 0), "dedo1_der": (0, -27, 0), "dedo2_der": (0, -1, 2), "dedo3_der": (0, 24, 4), "dedo4_der": (0, 38, 6)}
def alas(p, k=1., abre=0., solo=None):
    """k: cuanto estan plegadas (1 del todo)."""
    k = k*(1-abre); pl = p.__dict__.setdefault("pliegue", {"_der": 0., "_izq": 0.})
    for l in pl: pl[l] += k if not solo or l == solo else 0
    for h, v in PLEGADA.items():
        for l in ("_der", "_izq"):
            if solo and l != solo: continue
            s = 1 if l == "_der" else -1; p.g(h.replace("_der", l), v[0]*k, s*v[1]*k, s*v[2]*k, solo=True)
    for i, e in enumerate((.20, .20, .22, .34, .46)):
        for l in ("_der", "_izq"):
            if solo and l != solo: continue
            q = np.clip(pl[l], 0, 1)**1.5; p.e("tela%d%s" % (i+1, l), 1 if i < 4 else 1-.50*q, 1, 1-(1-e)*q, solo=True)
    return p
def pata(p, n, a, b, c, d, lado="_der"): p.g(n+"1"+lado, a, solo=True); p.g(n+"2"+lado, b, solo=True); p.g(n+"3"+lado, c, solo=True); p.g(n+"4"+lado, d, solo=True)

class Anim:
    """f(t) con t de 0 a 1 devuelve la Pose. 'bucle': True, False (una vez) o 'fija' (se queda en la ultima)."""
    def __init__(s, nombre, dura, bucle, f, nota, n=None): s.nombre, s.dura, s.bucle, s.f, s.nota, s.n = nombre, dura, bucle, f, nota, n or max(12, int(dura*20))
    def muestras(s):
        T = np.linspace(0, 1, s.n+1); P = [s.f(t if not (s.bucle is True and i == s.n) else 0.) for i, t in enumerate(T)]; hs = []
        for q in P: hs += [h for h in q if h not in hs]
        return T*s.dura, {h: np.array([np.concatenate(q.get(h, [np.zeros(3), np.zeros(3), np.ones(3)])) for q in P]) for h in hs}

# ---------- En tierra ----------
def quieto(t, respira=1., vivo=1., v=1):
    p = Pose(); alas(p); r = onda(t*v); p.g("pecho", .7*r*respira); p.p("cuerpo", 0, .35*r*respira); cuello(p, 1.6*onda(t*v, .12), 5*vivo*onda(t, .1)+3*vivo*onda(2*t, .3), 0, (0, 4*vivo*onda(t, .2), 2*vivo*onda(t, .35)), .8)
    p.g("ala_der", 0, 0, 1.6*onda(t*v, .1)); p.g("mano_der", 0, 1.2*onda(t*v, .2)); serpiente(p, t, 9*vivo, 2.2); return p
def reposo(t): return apoya(quieto(t, v=2))
def observar(t):
    p = quieto(t, 1, .2, 2); g = tramo(t, (0, 0), (.14, 30), (.36, 32), (.5, -4), (.64, -33), (.86, -30), (1, 0)); cuello(p, 9+2*onda(t*2), g*.72, 0, (-3, g*.28, g*.10)); alas(p, -.05); return apoya(p)
def vigilar(t):
    p = quieto(t, 1, .3, 2); g = 20*onda(t); p.p("cuerpo", 0, -2.5); cuello(p, -14, g*.8, 0, (4, g*.3, 0)); alas(p, -.06); serpiente(p, t, 6, 0, 0, 62); p.p("cuerpo", 0, -4); return apoya(p)
PATAS = [("brazo", "_der"), ("brazo", "_izq"), ("pierna", "_der"), ("pierna", "_izq")]
def ang(v): return np.degrees(np.arctan2(-v[2], -v[1]))                     # angulo de un tramo que cuelga: 0 recto hacia abajo, + hacia delante
def dir_(a): a = np.radians(a); return np.array([0, -C(a), -S(a)])
def tronco(p, h):
    """Giro y sitio que llevan la cadera o el pecho despues de mover el cuerpo."""
    A, b = np.eye(3), np.zeros(3); med = (np.array(E["cadera"], float)+E["pecho"])/2+[0, .5, 0]
    for n, piv in (("cuerpo", np.array(E["cadera"], float)),)+((("pecho", med),) if h == "brazo" else ()):
        g, q, _ = p.get(n, (np.zeros(3), np.zeros(3), 0)); R = gira_(*g); b = A @ (piv+q-R @ piv)+b; A = A @ R
    return A, b
def segmentos(p, n, l, mundo, cabeceo):
    """Pone cada tramo de una pata en su angulo absoluto (muslo, pierna, canilla y pie)."""
    J = np.array(E[n], float); rep = [ang(J[1]-J[0]), ang(J[2]-J[1]), ang(J[3]-J[2]), 0]; w = [m-q for m, q in zip(mundo, rep)]; ant = cabeceo
    for i, x in enumerate(w): p.g("%s%d%s" % (n, i+1, l), x-ant, solo=True); ant = x
def apoya(p, mueve=None):
    """Planta las patas: dobla cadera, rodilla y tobillo para que el pie quede donde se pide. mueve: {(pata, lado): (dy, dz, canilla, pie)}"""
    for n, l in PATAS:
        dy, dz, can, pie = (mueve or {}).get((n, l), (0, 0, 0, 0)); J = np.array(E[n], float); J = J*([1, 1, 1] if l == "_der" else [-1, 1, 1]); A, b = tronco(p, n); sh = A @ J[0]+b; k = K()
        D = J[3]+[0, dy*k, dz*k]; c = ang(J[3]-J[2])+can; cc = D-dir_(c)*np.linalg.norm((J[3]-J[2])[1:]); L1, L2 = np.linalg.norm((J[1]-J[0])[1:]), np.linalg.norm((J[2]-J[1])[1:]); v = (cc-sh)*[0, 1, 1]; d = np.clip(np.linalg.norm(v), abs(L1-L2)+.5, (L1+L2)*.995)
        q = np.degrees(np.arccos(np.clip((L1*L1+d*d-L2*L2)/(2*L1*d), -1, 1))); a1 = ang(v)+(-q if n == "brazo" else q); kn = sh+dir_(a1)*L1; a2 = ang(cc-kn); cab = np.degrees(np.arctan2(A[2, 1], A[1, 1])); segmentos(p, n, l, (a1, a2, c, pie), cab)
    return p
def suelta(p, br, pi, k=1., cab=None):
    """Patas en el aire, por angulos absolutos respecto al cuerpo."""
    for n, l in PATAS:
        J = np.array(E[n], float); rep = [ang(J[1]-J[0]), ang(J[2]-J[1]), ang(J[3]-J[2]), 0]; m = br if n == "brazo" else pi; segmentos(p, n, l, [a+(b-a)*k for a, b in zip(rep, m)], 0)
def encamina(p, hs, rumbos, atras=False, cabeza=None):
    """Lleva cada tramo del cuello o de la cola a un rumbo absoluto (giro, inclinacion)."""
    A, _ = tronco(p, "pierna" if atras else "brazo"); rep = E["pk"] if atras else E["pc"]
    for h, a, (y, x) in zip(hs, rep, rumbos): W = gira_(0, y, 0) @ gira_((a-x) if atras else (x-a), 0, 0); p.g(h, *angulos(A.T @ W)); A = W
    if cabeza: W = gira_(0, cabeza[0], 0) @ gira_(cabeza[1], 0, cabeza[2]); p.g("cabeza", *angulos(A.T @ W))
def baja(k): return -(E["pecho"][1]-E["Wp"][1]*.5-3.2)*k/K()                # cuanto hay que bajar para que el vientre toque el suelo
def tumbarse(p, k, ladea=0):
    """Echado: el vientre en el suelo, las manos por delante y las patas recogidas."""
    p.p("cuerpo", 0, baja(k), 0); p.g("cuerpo", 0, 0, ladea*k)
    return {("brazo", l): (0, -13*k, 62*k, 0) for l in ("_der", "_izq")} | {("pierna", l): (0, -3*k, -62*k, 0) for l in ("_der", "_izq")}
def dormir(t):
    p = Pose(); alas(p, .98); q = tumbarse(p, 1, 2); r = onda(t*2); p.p("cuerpo", 0, .5*r); p.g("pecho", -2+.8*r); apoya(p, q); ba = E["pecho"][1]*.14/8+12
    encamina(p, CU, [(24, -ba*2.0), (52, -ba*1.7), (82, -ba*.9), (110, -3), (134, 0), (152, 2)], cabeza=(164, -3+.4*r, 5)); encamina(p, CO, [(-14, -22), (-34, -18), (-56, -9), (-78, -3), (-98, 0), (-116, 0), (-132, 1), (-146, 2), (-158, 3)], True)
    p.g("mandibula", -1.0+.8*r); p.g("ala_der", 0, 0, 1.1*r); return p
def cola_echada(p, t, lado):
    encamina(p, CO, [(lado*f*(1+.05*onda(t, .1*i)), x) for i, (f, x) in enumerate(zip((.05, .12, .24, .38, .54, .70, .84, .94, 1), (-22, -24, -16, -7, -2, 0, 1, 3, 5)))], True)
def descanso(t):
    p = Pose(); alas(p); q = tumbarse(p, 1); r = onda(t*2); p.p("cuerpo", 0, .5*r); p.g("pecho", 1+.7*r); apoya(p, q); cuello(p, -12+1.5*onda(t*2, .1), 9*onda(t), 0, (2, 5*onda(t, .12), 0), .9); cola_echada(p, t, 46); return p
def proteger(t):
    """Encogida sobre el huevo, con un ala medio abierta por encima y la cabeza baja."""
    p = Pose(); alas(p, .72); q = tumbarse(p, .74); r = onda(t*2); p.p("cuerpo", 0, .5*r); p.g("pecho", -3+.8*r); apoya(p, q); g = 12*onda(t); cuello(p, -34, 16+g, 0, (10, 8+g*.5, -4), .75); p.g("mandibula", -5-2.5*onda(t*3)); p.g("ala_der", -6, 0, 14+2*r); cola_echada(p, t, 105); return p
ZANCADA = {}
def paso(t, zan, alto, cu=1., agacha=0, apoyo=.6, vuelta=0, nombre=None, fases=(0, .5, .58, .08)):
    """Paso de cuadrupedo: cada pie apoya y va hacia atras a velocidad constante, y luego vuela hacia delante. zan: lo que recorre apoyado."""
    p = Pose(); alas(p); q = {}
    if nombre: ZANCADA[nombre] = zan/apoyo/16
    for (n, l), f in zip(PATAS, fases):
        u = (t+f) % 1; s = 1 if l == "_der" else -1; z = zan*(1-vuelta)+zan*vuelta*s
        if u < apoyo: w = u/apoyo; q[n, l] = (0, z*(w-.5), -26*max(0, w-.62)/.38*cu, -16*max(0, w-.72)/.28*cu)
        else: w = (u-apoyo)/(1-apoyo); e = S(PI*w); q[n, l] = (alto*e, z*(.5-suave(w)), -26*(1-w)**2*cu-52*e*(1 if n == "brazo" else .9), (-16*(1-w)-46*e+10*S(2*PI*w))*1.)
    b = onda(2*t, .05); p.p("cuerpo", 1.3*cu*onda(t, .1), -1.5-agacha+1.1*cu*b, 0); p.g("cuerpo", .8*cu*b, 2.2*cu*onda(t), 1.6*cu*onda(t, .2)); p.g("pecho", -1.0*cu*b, -4*cu*onda(t), -1.5*cu*onda(t, .2)); apoya(p, q)
    cuello(p, -2+2.4*cu*onda(2*t, .2), 4*cu*onda(t, .05), 0, (1.5*cu*onda(2*t, .35), 2*cu*onda(t, .1), 0)); p.g("ala_der", 0, 0, 2.2*cu*onda(2*t, .15)); p.g("mandibula", -2+1.2*onda(2*t)); serpiente(p, t, 15*cu, 2.5, 0); return p
def caminar(t): return paso(t, 28, 9, nombre="caminar")
def correr(t):
    p = paso(t, 40, 15, 1.9, 4, .42, nombre="correr", fases=(0, .12, .5, .62)); cuello(p, -22, 0, 0, (-2, 0, 0)); p.g("mandibula", -8); alas(p, -.05); serpiente(p, t, 4, 3, -24); return p
def acechar(t): p = paso(t, 20, 7, .6, 11, .68, nombre="acechar"); cuello(p, -34, 0, 0, (4, 0, 0)); alas(p, -.06); return p
def girar(s):
    def f(t):
        p = paso(t, 12, 7, .8, 0, .6, s*.95); p.g("pecho", 0, 7*s); cuello(p, 2, 26*s, 0, (0, 8*s, 4*s)); serpiente(p, t, 5, 0, 0, 40*s); p.g("cuerpo", 0, 0, 2.5*s); return p
    return f
def frenar(t):
    p = Pose(); k = tramo(t, (0, 0), (.28, 1), (.6, .7), (1, 0)); alas(p, 1-.30*k); p.p("cuerpo", 0, -7*k, 5*k); p.g("cuerpo", 4*k); p.g("pecho", 3*k); apoya(p, {("brazo", "_der"): (0, -12*k, 20*k, 8*k), ("brazo", "_izq"): (0, -8*k, 18*k, 8*k), ("pierna", "_der"): (0, -11*k, 10*k, 4*k), ("pierna", "_izq"): (0, -7*k, 8*k, 4*k)})
    cuello(p, 16*k, 0, 0, (-4*k, 0, 0)); p.g("mandibula", -7*k); serpiente(p, t, 3, 1, 26*k); return p

# ---------- En el aire ----------
def recoge(p, k=1., cuelga=0.):
    """Manos pegadas al pecho y patas estiradas hacia atras."""
    suelta(p, (-72+cuelga, 74-cuelga*.9, -38+cuelga*.5, -118+cuelga*1.3), (-50+cuelga, -96+cuelga*.9, -60+cuelga*.8, -142+cuelga*2.2), k)
def batir(p, t, fuerza=1., base=0., mano=1.):
    """Una batida: baja con el ala abierta y sube recogiendola; el antebrazo y la mano llegan tarde."""
    u = t % 1; f = .46; a = C(PI*u/f) if u < f else -C(PI*(u-f)/(1-f)); rec = S(PI*(u-f)/(1-f))**1.3 if u > f else 0
    ant = C(2*PI*(u-.15)); man = C(2*PI*(u-.27)); ded = C(2*PI*(u-.34))
    p.g("ala_der", -5*fuerza*S(2*PI*u), -12*rec*fuerza, base+37*a*fuerza); p.g("antebrazo_der", 0, 24*rec*fuerza, -3+20*ant*fuerza-9*rec*fuerza); p.g("mano_der", 0, -22*rec*fuerza, (17*man)*fuerza*mano)
    for i, q in enumerate((1, .9, .75, .6)): p.g("dedo%d_der" % (i+1), 0, (-5, 0, 4, 9)[i]*rec*fuerza, 9*ded*fuerza*q)
    for i in range(5): p.e("tela%d_der" % (i+1), 1, 1, 1-.10*rec*fuerza)
    return a, rec
def aire(p, t, cae=0, cu=-26, cola=8, vueltas=1):
    recoge(p); cuello(p, cu, 0, 0, (0, 0, 0)); serpiente(p, t, cola*.6, 4, 12, vueltas=vueltas)
def vuelo(t):
    p = Pose(); aire(p, t); a, r = batir(p, t, 1.); p.p("cuerpo", 0, -4.2*C(2*PI*(t-.10)), 0); p.g("cuerpo", 2+3*S(2*PI*(t-.05))); cuello(p, -4*S(2*PI*(t-.12)), 0, 0); return p
def vuelo_rapido(t):
    p = Pose(); aire(p, t, cu=-34, cola=5); batir(p, t, 1.12, -4); p.p("cuerpo", 0, -4.5*C(2*PI*(t-.10)), 0); p.g("cuerpo", 3*S(2*PI*(t-.05))); p.g("mandibula", -5); return p
def suspendido(t):
    """Parado en el aire: el cuerpo se levanta y las patas cuelgan."""
    p = Pose(); recoge(p, 1, 42); batir(p, t, 1.15, 4); p.g("cuerpo", 27+3*S(2*PI*t)); p.g("pecho", 6); p.p("cuerpo", 0, -6*C(2*PI*(t-.10)), 0); cuello(p, -46, 0, 0, (-28, 0, 0), .9); serpiente(p, t, 9, 5, 42); return p
def planeo(t):
    p = Pose(); aire(p, t, cola=7); r = onda(t); q = onda(2*t, .2); p.g("ala_der", 1+.8*q, -3, 9+2.0*r); p.g("antebrazo_der", 0, 0, 1+1.5*onda(t, .1)); p.g("mano_der", 0, 0, 2+1.6*onda(t, .18))
    for i in range(4): p.g("dedo%d_der" % (i+1), 0, 0, 3+1.6*onda(2*t, .1*i))
    p.p("cuerpo", 0, .9*r); cuello(p, 0, 7*onda(t, .1), 0, (0, 5*onda(t, .2), 0)); return p
def giro_aire(s):
    """El ala de dentro se encoge y baja; la de fuera se estira. El balanceo del cuerpo lo pone el juego segun lo cerrado del giro."""
    def f(t):
        p = planeo(t); d, o = ("_izq", "_der") if s > 0 else ("_der", "_izq"); k = -1 if d == "_izq" else 1
        p.g("ala"+d, 0, -14*k, -12*k, solo=True); p.g("antebrazo"+d, 0, 22*k, -5*k, solo=True); p.g("mano"+d, 0, -16*k, 0, solo=True); p.g("ala"+o, 0, -5*k, -9*k, solo=True); p.g("mano"+o, 0, 0, -7*k, solo=True)
        cuello(p, 2, 24*s, 0, (0, 9*s, -5*s)); serpiente(p, t, 2, 0, 0, 36*s); return p
    return f
def descenso(t):
    p = Pose(); recoge(p, 1, 30); cuello(p, -30); serpiente(p, t, 5, 4, 12); r = onda(t); p.g("ala_der", 7, -10, 21+2*r); p.g("antebrazo_der", 0, 13, 4); p.g("mano_der", 0, -12, 6+2*onda(t, .2)); 
    for i in range(4): p.g("dedo%d_der" % (i+1), 0, (-4, 0, 3, 6)[i], 5+2*onda(3*t, .1*i))
    return p
def picado(t):
    p = Pose(); aire(p, t*1, cu=-38, cola=3); alas(p, .46); p.g("ala_der", 0, 0, 27+1.4*onda(2*t)); p.g("dedo2_der", 0, 0, 1.5*onda(4*t)); p.g("mandibula", -3); return p
def prepara_despegue(t):
    p = Pose(); k = tramo(t, (0, 0), (.62, 1), (1, 1)); b = tramo(t, (0, 0), (.45, .9), (1, 1)); alas(p, 1-b); p.g("ala_der", -6*b, 0, 46*b); p.g("mano_der", 0, 0, 16*b); p.p("cuerpo", 0, -15*k, 3*k); p.g("cuerpo", 4*k); apoya(p)
    cuello(p, -18*k, 0, 0, (16*k, 0, 0)); serpiente(p, t, 2, 0, -14*k); return p
def mezcla_patas(p, q, k):
    """k=0: plantadas; k=1: recogidas en el aire."""
    a, b = Pose(p), Pose()
    a = Pose({h: [v[0].copy(), v[1].copy(), v[2].copy()] for h, v in p.items()}); apoya(a, q); recoge(b, 1, 8)
    for h in b: p[h] = [a[h][0]*(1-k)+b[h][0]*k, np.zeros(3), np.ones(3)]
def despegue(t):
    p = Pose(); batir(p, t*2, 1.25, 8); a = tramo(t, (0, 4), (.22, 28), (.7, 22), (1, 4)); p.g("cuerpo", a); p.p("cuerpo", 0, tramo(t, (0, -15), (.16, 8), (.5, 0), (1, -3)), tramo(t, (0, 3), (.2, 0))); mezcla_patas(p, {}, float(tramo(t, (0, 0), (.10, .05), (.5, 1))))
    cuello(p, -a*.9-8, 0, 0, (-a*.3, 0, 0), .8); serpiente(p, t, 3, 2, tramo(t, (0, -14), (.4, 24), (1, 12))); return p
def aterrizaje(t):
    """Frena con las alas muy abiertas, apoya las patas de atras, luego las de delante, y pliega."""
    p = Pose(); ab = tramo(t, (0, 1), (.42, 1), (.95, 0), (1, 0)); alas(p, 1-ab); b = C(2*PI*t*2.2)*tramo(t, (0, 1), (.45, .6), (.6, 0)); p.g("ala_der", -14*ab, 0, (22+26*b)*ab); p.g("antebrazo_der", 0, 0, 12*b*ab); p.g("mano_der", 0, 0, 14*b*ab)
    a = tramo(t, (0, 26), (.26, 20), (.46, -3), (.7, 1), (1, 0)); p.g("cuerpo", a); q = tramo(t, (0, 0), (.26, 0), (.50, 1), (.78, .2), (1, 0)); p.p("cuerpo", 0, -15*q+tramo(t, (0, 4), (.3, 0)), 0); mezcla_patas(p, {("brazo", "_der"): (0, -3*q, 0, 0), ("brazo", "_izq"): (0, -6*q, 0, 0)}, float(tramo(t, (0, .8), (.30, 0))))
    cuello(p, -a*1.1-14*q, 0, 0, (-a*.1+10*q, 0, 0)); serpiente(p, t, 2, 2, tramo(t, (0, 20), (.4, 20), (.55, -14), (1, 0))); return p

# ---------- Cabeza, parpados y respiracion ----------
def parpado(p, k): p.p("parpado_der", 0, 0, 0); p.e("parpado_der", 1, 1+5.6*k, 1)
def parpadeo(t):
    p = Pose(); parpado(p, max(0, 1-abs(t-.62)/.022)+max(0, 1-abs(t-.70)/.02)); return p
def parpadeo_lento(t): p = Pose(); parpado(p, .45+.55*tramo(t, (0, 0), (.4, 0), (.5, 1), (.6, 0), (1, 0))); return p
def ojos_cerrados(t): p = Pose(); parpado(p, 1); return p
def respiracion(t):
    r = tramo(t, (0, 0), (.42, 1), (.52, 1), (1, 0)); return Pose().e("panza1", 1+.05*r, 1+.10*r, 1+.03*r).e("panza2", 1+.04*r, 1+.08*r, 1+.02*r)
def jadeo(t): r = .5-.5*C(2*PI*t); return Pose().e("panza1", 1+.07*r, 1+.15*r, 1+.04*r).e("panza2", 1+.05*r, 1+.12*r, 1+.03*r)

# ---------- Gestos ----------
def boca(p, k): p.g("mandibula", -k); p.g("lengua", .35*k)
def rugido(t):
    p = Pose(); a = tramo(t, (0, 0), (.20, -1), (.34, 1), (.74, 1), (1, 0)); v = (S(t*190)+S(t*131))*.5*(tramo(t, (.3, 0), (.38, 1), (.70, 1), (.78, 0))); cuello(p, 16*min(a, 0)*-1*-1+30*max(a, 0), 2*v, 0, (20*max(a, 0)+1.5*v, 1.5*v, 0), .55); boca(p, tramo(t, (0, 2), (.2, 4), (.32, 40), (.74, 38), (.9, 0)))
    b = max(0, float(a)); alas(p, 1-.78*b); p.g("ala_der", -8*b, 0, 54*b+1.5*v); p.p("cuerpo", 0, -4*b, 1.5*b); p.g("pecho", 5*b)
    apoya(p)
    serpiente(p, t*2, 9*b, 2, -14*b); return p
def rugido_aire(t):
    p = Pose(); a = tramo(t, (0, 0), (.20, -.4), (.34, 1), (.74, 1), (1, 0)); v = (S(t*190)+S(t*131))*.5*(tramo(t, (.3, 0), (.38, 1), (.70, 1), (.78, 0))); cuello(p, -26+24*a, 2*v, 0, (10*a+1.5*v, 1.5*v, 0), .6); boca(p, tramo(t, (0, 2), (.2, 4), (.32, 40), (.74, 38), (.9, 0))); return p
def amenaza(t):
    p = Pose(); k = tramo(t, (0, 0), (.22, 1), (.80, 1), (1, 0)); v = S(t*150)*k; alas(p, 1-.42*k); p.g("ala_der", 0, 0, 38*k+1.2*v*.5); p.p("cuerpo", 0, -8*k); cuello(p, -36*k, 7*onda(t*2)*k, 0, (12*k+.8*v*.6, 4*onda(t*2, .1)*k, 0), .8); boca(p, 17*k+1.5*v*.5)
    apoya(p)
    serpiente(p, t*3, 14*k, 2, -20*k); return p
def mordisco(t):
    p = Pose(); a = tramo(t, (0, 0), (.30, -1), (.46, 1), (.58, .9), (1, 0)); n, q = max(0., -float(a)), max(0., float(a))
    for h, x, y in zip(CU, (16, 14, 10, -8, -16, -14), (-16, -20, -16, -4, 6, 8)): p.g(h, x*n+y*q)
    p.g("cabeza", -4*n+50*q*.92, 0, 7*q); p.g("pecho", 5*n-6*q); boca(p, tramo(t, (0, 2), (.30, 34), (.42, 42), (.50, -1), (.62, 0), (1, 2))); return p
def zarpazo(t):
    p = Pose(); a = tramo(t, (0, 0), (.32, -1), (.50, 1), (.62, .8), (1, 0)); n, q = max(0., -float(a)), max(0., float(a)); k = n+q; p.g("cuerpo", 9*n+2*q, 0, 0); p.g("pecho", 9*n-3*q, 9*n-16*q, -7*n+5*q); e = S(PI*np.clip(t/.62, 0, 1)); apoya(p, {("brazo", "_der"): (34*n+10*q+6*e*(t < .62), -20*n-30*q, 40*n+30*q, 30*n-10*q)}); p.g("brazo1_der", 0, 0, 17*n-26*q, solo=True)
    cuello(p, 8*n-14*q, -10*n+14*q, 0, (0, 0, 0)); boca(p, 16*k); alas(p, 1-.16*k); return p
def coletazo(t):
    p = Pose(); a = tramo(t, (0, 0), (.30, -1), (.56, 1.15), (.70, .9), (1, 0)); p.g("cuerpo", 0, -13*a, 0); p.g("pecho", 0, 9*a, 0); cuello(p, 2, 16*a, 0)
    apoya(p)
    for i, h in enumerate(CO): r = tramo(t-.018*i, (0, 0), (.30, -1), (.56, 1.15), (.70, .9), (1, 0)); p.g(h, 2.2*abs(float(a)) if i < 4 else -1.5, r*(7+1.9*i), 0)
    return p
def aliento_prepara(t):
    """Recoge el cuello en S, hincha el pecho y se le enciende la garganta."""
    p = Pose(); k = suave(t); v = S(t*90)*.5*k
    for h, x in zip(CU, (18, 20, 16, -6, -20, -18)): p.g(h, x*k)
    p.g("cabeza", -20*k+v, 0, 0); p.g("pecho", 7*k); boca(p, 2+6*suave((t-.6)/.4)); p.e("panza1", 1+.10*k, 1+.22*k, 1+.05*k); p.e("garganta_luz", 1, 1+1.6*k, 1); return p
def aliento(t):
    p = Pose(); v = S(2*PI*t*9)*.5; w = onda(t)
    for h, x in zip(CU, (-10, -14, -14, -6, 2, 6)): p.g(h, x+.5*v, 2.4*w)
    p.g("cabeza", 30+.8*v, 3*w, 0); p.g("pecho", -4); boca(p, 36+1.6*v); p.e("garganta_luz", 1.1, 3+.3*v, 1); return p
def aliento_fin(t):
    p = Pose(); k = 1-suave(t)
    for h, x in zip(CU, (-10, -14, -14, -6, 2, 6)): p.g(h, x*k)
    p.g("cabeza", 30*k); p.g("pecho", -4*k); boca(p, 36*k*(1-.4*S(PI*t))+2); p.e("garganta_luz", 1, 1+2*k, 1); return p
def onda_sombria(t):
    """Abre las alas, las alza y las cierra de golpe hacia delante: de ahi sale la oscuridad."""
    p = Pose(); a = tramo(t, (0, 0), (.38, 1), (.44, 1), (.54, -1), (.68, -.9), (1, 0)); n, q = max(0., float(a)), max(0., -float(a)); k = n+q; alas(p, 1-k); p.g("ala_der", -10*n+20*q, -10*n+52*q, 58*n-8*q); p.g("antebrazo_der", 0, 4*n+16*q, 18*n-8*q); p.g("mano_der", 0, 20*q, 20*n-16*q); p.g("cuerpo", 9*n-3*q); p.p("cuerpo", 0, 3*n-5*q, -3*q); p.g("pecho", 6*n-5*q); cuello(p, 24*n-24*q, 0, 0, (0, 0, 0), .8); boca(p, 8*n+26*q)
    apoya(p)
    return p
def onda_aire(t):
    p = Pose(); a = tramo(t, (0, 0), (.38, 1), (.44, 1), (.54, -1), (.68, -.9), (1, 0)); n, q = max(0., float(a)), max(0., -float(a)); p.g("ala_der", -10*n+16*q, -10*n+44*q, 54*n-14*q+8*(1-n-q)); p.g("antebrazo_der", 0, 4*n+14*q, 16*n-8*q); p.g("mano_der", 0, 18*q, 18*n-16*q); cuello(p, -26+18*n-10*q, 0, 0, (0, 0, 0)); boca(p, 8*n+26*q); return p
def manto(t):
    p = Pose(); k = tramo(t, (0, 0), (.35, 1), (.72, 1), (1, 0)); alas(p, 1-.55*k); p.g("ala_der", 18*k, 30*k, 22*k); cuello(p, -18*k, 0, 0, (14*k, 0, 0)); p.p("cuerpo", 0, -5*k); boca(p, 9*k); serpiente(p, t*2, 8*k, 1, -10*k); return p
def manto_aire(t): p = Pose(); k = tramo(t, (0, 0), (.35, 1), (.72, 1), (1, 0)); cuello(p, -26-10*k, 0, 0, (12*k, 0, 0)); boca(p, 9*k); serpiente(p, t*2, 8*k, 1, -10*k); return p
def dano(t):
    p = Pose(); k = S(PI*t**.6)*(1-t*.3); p.g("pecho", 0, 5*k, 4*k); cuello(p, 14*k, -20*k, 0, (10*k, -6*k, 9*k)); boca(p, 20*k); return p
def muerte(t):
    """Un ultimo bramido, las patas ceden, cae y las alas se vencen."""
    p = Pose(); b = tramo(t, (0, 0), (.16, 1), (.34, .4), (.5, 0)); c = tramo(t, (0, 0), (.22, 0), (.52, .84), (.60, .80), (.68, 1)); z = tramo(t, (0, 0), (.42, 0), (.72, 1), (.76, .96), (.82, 1)); alas(p, 1-.30*b-.45*z); p.g("ala_der", 0, 0, 30*b); p.g("ala_izq", 0, 0, -30*z, solo=True); p.g("ala_der", 0, 0, 34*z, solo=True)
    q = tumbarse(p, float(c)); p.g("cuerpo", 4*b, 0, -13*z); p.g("pecho", 0, 0, -5*z); q["brazo", "_izq"] = (0, -13*c-9*z, 62*c+10*z, 0); q["pierna", "_izq"] = (0, -3*c+14*z, -62*c, -30*z); apoya(p, q)
    fin, v = Pose(), Pose({h: [x[0].copy(), x[1].copy(), x[2].copy()] for h, x in p.items() if h in ("cuerpo", "pecho")}); encamina(v, CU, [(-5, -42), (-14, -44), (-26, -24), (-38, -6), (-48, 0), (-54, 0)], cabeza=(-58, -2, 12)); encamina(v, CO, [(8*i, x) for i, x in enumerate((-24, -26, -16, -6, 0, 0, 1, 2, 3))], True)
    for h in CU+["cabeza"]+CO: p.g(h, *(v[h][0]*z))
    for h in CU: p.g(h, 7*b*(1-z))
    p.g("cabeza", 18*b*(1-z)); boca(p, 32*b+10*z); parpado(p, float(tramo(t, (0, 0), (.7, 0), (.86, 1)))); return p
def sobresalto(t):
    p = Pose(); k = tramo(t, (0, 0), (.16, 1), (.55, .9), (1, 0)); cuello(p, 30*k, 0, 0, (-6*k, 0, 8*tramo(t, (.3, 0), (.5, 1), (.8, 1), (1, 0))), .9); alas(p, 1-.24*k); p.g("ala_der", 0, 0, 16*k); p.p("cuerpo", 0, 1.5*k); boca(p, 7*k); serpiente(p, t, 6*k, 1, -8*k); return p
def olfatear(t):
    p = Pose(); k = tramo(t, (0, 0), (.2, 1), (.8, 1), (1, 0)); v = max(0, S(2*PI*t*5))*k; cuello(p, -84*k, 14*onda(t)*k, 0, (-8*k+5*v, 6*onda(t, .1)*k, 0), .72); boca(p, 3+2*v); return p
def mimar(t):
    """Baja la cabeza hasta la cria y la frota de lado."""
    p = Pose(); k = tramo(t, (0, 0), (.24, 1), (.80, 1), (1, 0)); w = onda(t*3)*k; cuello(p, -92*k, 8*w, 0, (-10*k, 9*w, 15*w), .70); p.p("cuerpo", 0, -6*k); p.g("pecho", -5*k); boca(p, 2)
    apoya(p)
    parpado(p, .7*float(k)); serpiente(p, t*2, 8, 1); return p
def alimentar(t):
    p = Pose(); k = tramo(t, (0, 0), (.24, 1), (.80, 1), (1, 0)); v = abs(onda(t*2.5))*k; cuello(p, -94*k+5*v, 0, 0, (-8*k-6*v, 0, 0), .70); p.p("cuerpo", 0, -6*k); p.g("pecho", -5*k); boca(p, 4+15*v)
    apoya(p)
    return p
def comer(t):
    p = Pose(); k = tramo(t, (0, 0), (.16, 1), (.84, 1), (1, 0)); v = abs(onda(t*3)); cuello(p, -90*k+6*v*k, 5*onda(t*1.5)*k, 0, (-10*k+4*v*k, 0, 7*onda(t*1.5)*k), .72); boca(p, 2+22*v*k); return p
def caricia(t):
    p = Pose(); k = tramo(t, (0, 0), (.2, 1), (.8, 1), (1, 0)); w = onda(t*2); cuello(p, -20*k, 9*k, 0, (4*k, 5*k, (16+4*w)*k), .8); parpado(p, .8*float(k)); boca(p, 3*k); serpiente(p, t*3, 15*k, 1); return p
def curiosear(t):
    p = Pose(); a = tramo(t, (0, 0), (.16, 1), (.42, 1), (.54, -1), (.84, -1), (1, 0)); cuello(p, 6, 12*a, 0, (-2, 5*a, 26*a), .8); serpiente(p, t*3, 13, 1); return p
def jugar(t):
    """La cria: pecho al suelo, culo arriba, y un saltito."""
    p = Pose(); k = tramo(t, (0, 0), (.14, 1), (.52, 1), (.60, 0), (1, 0)); s = S(PI*np.clip((t-.58)/.26, 0, 1)); w = onda(t*6)*k; p.g("cuerpo", -15*k, 5*w, 0); p.p("cuerpo", 0, -6*k+13*s, 0); alas(p, 1-.30*k-.62*s); p.g("ala_der", 0, 0, 26*k+46*s*C(t*60)*.5+20*s)
    apoya(p, {(n, l): (11*s, -9*k*(n == "brazo"), (34*k if n == "brazo" else 0)-24*s, -20*s) for n, l in PATAS})
    cuello(p, 26*k-8*s, 7*w, 0, (0, 0, 12*w), .9); boca(p, 9*k+13*s); serpiente(p, t*5, 25*k, 1, -26*k); return p
def montar(t):
    """Se agacha y ladea un ala para que el jinete suba."""
    p = Pose(); k = tramo(t, (0, 0), (.34, 1), (.62, 1), (1, 0)); p.p("cuerpo", 0, -17*k); p.g("cuerpo", 0, 0, 3*k); cuello(p, -6*k, 30*k, 0, (4*k, 12*k, 6*k), .9); alas(p, 1-.22*k); p.g("ala_izq", 0, 0, 20*k, solo=True)
    apoya(p)
    return p
def sacudida(t):
    p = Pose(); k = S(PI*t); w = onda(t*6)*k; p.g("cuerpo", 0, 0, 3*w); p.g("pecho", 0, 0, -6*w); cuello(p, -10*k, 0, 0, (0, 0, 18*w)); alas(p, 1-.30*k); p.g("ala_der", 0, 0, 20*k); p.g("ala_der", 0, 0, 7*w, solo=True); p.g("ala_izq", 0, 0, 7*w, solo=True); serpiente(p, t*5, 16*k, 1); return p
def bostezo(t):
    p = Pose(); k = tramo(t, (0, 0), (.4, 1), (.62, 1), (1, 0)); cuello(p, 18*k, 5*k, 0, (22*k, 0, 7*k), .7); boca(p, 42*k); parpado(p, float(k)); return p
def piar(t):
    p = Pose(); k = tramo(t, (0, 0), (.2, 1), (.7, 1), (1, 0)); v = abs(onda(t*1.5)); cuello(p, 22*k, 0, 0, (14*k, 0, 0), .7); boca(p, 26*v*k); return p

def todas(edad=forma.ADULTO):
    global E
    E = edad; A = Anim
    return [A("reposo", 8, True, reposo, "De pie, respirando, con la cola inquieta"), A("observar", 9, True, observar, "Levanta la cabeza y mira a los lados"), A("vigilar_nido", 8, True, vigilar, "Agachada junto al nido, la cola alrededor"),
        A("dormir", 9, True, dormir, "Enroscado en el nido"), A("descanso", 9, True, descanso, "Echado pero despierto"), A("proteger_huevo", 7, True, proteger, "Encogida sobre el huevo"),
        A("caminar", 1.9, True, caminar, "Paso de cuadrupedo", 32), A("correr", .95, True, correr, "Carrera", 24), A("acechar", 2.4, True, acechar, "Avanza agachado", 32), A("girar_izquierda", 1.7, True, girar(1), "Gira en el sitio", 28), A("girar_derecha", 1.7, True, girar(-1), "Gira en el sitio", 28), A("frenar", .9, False, frenar, "Clava las patas"),
        A("vuelo", 1.35, True, vuelo, "Batida de crucero", 28), A("vuelo_rapido", 1.0, True, vuelo_rapido, "Batida a fondo", 24), A("suspendido", 1.15, True, suspendido, "Parado en el aire", 26), A("planeo", 5, True, planeo, "Alas abiertas"), A("giro_aire_izquierda", 3, True, giro_aire(1), "Viraje"), A("giro_aire_derecha", 3, True, giro_aire(-1), "Viraje"),
        A("descenso", 2.6, True, descenso, "Baja frenando con las alas"), A("picado", 1.6, True, picado, "Alas recogidas"), A("prepara_despegue", .7, "fija", prepara_despegue, "Se agacha y abre las alas"), A("despegue", 1.5, "fija", despegue, "Salta y bate dos veces", 36), A("aterrizaje", 1.5, False, aterrizaje, "Frena, apoya y pliega", 36),
        A("parpadeo", 5.5, True, parpadeo, "Parpadeo", 220), A("parpadeo_lento", 4, True, parpadeo_lento, "Adormilado", 40), A("ojos_cerrados", 1, True, ojos_cerrados, "Dormido", 2), A("respiracion", 4, True, respiracion, "El vientre sube y baja", 24), A("jadeo", 1.1, True, jadeo, "Respiracion agitada", 14),
        A("rugido", 3.2, False, rugido, "Rugido", 110), A("rugido_aire", 3.2, False, rugido_aire, "Rugido en vuelo", 110), A("amenaza", 2.8, False, amenaza, "Aviso: agachado y con las alas a medias", 90), A("mordisco", .9, False, mordisco, "Mordisco", 24), A("zarpazo", 1.1, False, zarpazo, "Zarpazo", 26), A("coletazo", 1.3, False, coletazo, "Barrido de cola", 30),
        A("aliento_prepara", .75, "fija", aliento_prepara, "Recoge el cuello y se hincha", 18), A("aliento", 2, True, aliento, "Echa el veneno", 72), A("aliento_fin", .6, False, aliento_fin, "Cierra la boca", 14), A("onda_sombria", 1.5, False, onda_sombria, "Cierra las alas de golpe y lanza la oscuridad", 34), A("onda_aire", 1.5, False, onda_aire, "Lo mismo en vuelo", 34), A("manto", 1.8, False, manto, "Se envuelve en sombra", 36), A("manto_aire", 1.8, False, manto_aire, "Lo mismo en vuelo", 36),
        A("dano", .55, False, dano, "Le duele", 14), A("muerte", 5, "fija", muerte, "Cae de costado", 110), A("sobresalto", 1.4, False, sobresalto, "Oye a un intruso"), A("olfatear", 3, False, olfatear, "Huele el suelo", 70), A("mimar", 3.6, False, mimar, "Frota a la cria"), A("alimentar", 3.4, False, alimentar, "Da de comer a la cria"), A("comer", 2.2, False, comer, "Come", 50),
        A("caricia", 2.4, False, caricia, "Se deja acariciar"), A("curiosear", 2.8, False, curiosear, "Ladea la cabeza"), A("jugar", 2.6, False, jugar, "Juega", 70), A("montar", 1.6, False, montar, "Se agacha para el jinete"), A("sacudida", 1.5, False, sacudida, "Se sacude", 40), A("bostezo", 2.6, False, bostezo, "Bosteza"), A("piar", 1.3, False, piar, "Llama a su cuidador")]
