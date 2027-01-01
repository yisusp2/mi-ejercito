"""La forma del Dragon Sombrio, pieza a pieza, a partir de unas medidas. Cada edad tiene las suyas: la cria no es un adulto encogido."""
import numpy as np
from cubos import Modelo, giro, marco, uno, M

ADULTO = dict(nombre="adulto",
    cadera=(0, 53, 25), pecho=(0, 57, -19), Wp=(35, 38), Wm=(28, 31), Wc=(30, 31), lomo=30,      # pecho, cintura y cadera: ancho y alto
    cuello=6, lc=10.6, pc=(18, 36, 50, 50, 36, 14), rc=(23, 26, 12.5, 13.5),                      # tramos, largo, inclinacion y grosor de la base y de la nuca
    cola=9, lk=(11.5, 9.6), pk=(-22, -30, -29, -21, -12, -4, 4, 11, 14), rk=(20, 21, 4.2, 4.4),
    brazo=((13, 52, -22), (19.5, 32, -12), (20, 14, -22), (20, 3.5, -25)), gb=(11, 7.6, 6), pierna=((11, 52, 25), (20, 33, 11), (20.5, 16, 31), (20.5, 3.5, 25)), gp=(14, 9, 6.5), pie=1.,
    ala=((12, 70, -19), (46, 72, -4), (87, 74, -35), ((160, 72, -24), (152, 71, 14), (128, 71, 44), (93, 71, 59)), (10, 64, 34)), ga=1.,
    cabeza=1.13, hocico=1., ojo=1., cuernos=1., puas=1., placas=1., grosor=1., luces=1., detalle=True, ceno=1., dientes=1.)
SUBADULTO = dict(ADULTO, nombre="subadulto",
    Wp=(28, 31), Wm=(22, 26), Wc=(25, 27), rc=(19, 22, 12, 13), rk=(17, 18, 4, 4.2), gb=(9.5, 6.6, 5.4), gp=(12, 8, 6), lomo=27,
    cabeza=1.14, hocico=.93, ojo=1.12, cuernos=.66, puas=.72, placas=.9, grosor=.85,
    ala=((11, 69, -19), (43, 71, -5), (80, 73, -33), ((146, 71, -24), (139, 70, 11), (117, 70, 39), (86, 70, 53)), (9, 63, 32)), ga=.9)
JOVEN = dict(ADULTO, nombre="joven",
    cadera=(0, 47, 20), pecho=(0, 49, -15), Wp=(25, 27), Wm=(20, 23), Wc=(23, 24), lomo=24,
    cuello=6, lc=8.0, pc=(24, 42, 54, 50, 34, 12), rc=(17, 19, 11.5, 12), cola=9, lk=(9.2, 8), pk=(-22, -28, -26, -18, -10, -2, 6, 12, 14), rk=(15.5, 16, 3.6, 3.8),
    brazo=((10.5, 44, -18), (15.5, 27, -10), (16, 12, -17), (16, 3.5, -19)), gb=(9, 6.8, 5.8), pierna=((9, 45, 20), (16, 29, 9), (16.5, 14, 24), (16.5, 3.5, 19)), gp=(11.5, 8, 6.2), pie=1.,
    ala=((10, 60, -15), (34, 62, -5), (62, 64, -26), ((110, 62, -20), (105, 61, 7), (89, 61, 28), (65, 61, 39)), (8, 55, 26)), ga=.8,
    cabeza=1.12, hocico=.80, ojo=1.35, cuernos=.36, puas=.5, placas=.72, grosor=.7, luces=.7)
CRIA = dict(ADULTO, nombre="cria",
    cadera=(0, 30, 13), pecho=(0, 31, -9), Wp=(23, 23), Wm=(23, 24), Wc=(22, 22), lomo=17,
    cuello=6, lc=3.7, pc=(40, 58, 62, 52, 34, 10), rc=(16, 17, 13, 13), cola=9, lk=(6.4, 5.2), pk=(-20, -22, -16, -8, 2, 12, 20, 26, 28), rk=(14, 14.5, 3.4, 3.6),
    brazo=((9, 27, -12), (12.5, 17.5, -8), (13, 9, -11), (13, 3.5, -13)), gb=(9.4, 8.4, 7.6), pierna=((8, 28, 13), (13, 18.5, 7), (13.5, 9.5, 15), (13.5, 3.5, 12.5)), gp=(12, 9.4, 7.8), pie=1.12,
    ala=((9, 40, -9), (19, 42, -4), (29, 43, -12), ((45, 42, -9), (43, 41, 3), (37, 41, 11), (28, 41, 15)), (8, 38, 11)), ga=.66,
    cabeza=1.34, hocico=.38, ojo=2.0, cuernos=.12, puas=.28, placas=.30, grosor=.5, luces=.4, detalle=False, ceno=.15, dientes=.4)
EDADES = [CRIA, JOVEN, SUBADULTO, ADULTO]

def mezcla(a, b, t): return np.asarray(a, float)*(1-t)+np.asarray(b, float)*t

def dragon(p):
    m = Modelo(); r = m.r; az = lambda a, b: r.uniform(a, b); G = p["grosor"]; PL = p["placas"]; PU = p["puas"]
    cad, pec = np.array(p["cadera"], float), np.array(p["pecho"], float); Wp, Wm, Wc = p["Wp"], p["Wm"], p["Wc"]; med = (cad+pec)/2+[0, .5, 0]
    m.hueso("raiz", None, (0, 0, 0)); m.hueso("cuerpo", "raiz", cad); m.hueso("pecho", "cuerpo", med); m.hueso("panza1", "pecho", pec+[0, -Wp[1]*.3, 0]); m.hueso("panza2", "cuerpo", mezcla(med, cad, .5)-[0, Wm[1]*.3, 0])
    for b in ("cuerpo", "pecho"): m.hueso(b+"_det", b, m.huesos[b][1]); m.hueso(b+"_luz", b, m.huesos[b][1])

    # ---------- Troncos: nucleo facetado, placas solapadas, vientre y cresta ----------
    def nucleo(h, P, Q, a, b, mat="escama"):
        d = uno(Q-P); R = marco(d); c = (P+Q)/2; L = np.linalg.norm(Q-P); w, t = (a[0]+b[0])/2, (a[1]+b[1])/2
        m.pon(h, c, (w*.80, t*.98, L+1.2), R, mat, par=False); m.pon(h, c, (w*.985, t*.62, L+.8), R, mat, par=False)
        k = min(w, t)*.735; m.pon(h, c, (k, k, L+1.0), R @ giro(0, 0, 45), mat, par=False)
        return c, R, L, w, t
    def sitio(c, R, w, t, ang, z): s, q = np.sin(np.radians(ang)), np.cos(np.radians(ang)); return c+R @ [s*w/2, q*t/2, z], uno(R @ [s/w, q/t, 0])
    def placas(h, c, R, L, w, t, angs, filas, mat="placa", alza=11, grueso=1.7, ancho=1.18, largo=1.35, sube=.2, prob=1.):
        per = np.pi*(3*(w+t)/2-np.sqrt((3*w+t)*(w+3*t)/4))
        for j in range(filas):
            z0 = (j+.5)/filas*L-L/2
            for i, (an, am) in enumerate(angs):
                if r.random() > prob*PL+.25: continue
                an2 = an+(am*.22 if j % 2 else -am*.10)+az(-2, 2); o, n = sitio(c, R, w, t, an2, z0+az(-.4, .4)); W = per*am/360*ancho*az(.9, 1.1); l = L/filas*largo*az(.92, 1.14); g = grueso*G*az(.85, 1.25)
                F = marco(R[:, 2], n) @ giro(-alza*az(.8, 1.25), 0, az(-3, 3)); m.pon(h, o+n*(g*.5+sube), (W, g, l), F, mat, quita=("down",), par=True)
                if W > 5.5 and p["detalle"] and r.random() < .55:                       # quilla: un segundo plano mas estrecho encima
                    m.pon(h, o+n*(g+sube+.25)+R[:, 2]*l*.06, (W*.42, g*.8, l*.74), F, mat, quita=("down",), par=True)
    def vientre(h, c, R, L, w, t, filas, ancho=.62):
        for j in range(filas):
            b = {"pecho": "panza1", "cuerpo": "panza2"}.get(h, h); z = (j+.5)/filas*L-L/2; o = c+R @ [0, -t*.49, z]; m.pon(b, o, (w*ancho, 2.2*G+.4, L/filas*1.18), R @ giro(7, 0, 0), "vientre", quita=("up",), par=False)
            m.pon(b, c+R @ [w*ancho*.52, -t*.43, z+.3], (w*.20, 1.8*G+.3, L/filas*1.1), R @ giro(6, 0, 34), "vientre", quita=("up",), par=True)
    def pua(h, base, arriba, atras, alto, largo, g=1.5, det=None, x=0, par=False):
        """Espina dorsal: una base ancha y dos hojas cada vez mas afiladas, vencidas hacia atras."""
        u, a = uno(arriba), uno(atras); al, la = alto*PU, largo*(.45+.55*PU)
        if al < 1.2: return
        q = base-u*1.4; m.vara(h, q-a*la*.10, q+u*al*.52+a*al*.28, g*1.35*G+.3, la, "cuerno", a, par=par)
        m.vara(h, q+u*al*.34+a*al*.16, q+u*al*.98+a*al*.74, g*G+.2, la*.62, "cuerno", a, par=par); m.vara(det or h, q+u*al*.80+a*al*.56, q+u*al*1.30+a*al*1.30, g*.6*G+.15, la*.30, "cuerno:punta", a, par=par)

    def grieta(h, o, nn, atras, q, gira):
        """Una rendija quebrada con luz dentro: dos tramos brillantes hundidos entre labios de placa oscura."""
        F = marco(nn, atras); gr = 1.1*G+.2
        for dy, l, a in ((0, q, gira), (-q*.66, q*.62, gira-46), (q*.62, q*.42, gira+34)):
            K = F @ giro(0, 0, a); c = o+F @ np.array([-dy*.10, 0, 0])+F @ giro(0, 0, gira) @ np.array([0, dy, 0]); m.pon(h+"_luz", c+nn*(gr*.55), (.85, l, gr), K, "luz", par=True)
            if l > 2: m.pon(h, c+nn*(gr*.72)+K @ np.array([1.15, 0, 0]), (1.3, l*1.15, gr*1.25), K @ giro(0, -16, 0), "carbon", par=True); m.pon(h, c+nn*(gr*.72)-K @ np.array([1.15, 0, 0]), (1.3, l*1.15, gr*1.25), K @ giro(0, 16, 0), "carbon", par=True)
    TOP = [(0, 34), (36, 36), (72, 36), (106, 32)]
    T = [("pecho", pec+[0, .6, -p["lomo"]*.50], pec+[0, 0, p["lomo"]*.14], (Wp[0]*.80, Wp[1]*.84), Wp, 1), ("pecho", pec+[0, 0, p["lomo"]*.10], med+[0, 0, 1], Wp, Wm, 2), ("cuerpo", med, cad+[0, 0, -p["lomo"]*.10], Wm, Wc, 2), ("cuerpo", cad+[0, 0, -p["lomo"]*.14], cad+[0, -1.5, p["lomo"]*.46], Wc, (Wc[0]*.78, Wc[1]*.78), 1)]
    for n, (h, P, Q, a, b, fil) in enumerate(T):
        c, R, L, w, t = nucleo(h, P, Q, a, b, "flanco" if n in (1, 2) else "escama")
        placas(h, c, R, L, w, t, TOP[:4 if n in (0, 1) else 4], max(1, fil), grueso=2.1 if n < 2 else 1.8); vientre(h, c, R, L, w, t, 3 if n in (1, 2) else 2)
        for j in range(2):                                                                # dos filas de hojas que se van abriendo
            z = (j+.5)/2*L-L/2; o, nn = sitio(c, R, w, t, 17, z); pua(h, o, nn+[.10, .2, 0], R[:, 2], (10, 12, 11, 9.5)[n]*az(.85, 1.15), 6.2, det=h+"_det", par=True)
        # Grietas de luz entre las placas del costado
        if n in (1, 2) or p["luces"] > .9:
            for an in ((63, 92, 118) if n in (1, 2) else (88,)):
                if r.random() > p["luces"]+.1: continue
                o, nn = sitio(c, R, w, t, an+az(-5, 5), L*az(-.22, .22)); F = marco(nn, R[:, 2]); q = az(3.4, 5.6)*(.6+.4*G); grieta(h, o, nn, R[:, 2], q, 18+az(-9, 9))
    for dy, dz, w, l, a in ((-.46, -.44, .50, 9, 38), (-.53, -.20, .58, 11, 14), (-.30, -.58, .44, 9, 58)): m.pon("panza1", pec+np.array([0, Wp[1]*dy, p["lomo"]*dz]), (Wp[0]*w, 2.6*G+.6, l*p["lomo"]/30), giro(a, 0, 0), "vientre", par=False); m.pon("pecho", pec+np.array([Wp[0]*w*.58, Wp[1]*(dy+.06), p["lomo"]*(dz+.02)]), (Wp[0]*.2, 2.2*G+.5, l*p["lomo"]/30*.9), giro(a, 0, 30), "placa", par=True)
    # Hombros y ancas
    for h, o, s, mt in (("pecho", pec+[Wp[0]*.44, Wp[1]*.10, -3], (Wp[0]*.26, Wp[1]*.52, p["lomo"]*.46), "placa"), ("cuerpo", cad+[Wc[0]*.42, -1, 1], (Wc[0]*.28, Wc[1]*.60, p["lomo"]*.50), "placa")):
        m.pon(h, o, s, giro(8, 0, -9), "escama", par=True); m.pon(h, o+[s[0]*.42, s[1]*.16, 1], (2.2*G, s[1]*.62, s[2]*.9), giro(10, 5, -12), mt, par=True); m.pon(h, o+[s[0]*.56, -s[1]*.20, 2.4], (1.9*G, s[1]*.5, s[2]*.74), giro(16, 7, -5), mt, par=True)

    # ---------- Cuello ----------
    P = pec+[0, Wp[1]*.14, -p["lomo"]*.46]; padre = "pecho"; n = p["cuello"]; rc = p["rc"]; m.cuello = []
    for i in range(n):
        h = "cuello%d" % (i+1); m.hueso(h, padre, P); m.hueso(h+"_det", h, P); m.hueso(h+"_luz", h, P); a = np.radians(p["pc"][i]); d = np.array([0, np.sin(a), -np.cos(a)]); L0 = p["lc"]*(1.06-.03*i); Q = P+d*L0
        t0, t1 = i/n, (i+1)/n; wa, wb = mezcla(rc[:2], rc[2:], t0**.8), mezcla(rc[:2], rc[2:], t1**.8); m.cuello.append((h, P.copy()))
        c, R, L, w, t = nucleo(h, Q-d*.3, P-d*1.2, wb, wa); placas(h, c, R, L, w, t, [(0, 40), (42, 42), (84, 40)], 1, alza=15, grueso=1.7, largo=1.5); vientre(h, c, R, L, w, t, 2 if n > 3 and L > 6 else 1, .58)
        o, nn = sitio(c, R, w, t, 0, 0); pua(h, o, nn, R[:, 2], (9.5, 9, 8.4, 7.6, 6.8, 6)[i]*az(.9, 1.1), 5.6, det=h+"_det")
        if i < 5: o, nn = sitio(c, R, w, t, 64, L*.1); pua(h+"_det", o, nn+R[:, 1]*.3, R[:, 2], (6, 6.4, 6, 5.2, 4.6)[i], 3.6, 1.2, par=True)
        if i in (0, 1, 3) and p["luces"] > .5: o, nn = sitio(c, R, w, t, 112, 0); grieta(h, o, nn, R[:, 2], 3.0, 26)
        P, padre = Q, h

    # ---------- Cabeza ----------
    K, HO = p["cabeza"], p["hocico"]; H0 = P.copy(); m.H0 = H0; EJ = p["ojo"]; CU = p["cuernos"]
    def H(x, y, z): return H0+np.array([x, y, z if z > -11 else -11+(z+11)*HO], float)*K
    def hc(h, a, b, mat, rot=(0, 0, 0), **k): return m.caja(h, H(*a), H(*b), mat, rot, **k)
    def hv(h, a, b, w, t, mat, **k): return m.vara(h, H(*a), H(*b), w*K, t*K, mat, **k)
    m.hueso("cabeza", padre, H0); m.hueso("cabeza_det", "cabeza", H0); m.hueso("ojos_luz", "cabeza", H(0, 1.6, -9)); m.hueso("parpado_der", "cabeza", H(6.2, 3.4, -9)); J = H(0, -2.6, -1.5); m.hueso("mandibula", "cabeza", J); m.hueso("lengua", "mandibula", H(0, -5.2, -7)); m.hueso("garganta_luz", "cabeza", H(0, -2.5, -5))
    S = dict(par=False)
    hc("cabeza", (-6.8, -3.4, -11), (6.8, 6.6, 2.5), "escama", **S); hc("cabeza", (-7.9, -2.2, -8.5), (7.9, 3.4, .8), "escama", **S); hc("cabeza", (-5, 5, -9), (5, 8, 3.4), "carbon", (-7, 0, 0), **S)
    # Hocico en cunia: tres tramos que bajan hacia la punta
    hv("cabeza", (0, 1.2, -9), (0, .6, -19.5), 11.6, 7.0, "escama", **S); hv("cabeza", (0, .5, -18), (0, -.2, -28), 9.2, 5.8, "escama", **S); hv("cabeza", (0, -.2, -26.5), (0, -.7, -34), 7.4, 5.0, "carbon", **S); hc("cabeza", (-2.9, -2.6, -35.4), (2.9, 1.5, -33), "carbon", (-10, 0, 0), **S)
    # Placas del morro, a dos aguas
    hv("cabeza", (2.5, 5.8, -8), (2.1, 4.3, -20), 5.6, 1.7, "placa", arriba=(.42, 1, 0), par=True); hv("cabeza", (2.1, 4.5, -18), (1.7, 2.9, -29.5), 4.7, 1.5, "placa", arriba=(.42, 1, 0), par=True); hv("cabeza", (1.6, 3.0, -27.5), (1.2, 2.1, -35.6), 3.7, 1.4, "placa", arriba=(.46, 1, 0), par=True)
    hv("cabeza", (0, 6.9, -7), (0, 5.2, -21), 2.3, 1.7, "cuerno", **S)
    for z, al in ((-12.5, 2.6), (-17.5, 2.2), (-22.5, 1.7)): hv("cabeza_det", (0, 5.0+(z+22)*.13, z), (0, 5.4+(z+22)*.13+al*max(.45, PU), z+2.6), 1.1, 1.9, "cuerno:punta", arriba=(0, 0, 1), **S)
    hv("cabeza", (2.0, 1.9, -33.4), (2.3, 3.6, -31.6), 1.7, 1.9, "cuerno", par=True); hc("cabeza", (1.5, .5, -35.7), (2.9, 1.6, -34.4), "negro", par=True)   # ollares con un reborde
    # Visera sobre los ojos: dos laminas que sobresalen y le dan el ceno
    CE = p["ceno"]; yc = 4.6+2.7*(1-CE); hv("cabeza", (4.4, 7.2, 1.5), (7.0, yc, -12.6), 5.0, 1.8, "placa", arriba=(.55, 1, 0), par=True); hv("cabeza", (6.4, 7.6, 3.6), (8.9-.9*(1-CE), yc+.3, -9.8), 2.6*(.5+.5*CE), 1.9*(.5+.5*CE), "cuerno", arriba=(.7, 1, 0), par=True); hv("cabeza_det", (7.6, 7.3, 1.8), (9.6, 9.6, 7.4), 1.5, 1.3, "cuerno:punta", par=True)
    # Pomulo y mejilla
    hv("cabeza", (7.6, -.4, -14), (8.6, .4, .5), 2.0, 3.7, "placa", arriba=(0, 1, 0), par=True); hv("cabeza", (6.2, -1.2, -24), (7.3, -.9, -13), 1.6, 3.0, "placa", arriba=(0, 1, 0), par=True); hv("cabeza", (7.4, -2.6, -6), (8.8, -3.4, 3.4), 1.9, 3.8, "carbon", arriba=(0, 1, 0), par=True)
    if p["detalle"]:
        for i, z in enumerate((-14.5, -18.3, -22, -25.6, -29)): w = np.interp(z, (-32, -12), (3.9, 6.1)); hv("cabeza", (w, 1.3+.03*(z+20), z-2.4), (w+.55, 1.6+.03*(z+20), z+2.2), 1.2, 2.9-.12*i, "placa", par=True)
        for a, b, w, t in (((7.9, -.9, -7.4), (9.3, -1.0, -1.6), 1.3, 2.3), ((7.7, 3.6, -3.4), (9.0, 3.9, 2.6), 1.5, 2.5), ((8.0, 1.0, -4.6), (9.5, 1.3, 1.8), 1.5, 2.3)): hv("cabeza", a, b, w, t, "placa", par=True)
        for a, b in (((8.2, -1.6, 0), (10.8, -1.2, 6.8)), ((8.4, .6, 1), (11.2, 1.0, 8.2)), ((7.9, -4.6, 1), (10.0, -6.4, 7.4))): hv("cabeza_det", a, b, .9, 2.5, "carbon", par=True); hv("cabeza_det", tuple(np.array(a)*.3+np.array(b)*.7), tuple(np.array(b)*1.28-np.array(a)*.28), .8, 1.4, "cuerno:punta", par=True)
    # Ojos hundidos bajo la visera
    e = 1.45*EJ; hc("cabeza", (6.6, .6-.5*e, -9-1.65*e), (7.75, 3.2+.35*e, -9+1.65*e), "negro", par=True); hc("ojos_luz", (7.0, 1.9-e, -9.1-1.5*e), (8.15+.12*EJ, 1.9+e*.88, -9.1+1.5*e), "ojo", par=True)
    m.caja("parpado_der", H(6.9, 2.0+e*.9, -9.1-1.75*e), H(8.5+.12*EJ, 2.6+e*.95, -9.1+1.75*e), "carbon")
    # Dientes de arriba: los colmillos y los demas
    for i, (z, l, w) in enumerate(((-33, 2.3, 1.1), (-30, 3.9, 1.5), (-26.6, 2.3, 1.1), (-23.6, 2.9, 1.2), (-20.4, 2.1, 1.0), (-17.2, 2.5, 1.1), (-14.2, 1.8, .9))):
        if r.random() > p["dientes"]+.05*(i == 1)*12: continue
        x = np.interp(z, (-34, -13), (3.0, 5.6)); hv("cabeza" if i < 4 else "cabeza_det", (x, -2.0, z), (x+.25, -2.4-l*(.25+.75*HO), z+.5), w, w*1.1, "diente", arriba=(0, 0, 1), par=True)
    hc("cabeza", (-4.6, -3.3, -30), (4.6, -2.3, -5), "boca", **S)
    # Mandibula: dos ramas, suelo, menton doble
    hv("mandibula", (5.4, -3.4, .8), (4.5, -6.6, -14), 2.9, 4.4, "escama", par=True); hv("mandibula", (4.4, -6.4, -13), (2.5, -5.9, -31.6), 2.5, 3.2, "escama", par=True); hv("mandibula", (0, -6.0, -3), (0, -7.2, -15), 8.4, 2.2, "escama", **S); hv("mandibula", (0, -7.1, -14), (0, -6.7, -31), 6.2, 1.9, "escama", **S)
    hv("mandibula", (0, -4.9, -3.5), (0, -5.5, -29.5), 5.6, .8, "boca", **S); hc("mandibula", (-2.6, -7.6, -33.4), (2.6, -4.3, -29.6), "carbon", **S)
    hv("mandibula", (6.5, -4.3, 2.4), (5.6, -7.4, -13), 1.6, 4.6, "placa", par=True); hv("mandibula", (5.3, -7.2, -11.6), (3.1, -6.9, -27), 1.5, 3.4, "placa", par=True)
    for i, (z, l) in enumerate(((-4, 4.4), (-10, 5.2), (-16, 4.4), (-22, 3.4))): f = max(.35, PU); hv("mandibula" if i % 2 else "mandibula", (4.9-i*.55, -7.6, z), (6.3-i*.6, -7.9-l*.55*f, z+l*1.0*f), 1.5, 1.4, "cuerno:punta", par=True)
    hv("mandibula", (1.7, -7.0, -32.4), (2.1, -8.6-.5*PU, -28.6), 1.7, 1.6, "cuerno:punta", par=True)
    for i, (z, l, w) in enumerate(((-32.2, 3.2, 1.3), (-28.4, 2.2, 1.0), (-25.2, 2.7, 1.1), (-22, 1.9, .9), (-18.8, 2.3, 1.0), (-15.8, 1.7, .9))):
        if r.random() > p["dientes"]: continue
        x = np.interp(z, (-33, -15), (2.1, 4.3)); hv("mandibula" if i < 3 else "mandibula", (x, -4.9, z), (x+.2, -4.5+l*(.2+.8*HO), z+.4), w, w, "diente", arriba=(0, 0, 1), par=True)
    hv("lengua", (0, -5.0, -7), (0, -4.7, -17), 2.9, .9, "boca", **S); hv("lengua", (0, -4.7, -16.5), (0, -4.3, -25), 2.1, .7, "boca", **S); hc("garganta_luz", (-3, -4.2, -4.6), (3, -2.2, -3.6), "ojo", **S)
    # Cuernos: las dos hoces grandes, unas menores debajo y las puas de la mejilla
    hoz = np.array([(5.0, 5.4, -1), (7.6, 8.0, 5.0), (10.2, 9.6, 11.4), (12.6, 10.6, 18), (14.4, 12.2, 24.4), (15.2, 15.0, 30.4), (14.8, 18.9, 35.4), (13.4, 23.6, 39.4), (11.4, 28.8, 42)], float); gr = np.array([6.6, 6.3, 5.8, 5.2, 4.5, 3.7, 2.9, 1.9, .7])
    if CU > .2:
        q = np.linspace(0, 8, 9) if CU > .6 else np.linspace(0, 6, 6); X = np.array([[np.interp(t, range(9), hoz[:, j]) for j in range(3)] for t in q]); X = X[0]+(X-X[0])*CU; g = np.interp(q, range(9), gr)*(.45+.55*CU); g[-1] = .7
        m.cadena("cabeza", [H(*x) for x in X], g*K, "cuerno", mas=1.1*CU, gira=45, punta="cuerno:punta", par=True); hv("cabeza", (4.9, 5.4, -2.5), (7.6, 8.3, 4.6), 7.4*(.4+.6*CU), 5.6*(.4+.6*CU), "placa", par=True)
        b = np.array([(7.2, 2.6, .5), (10.0, 2.4, 8), (12.6, 3.6, 15), (14.2, 6.6, 21.4)], float); m.cadena("cabeza", [H(*(b[0]+(x-b[0])*(.25+.75*CU))) for x in b], np.array([3.9, 3.1, 2.1, .8])*K*(.5+.5*CU), "cuerno", mas=.8, gira=45, punta="cuerno:punta", par=True)
        b = np.array([(7.6, -2.4, 1), (10.4, -3.9, 7.4), (12.2, -4.4, 13)], float); m.cadena("cabeza_det", [H(*(b[0]+(x-b[0])*(.25+.75*CU))) for x in b], np.array([2.9, 2.0, .7])*K*(.5+.5*CU), "cuerno", mas=.6, gira=45, punta="cuerno:punta", par=True)
    else:                                                                                  # botones de cuerno en la cria
        hv("cabeza", (4.6, 6.4, -1), (5.8, 9.4, 3.2), 3.4, 3.4, "cuerno:punta", par=True); hv("cabeza_det", (7.4, 2.2, .5), (9.4, 2.8, 4.4), 2.1, 2.1, "cuerno:punta", par=True)
    if PU > .35:
        for z, a in ((-5, 4.6), (-.5, 6.2)): pua("cabeza", H(0, 7.6, z), (0, 1, .1), (0, 0, 1), a*K, 4.2*K, 1.5)

    # ---------- Cola ----------
    P = cad+[0, Wc[1]*.06, p["lomo"]*.40]; padre = "cuerpo"; n = p["cola"]; rk = p["rk"]; m.cola = []
    for i in range(n):
        h = "cola%d" % (i+1); m.hueso(h, padre, P); m.hueso(h+"_det", h, P); m.hueso(h+"_luz", h, P); a = np.radians(p["pk"][i]); d = np.array([0, np.sin(a), np.cos(a)]); L0 = mezcla(p["lk"][0], p["lk"][1], i/(n-1)); Q = P+d*L0; f = lambda t: mezcla(rk[:2], rk[2:], t**.85); wa, wb = f(i/n), f((i+1)/n); m.cola.append((h, P.copy()))
        c, R, L, w, t = nucleo(h, P-d*.8, Q+d*.4, wa, wb); angs = [(0, 50), (52, 50), (100, 46)] if i < 6 else [(0, 80), (80, 70)]; placas(h, c, R, L, w, t, angs, 1, alza=13, grueso=1.5*(1-.05*i), largo=1.4)
        m.pon(h, c+R @ [0, -t*.47, 0], (w*.62, 1.6*G+.3, L*1.1), R @ giro(6, 0, 0), "vientre", quita=("up",), par=False)
        o, nn = sitio(c, R, w, t, 0, 0); al = (9, 9, 8.6, 8, 7.2, 6.4, 5.6, 5, 4)[i]*az(.88, 1.12)
        if i < 3: o2, n2 = sitio(c, R, w, t, 20, 0); pua(h, o2, n2+[.08, .2, 0], R[:, 2], al, 5.2, det=h+"_det", par=True)
        else: pua(h, o, nn, R[:, 2], al, 5, det=h+"_det")
        if i in (2, 3, 4, 5, 6, 7): o, nn = sitio(c, R, w, t, 84, L*.2); pua(h+"_det" if i % 2 else h, o, nn+R[:, 1]*.12, R[:, 2], (0, 0, 5, 5.6, 5.6, 5.4, 5, 4.4)[i], 3.2, 1.2, par=True)
        if i in (0, 1, 2, 4) and p["luces"] > .5: o, nn = sitio(c, R, w, t, 76, -L*.18); grieta(h, o, nn, R[:, 2], 3.0-.25*i, 22)
        P, padre = Q, h
    # Remate: dos hojas en media luna
    k = (.3+.7*PU)*(1 if PU > .4 else .8); e = P-d*2
    m.cadena(h, [e+np.array(x)*k for x in ((0, .5, 0), (4.6, 2.0, 5), (7.4, 3.2, 11.5), (6.4, 4.4, 19), (2.2, 5.4, 25))], np.array([4.6, 4.2, 3.4, 2.3, .8])*k, "cuerno", t=.62, mas=1.0*k, punta="cuerno:punta", par=True); m.vara(h, e, e+np.array((0, 3.4, 12.5))*k, 1.8*k, 3.0*k, "cuerno:punta", par=False)

    # ---------- Patas ----------
    def pata(nom, pad, J, g, tras):
        A, B, C, D = [np.array(q, float) for q in J]; hs = [nom+"1_der", nom+"2_der", nom+"3_der", nom+"4_der"]; m.hueso(hs[0], pad, A); m.hueso(hs[1], hs[0], B); m.hueso(hs[2], hs[1], C); m.hueso(hs[3], hs[2], D); m.hueso(hs[1]+"_det", hs[1], B)
        fuera = np.array([1., 0, 0]); f = p["pie"]
        m.vara(hs[0], A+(B-A)*-.10, B, g[0]*.86, g[0]*1.28, "escama", (0, 0, -1), 2); m.vara(hs[0], A+(B-A)*.02, A+(B-A)*.74, g[0], g[0]*.96, "escama", (0, 0, -1), 0, 45*.0)
        m.vara(hs[1], B, C, g[1]*.92, g[1]*1.12, "escama", (0, 0, -1), 2.4); m.vara(hs[1], B+(C-B)*.06, B+(C-B)*.58, g[1]*1.12, g[1]*1.2, "escama", (0, 0, -1)); m.vara(hs[2], C, D, g[2], g[2]*.96, "escama", (0, 0, -1), 2.2)
        for i, (X, Y, hh, w) in enumerate(((A, B, hs[0], g[0]), (B, C, hs[1], g[1]), (C, D, hs[2], g[2]))):
            d = uno(Y-X); L = np.linalg.norm(Y-X)
            for j in range(3 if i < 2 else 2):                                             # escamas grandes por fuera, unas sobre otras
                if r.random() > PL+.35: continue
                t = (.10+.31*j) if i < 2 else (.18+.42*j); o = X+d*L*t+fuera*w*(.50 if i else .46); F = marco(d, fuera) @ giro(-10, 0, az(-5, 5)); m.pon(hh, o+fuera*.7*G, (w*(1.02-.08*j), 1.7*G+.2, L*.42), F, "placa", quita=("down",))
            o = X+d*L*.38-np.array([0, 0, w*.60]); m.pon(hh, o, (w*.78, 1.6*G+.2, L*.52), marco(d, (0, 0, -1)) @ giro(-9, 0, 0), "placa", quita=("down",))
            if i == 0: o = X+d*L*.74-np.array([0, 0, w*.56]); m.pon(hh, o, (w*.7, 1.5*G+.2, L*.36), marco(d, (0, 0, -1)) @ giro(-12, 0, 0), "placa", quita=("down",))
        q = B+np.array([0, 1, g[1]*.55 if not tras else -g[1]*.55]); s = 1 if not tras else -1                # codo y rodilla
        if PU > .35: m.cadena(hs[1]+"_det" if not tras else hs[1]+"_det", [q, q+[.6, 3.4*PU+1, s*4.5*PU], q+[1.0, 5.6*PU+1, s*9*PU]] if not tras else [q, q+[.8, 2.6, -3.6*PU], q+[1.2, 4.6, -6.6*PU]], np.array([3.0, 2.1, .7])*(.4+.6*PU), "cuerno", gira=45, punta="cuerno:punta")
        else: m.pon(hs[1], q, (g[1]*.5, g[1]*.5, g[1]*.4), giro(20, 0, 0), "placa")
        if tras: q = C+[0, 1, g[2]*.5]; m.cadena(hs[2], [q, q+[0, 1.2, 3.2*max(.5, PU)], q+[0, .4, 6.4*max(.4, PU)]], np.array([2.6, 1.9, .6]), "garra", gira=45)
        # Pie: palma, cuatro dedos y garras en gancho
        m.vara(hs[3], D+[0, -.4, 3.4*f], D+[0, -1.0, -4.6*f], g[2]*1.24, 4.4, "escama"); m.vara(hs[3], D+[0, 1.9, 2.4], D+[0, .7, -5*f], g[2]*1.02, 1.6*G+.3, "placa")
        for x, gg, l in ((-3.3, -15, 6.4), (0, 0, 7.6), (3.3, 15, 6.4)):
            s_, c_ = np.sin(np.radians(gg)), np.cos(np.radians(gg)); dd = np.array([s_, 0, -c_]); o = D+np.array([x*f, -1.5, -3.6*f]); l = l*f
            m.vara(hs[3], o, o+dd*l*.62+[0, .7, 0], 3.1*f, 3.2, "escama"); m.vara(hs[3], o+dd*l*.5+[0, .8, 0], o+dd*l+[0, -.5, 0], 2.7*f, 2.9, "placa"); m.cadena(hs[3], [o+dd*l*.90+[0, .2, 0], o+dd*(l+2.9)+[0, .1, 0], o+dd*(l+5.2)+[0, -1.9, 0]], np.array([2.3, 1.7, .5])*f*(.72+.28*PU), "garra", arriba=(0, 1, 0), t=1.15, mas=.5)
        o = D+np.array([-g[2]*.5, -1.2, 3.4*f]); m.cadena(hs[3], [o, o+[-1.5, .5, 3.4*f], o+[-2.0, -1.1, 6.0*f]], np.array([2.4, 1.7, .5])*f, "garra", mas=.4)
    pata("brazo", "pecho", p["brazo"], p["gb"], False); pata("pierna", "cuerpo", p["pierna"], p["gp"], True)

    # ---------- Alas: brazo, antebrazo, mano y cuatro dedos, cada uno con su hueso; las membranas son planos ----------
    Sx, E, W, D, F = p["ala"]; Sx, E, W, F = [np.array(q, float) for q in (Sx, E, W, F)]; D = [np.array(q, float) for q in D]; ga = p["ga"]
    m.hueso("ala_der", "pecho", Sx); m.hueso("antebrazo_der", "ala_der", E); m.hueso("mano_der", "antebrazo_der", W); m.membranas = []
    for i in range(4): m.hueso("dedo%d_der" % (i+1), "mano_der", W)
    up = (0, 1, 0)
    def miembro(h, A, B, w0, w1, n=3, pl=True):
        d = B-A; L = np.linalg.norm(d)
        for j in range(n): a, b = j/n, (j+1)/n; w = mezcla(w0, w1, (a+b)/2); m.vara(h, A+d*a, A+d*b, w, w*.9, "escama", up, 1.0, 45 if j % 2 else 0)
        m.vara(h, A+d*.04, A+d*.95, mezcla(w0, w1, .5)*.66, mezcla(w0, w1, .5)*1.22, "escama", up, 0)
        if pl:
            for j in range(4):
                if r.random() > PL+.3: continue
                t = .12+.22*j; w = mezcla(w0, w1, t); m.pon(h, A+d*t+[0, w*.56, 0], (w*1.15, 1.4*G+.2, L*.29), marco(d, up) @ giro(-9, 0, az(-4, 4)), "placa", quita=("down",))
    miembro("ala_der", Sx-[3, 0, 0], E, 8.6*ga, 6.8*ga, 4); miembro("antebrazo_der", E, W, 6.8*ga, 4.8*ga, 5); m.pon("antebrazo_der", E, (7.4*ga, 7*ga, 7.4*ga), giro(0, 40, 0), "placa")
    if PU > .3: m.cadena("antebrazo_der", [E+[0, 1, 2], E+[1.5, 2.6, 7*PU+1], E+[2.0, 1.6, 13*PU+1]], np.array([3.6, 2.5, .7])*ga, "cuerno", gira=45, punta="cuerno:punta")
    m.pon("mano_der", W, (7.2*ga, 6.6*ga, 7.2*ga), giro(0, 32, 0), "placa"); m.pon("mano_der", W+[.4, 2.8*ga, -.5], (5.4*ga, 2*G+.3, 5.6*ga), giro(-6, 32, 6), "placa")
    g = .35+.65*PU; m.cadena("mano_der", [W+[-.5, 1, -2.5], W+np.array([-2.5, 4.2, -8.5])*g, W+np.array([-1, 5.0, -14.5])*g, W+np.array([2.6, 3.4, -19])*g], np.array([4.0, 3.3, 2.2, .7])*ga, "garra", gira=45, mas=.7)
    for i, d in enumerate(D):
        h = "dedo%d_der" % (i+1); v = d-W; L = np.linalg.norm(v); n = 4; w0 = (3.9, 3.6, 3.4, 3.2)[i]*ga
        for j in range(n): m.vara(h, W+v*j/n, W+v*(j+1)/n, mezcla(w0, 1.3*ga, (j+.5)/n), mezcla(w0, 1.3*ga, (j+.5)/n), "cuerno" if j == n-1 else "escama", up, .8, 45 if j % 2 else 0)
        for j in (1, 2): m.pon(h, W+v*j/n, (w0*(1.16-.2*j), w0*(1.10-.2*j), 2.6*ga), marco(v, up), "placa")
        m.vara(h, d-uno(v)*1, d+uno(v)*4*g+[0, -.6, 0], 1.1*ga, 1.1*ga, "garra", up)
    # Cada panel cuelga del dedo de atras y va en un hueso alineado con el, para poder recogerlo al plegar
    def panel(nom, pad, piv, hacia, poli, alto):
        """Plano horizontal con la punta en 'piv'; 'hacia' marca su eje X. La forma la recorta la transparencia de la textura."""
        v = np.asarray(hacia, float)-piv; a = np.degrees(np.arctan2(-v[2], v[0])); R = giro(0, a, 0); m.hueso(nom, pad, piv+[0, alto, 0], (0, a, 0)); Q = np.array([(np.asarray(q, float)-piv) @ R for q in poli]); lo, hi = Q.min(0), Q.max(0)
        c = piv+[0, alto, 0]+[(lo[0]+hi[0])/2, 0, (lo[2]+hi[2])/2]; k = m.pon(nom, c, (hi[0]-lo[0], 0, hi[2]-lo[2]), np.eye(3), "membrana", quita=("west", "east", "north", "south", "down")); m.membranas.append((k, Q[:, [0, 2]]-[(lo[0]+hi[0])/2, (lo[2]+hi[2])/2]))
    def borde(a, b, hunde, piv): n = 9; q = [mezcla(a, b, t) for t in np.linspace(0, 1, n)]; return [x+(piv-x)*hunde*np.sin(np.pi*t)**.8 for x, t in zip(q, np.linspace(0, 1, n))]
    for i in range(3): a, b = D[i], D[i+1]; o = uno(np.cross(b-W, a-W))[1]; panel("tela%d_der" % (i+1), "dedo%d_der" % (i+2), W, b, [W]+borde(a+(a-b)*.03, b, .17, W), -.25-.18*i)
    panel("tela4_der", "antebrazo_der", E, W, [E+(F-D[3])*.04, W, D[3]+(D[3]-D[2])*-.03, D[3], D[3]+(F-D[3])*.05], -.85)
    panel("tela5_der", "ala_der", Sx, Sx+[10, 0, 0], [Sx+[-4, 0, -1], E, D[3]+[2, 0, 0]]+borde(D[3], F, .16, Sx)[1:]+[F+[-3, 0, 0]], -1.05)
    return m
