"""La forma de la Gran Voragine, pieza a pieza. Un pixel del modelo son dos del juego (se dibuja al doble): 8 pixeles = 1 bloque.
El eje del cuerpo pasa por el origen, a lo largo de Z, con la cabeza hacia -Z: el juego ensarta los anillos en la trayectoria."""
import sys, os
AQUI = os.path.dirname(os.path.abspath(__file__)); sys.path.insert(0, AQUI); sys.path.append(AQUI+"/../dragon_sombrio")
import numpy as np
from cubos import Modelo, giro, marco, uno, M
Z = np.array([0, 0, 1.])
ADULTO = dict(pecho=(0, 57, 0)); PASO = 48                                                                    # un anillo cada 6 bloques
def cp(a, rx, ry=None, z=0): a = np.radians(a); return np.array([np.sin(a)*rx, np.cos(a)*(ry or rx), z])

class V(Modelo):
    def __init__(m, sem): super().__init__(); m.r = np.random.default_rng(sem); m.hueso("raiz", None, (0, 0, 0))
    def az(m, a, b): return m.r.uniform(a, b)
    def losa(m, h, a, b, c, d, t, mat, mas=1.05, largo=1.06, hunde=0, cierra=False, **k):
        """Cubre con una losa facetada el cuadro a-b (delante) c-d (detras); 'fuera' sale del eje."""
        a, b, c, d = (np.asarray(x, float) for x in (a, b, c, d)); f, g = (a+b)/2, (c+d)/2; eje = g-f; n = np.cross(eje, (b-a)+(d-c)); q = (f+g)/2
        ref = k.pop("fuera", q*[1, 1, 0]); n = uno(n)*(1 if n @ ref >= 0 else -1); w = max(np.linalg.norm(b-a), np.linalg.norm(d-c))
        return m.pon(h, q-n*(t/2+hunde), (w*mas, t, np.linalg.norm(eje)*largo), marco(eje, n), mat, quita=() if cierra else ("down",), **k)
    def loft(m, h, S, t, mat, **k):
        """Piel facetada entre secciones; cada una es una lista de puntos de la mitad derecha, de arriba abajo."""
        for A, B in zip(S, S[1:]):
            for j in range(len(A)-1): m.losa(h, A[j], A[j+1], B[j], B[j+1], t, mat if isinstance(mat, str) else mat[j], par=True, **k)
    def cristal(m, h, o, n, g, k=4):
        """Un punado de cristales que asoman de la coraza."""
        for i in range(k):
            d = uno(np.asarray(n)+m.r.normal(0, .38, 3)); l = g*m.az(.7, 1.9); w = g*m.az(.30, .52); p = np.asarray(o)+m.r.normal(0, .35, 3)*g
            m.pon(h, p+d*l*.35, (w, w, l), marco(d, (0, 0, 1)) @ giro(0, 0, m.az(0, 90)), "mineral", par=False)
    def gancho(m, h, p, d, curva, l, w, mat, tramos=3, t=.8, punta=None, **k):
        """Diente, espolon o espina: una caja tras otra, cada vez mas finas, torciendo hacia 'curva'."""
        P = [np.asarray(p, float)]; d = uno(d); c = np.asarray(curva, float)
        for i in range(tramos): P.append(P[-1]+d*l/tramos); d = uno(d+c/tramos)
        m.cadena(h, P, [w*(1-.86*(i/tramos)**1.25) for i in range(tramos+1)], mat, arriba=uno(np.cross(d, [1, .2, .1])), t=t, mas=w*.12, punta=punta, **k)

def anillo(sem, r=66, alto=.96, placas=((0, 31), (31, 30), (61, 30), (91, 29), (119, 27)), puas=(1., .62, .45), lado=1., cristales=0, rotas=0., cic=False, liso=False, estrecho=1.):
    """Un anillo del cuerpo: funda de escamas, placas en dos pisos, vientre con crestas de agarre, espinas y espolones."""
    m = V(sem); ry = r*alto; L = PASO; n = 12
    for h in ("anillo", "anillo_det"): m.hueso(h, "raiz", (0, 0, 0))
    for h in ("placa_dorso", "placa_der"): m.hueso(h, "anillo", (0, 0, -20))                        # las placas se ahuecan al respirar y al sacudirse
    for h in ("placa_dorso", "placa_der"): m.hueso(h+"_det", h, (0, 0, -20)) if h == "placa_dorso" else m.hueso("placadet_der_det", h, (0, 0, -20))
    for i in range(n):                                                         # funda
        a = (i+.5)*360/n; w = 2*r*.90*np.tan(np.pi/n)*1.02
        m.pon("anillo", cp(a, r*.90-3, ry*.90-3, 3), (w, 6, L+26), marco(Z, cp(a, 1, 1/alto)), "escama", quita=("down", "north", "south", "west", "east"), par=False)
    for a, am in placas:                                                       # coraza
        h = "placa_dorso" if a < 20 else "placa_der"; d = "placa_dorso_det" if a < 20 else "placadet_der_det"; o = cp(a, r*.93, ry*.93); nn = uno(cp(a, 1, 1/alto)); w = np.radians(am)*r*1.06; par = a > 1; g = 9 if a < 100 else 7
        F = marco(Z, nn) @ giro(-9, 0, 0); roto = m.r.random() < rotas; l = L*1.22*(.72 if roto else 1)
        mt = "coraza" if a < 70 else "umbra"
        m.pon(h, o+nn*(g*.35)+Z*(1-(L*.15 if roto else 0)), (w, g, l), F, mt+":cicatriz" if cic and a in (31, 61) else mt, quita=("down",), par=par)
        m.pon(h, o+nn*(g*.35+5.5)+Z*6, (w*.66, 7, l*.72), F, mt, quita=("down",), par=par)                              # segundo piso
        m.pon(h, o+nn*(g*.35-1.5)+Z*(-L*.50), (w*1.02, 5, 15), F @ giro(-7, 0, 0), "roca", quita=("down", "north"), par=par)       # collar oscuro de delante
        if not liso and a < 100: m.pon(d, o+nn*(g*.35+10.5)+Z*9, (w*.20, 6, l*.56), F @ giro(-3, 0, 0), "espina", quita=("down",), par=par)   # quilla
        for q in range(0 if roto else 3):                                       # dientes del borde de atras
            x = (q-1)*w*.33; e = F @ np.array([x, g*.1+1, l*.5]); m.pon(d, o+nn*(g*.35)+Z+e, (w*m.az(.17, .26), g*.8, m.az(7, 15)), F @ giro(-4, m.az(-14, 14), 0), mt, quita=("down", "north"), par=par)
        if am > 20 and not liso:
            for q in range(2): x = m.az(-.4, .4)*w; zz = m.az(-.35, .35)*l; m.pon(d, o+nn*(g*.35)+F @ np.array([x, g*.5+1, zz]), (m.az(4, 9), 4, m.az(4, 9)), F @ giro(0, m.az(0, 60), 0), "roca", quita=("down",), par=par)   # nudos
        if roto: m.pon(h, o+nn*(g*.1)+Z*(l*.55), (w*.9, 6, L*.5), F, "roca", quita=("down",), par=par)
    for a in (91, 119): m.pon("anillo", cp(a-14, r*.95, ry*.95, 2), (9, 8, L*1.1), marco(Z, cp(a-14, 1)) @ giro(-5, 0, 0), "roca", quita=("down",), par=True)
    for a, w in ((148, .46), (180, .62)):                                     # vientre
        nn = cp(a, 1); W = r*w
        for q in range(3): z = (q-1)*L/3; m.pon("anillo", cp(a, r*.92, ry*.92, z), (W, 9, L/3*1.25), marco(Z, nn) @ giro(-11, 0, 0), "vientre", quita=("down",), par=a < 179)
        for q in range(3): m.pon("anillo_det", cp(a, r*.99, ry*.99, (q-1)*L/3+5), (W*.8, 6, 5), marco(Z, nn) @ giro(-24, 0, 0), "espina", quita=("down",), par=a < 179)
    A, B, C = puas
    if A:                                                                      # cresta: hoja central y dos hileras menores
        for z, k in ((-8, 1.), (17, .62)):
            b = cp(0, 1, ry*1.02, z); m.gancho("placa_dorso", b, (0, .9, .55), (0, -.15, .9), 44*A*k, 17*k*A**.5, "espina", 4, 1.7, "espina:punta", par=False)
            m.pon("placa_dorso", b+[0, 3, 0], (13*k, 12, 24*k), giro(-10, 0, 0), "roca", quita=("down",), par=False)
        for a, z, k in ((31, 8, B), (61, -4, C), (61, 18, C*.7)): m.gancho("placa_der", cp(a, r*1.03, ry*1.03, z), uno(cp(a, 1)+[0, 0, .7]), (0, 0, 1.1), 34*k, 12*k**.6, "espina", 3, 1.2, "espina:punta")
    if lado:                                                                   # espolones con los que empuja la arena
        for z, k in ((-10, 1.), (14, .7)): m.gancho("placa_der", cp(97, r*1.0, ry, z), (1, -.25, .75), (-.1, -.2, 1.1), 40*lado*k, 16*lado**.5*k, "espina", 3, .7, "espina:punta")
    for i in range(cristales): a = m.az(-75, 75); m.cristal("placa_dorso" if abs(a) < 15 else "placa_der" if a > 0 else "placa_izq", cp(a, r*1.03, ry*1.03, m.az(-16, 16)), cp(a, 1), m.az(8, 13))
    return m

def punta():
    """El final de la cola: cinco tramos que se estrechan, una maza de placas y un aguijon de hueso romo."""
    m = V(41); m.hueso("anillo", "raiz", (0, 0, 0)); m.hueso("anillo_det", "anillo", (0, 0, 0)); R = [26, 24, 21, 23, 15, 5]; z = [-20, 12, 42, 70, 98, 128]
    for i in range(5):
        for j in range(8):
            a, b = j*45-22.5, j*45+22.5; m.losa("anillo", cp(a, R[i]*.9, None, z[i]), cp(b, R[i]*.9, None, z[i]), cp(a, R[i+1]*.9, None, z[i+1]), cp(b, R[i+1]*.9, None, z[i+1]), 5, "escama" if i < 3 else "roca", par=False)
        for a, am in ((0, 52), (52, 50), (104, 48), (156, 46)):
            c, d = R[i], R[i+1]; par = a > 1; q = m.losa("anillo", cp(a-am/2, c, None, z[i]), cp(a+am/2, c, None, z[i]), cp(a-am/2, d+4, None, z[i+1]), cp(a+am/2, d+4, None, z[i+1]), 6, "coraza", largo=1.14, hunde=-4, par=par)
        k = 1-.12*i
        m.gancho("anillo", (0, R[i]+3, z[i]+14), (0, .8, .7), (0, -.1, .9), 25*k*(1.5 if i == 3 else 1), 10*k, "espina", 3, 1.4, "espina:punta", par=False)
        m.gancho("anillo", cp(90, R[i]+2, None, z[i]+14), (1, 0, .8), (0, 0, 1), 20*k*(1.7 if i == 3 else 1), 9*k, "espina", 3, .8, "espina:punta")
    m.gancho("anillo", (0, 0, 120), (0, .05, 1), (0, .1, 0), 34, 17, "espina", 3, .9, "espina:punta", par=False); m.cristal("anillo", (0, 22, 62), (0, 1, .2), 8); m.cristal("anillo", (17, 12, 84), (1, .6, .2), 7)
    return m

def cabeza():
    m = V(11); r = m.r; az = m.az
    m.hueso("cuello", "raiz", (0, 0, 20)); m.hueso("craneo", "cuello", (0, 6, 0)); m.hueso("craneo_det", "craneo", (0, 6, 0)); m.hueso("ojos_luz", "craneo", (0, 30, -60)); m.hueso("nodos_luz", "craneo", (0, 30, -60))
    m.hueso("mandibula", "craneo", (0, -14, -22)); m.hueso("mand_der", "mandibula", (52, -18, -26)); m.hueso("mand_der_det", "mand_der", (52, -18, -26)); m.hueso("mejilla_der", "craneo", (72, 10, -30))
    for i, (x, y, z) in enumerate(((0, 66, 6), (42, 56, 6), (70, 26, 6), (72, -18, 6), (44, -56, 6))): m.hueso("gola%d%s" % (i, "_der" if x else ""), "cuello", (x, y, z))
    for i in range(3): m.hueso("fauce%d" % (i+1), "craneo", (0, -4, -58+28*i))

    # ---------- Craneo: una pala de hueso, ancha en las cejas y roma delante ----------
    #      z     medio ancho arriba/lado, alto del lomo, del costado y del labio
    Q = [(14, 44, 68, 62, 30, -6), (-28, 50, 80, 70, 34, -8), (-70, 50, 87, 70, 36, -4), (-112, 44, 84, 60, 32, -2), (-150, 35, 70, 46, 24, -6), (-180, 24, 50, 31, 14, -13), (-198, 14, 32, 19, 4, -18)]
    S = [[np.array(p, float) for p in ((0, yt+3, z), (wt*.62, yt, z), (wt*1.15, yt*.80, z), (ws, ym, z), (ws*.97, yl, z))] for z, wt, ws, yt, ym, yl in Q]
    m.loft("craneo", S, 10, ["coraza", "coraza", "coraza", "roca"], mas=1.06, largo=1.10)
    for i, ((z, wt, ws, yt, ym, yl), (z2, wt2, ws2, yt2, ym2, yl2)) in enumerate(zip(Q, Q[1:])):    # paladar
        m.losa("craneo", (0, yl+10, z), (ws*.93, yl+4, z), (0, yl2+9, z2), (ws2*.93, yl2+4, z2), 7, "encia", fuera=np.array([0, -1, 0.]), par=True, largo=1.12)
    # Segundo piso: lanzas de hueso que montan unas sobre otras hacia la nuca
    for z, w, l, y, x, rz in ((-176, 30, 46, 33, 0, 0), (-142, 38, 56, 53, 0, 0), (-100, 44, 62, 70, 0, 0), (-54, 48, 66, 80, 0, 0), (-10, 50, 60, 78, 0, 0), (-158, 26, 48, 38, 32, -30), (-118, 32, 58, 55, 46, -32), (-72, 36, 64, 65, 54, -34), (-24, 36, 62, 62, 56, -36)):
        inc = 25 if z < -130 else 14 if z < -80 else 2; F = giro(inc-7, 0, rz)
        m.pon("craneo", (x, y+3, z), (w, 9, l), F, "coraza:cicatriz" if x and z == -72 else "coraza", quita=("down",), par=x > 0); m.pon("craneo", np.array([x, y+3, z])+F @ [0, 7, 7], (w*.55, 8, l*.66), F, "coraza", quita=("down",), par=x > 0)
        m.pon("craneo_det", np.array([x, y+3, z])+F @ [0, 12, 10], (w*.16, 7, l*.55), F @ giro(-4, 0, 0), "espina", quita=("down",), par=x > 0)
    # Tres proas: la central se alza en la nuca como una quilla de barco
    for z, k, y in ((-128, .5, 66), (-88, .75, 80), (-44, 1.05, 90), (0, 1.35, 88)): m.gancho("craneo", (0, y, z), (0, .75, .7), (0, -.2, .8), 46*k, 20*k**.7, "espina", 4, 1.8, "espina:punta", par=False)
    for z, k, x, y in ((-96, .55, 54, 62), (-52, .8, 64, 62), (-8, 1., 64, 56)): m.gancho("craneo", (x, y, z), (.6, .5, .75), (.1, -.1, .8), 42*k, 18*k**.7, "espina", 4, 1.1, "espina:punta", par=True)
    # Ceja: el alero que da los 22 bloques de ancho, con contrafuertes
    for i, (z, x, l) in enumerate(((-128, 78, 40), (-96, 84, 44), (-62, 86, 44), (-28, 81, 42))):
        m.pon("craneo", (x-4, 37-i*.5, z), (26, 11, l), giro(4, -9+6*i, -24), "coraza", par=True); m.pon("craneo", (x-9, 26, z), (12, 20, 13), giro(0, 0, 16), "roca", par=True)
        m.gancho("craneo", (x+4, 36, z+6), (.95, -.05, .55), (-.1, .1, .8), 17+4*i, 12, "espina", 3, .8, "espina:punta", par=True)
    # Ojos, pequenios, hundidos bajo la ceja
    for z, x, y, g in ((-116, 84, 13, 8), (-97, 87, 17, 11), (-79, 88, 13, 7)):
        m.pon("craneo", (x-3, y, z), (10, g+9, g+9), giro(0, 0, 12), "roca", par=True)
        for q in ("ojos_luz",): m.pon(q, (x+2.1, y, z), (2, g*.8, g), giro(0, 0, 12), "ojo", quita=("west",), par=True)
        m.pon("craneo", (x+1, y+g*.95, z), (6, 3, g+9), giro(0, 0, -14), "coraza", par=True)
    # Relieve del costado: costillas de hueso
    for i in range(6): z = -138+i*23; m.vara("craneo", (76-abs(i-3)*2, 24, z), (70-abs(i-3)*2, -5, z-7), 9, 9, "coraza" if i % 2 else "espina", arriba=(1, 0, 0))

    # ---------- Boca: tres hileras arriba, el embudo y sus aros de dientes ----------
    def labio(t):                                                            # del centro del morro (0) a la comisura (1)
        X = [0, 20, 40, 58, 72, 80, 80, 74]; ZZ = [-198, -194, -182, -160, -130, -96, -62, -36]; Y = [-19, -18, -14, -9, -5, -5, -7, -9]; s = np.linspace(0, 1, 8); return np.array([np.interp(t, s, X), np.interp(t, s, Y), np.interp(t, s, ZZ)])
    for t in np.linspace(.0, 1, 17)[:-1]: a, b = labio(t), labio(t+1/16); m.vara("craneo", a+[0, 1, 0], b+[0, 1, 0], 13, 12, "piel", mas=5, par=True)            # encia exterior
    for i, t in enumerate(np.linspace(.035, .93, 11)):
        o = labio(t); k = (1.25, .72, 1.05, .8, 1.3, .75, 1.1, .7, .95, .6, .7)[i]; dentro = uno(np.array([-o[0]*.5, 0, -(o[2]+90)*.35]))
        m.gancho("craneo", o+[0, -3, 0], uno(np.array([o[0]*.004, -1, -.12])), dentro*.75+[0, -.2, .25], 44*k, 15*k**.5, "diente", 4, .8, par=True)
        m.pon("craneo", o+[0, -5, 0], (17*k**.5, 10, 17*k**.5), giro(0, 30*i, 0), "encia", par=True)
    for i, t in enumerate(np.linspace(.08, .90, 12)): o = labio(t)*[.80, 1, .93]+[0, 4, -4]; m.gancho("craneo", o, (0, -1, .1), (-.3*np.sign(o[0]+.1), 0, .5), az(17, 25), 8, "diente", 3, .8, par=True)
    for i, t in enumerate(np.linspace(.12, .86, 11)): o = labio(t)*[.60, 1, .86]+[0, 6, -8]; m.gancho("craneo_det", o, (0, -1, .3), (0, 0, .6), az(9, 14), 5.5, "diente", 2, .8, par=True)
    for i, (z, ra, n) in enumerate(((-62, 53, 11), (-36, 42, 10), (-12, 31, 8))):
        h = "fauce%d" % (i+1)
        for j in range(10): a, b = j*36, j*36+36; m.losa(h, cp(a, ra+7, (ra+7)*.66, z-16)+[0, -6, 0], cp(b, ra+7, (ra+7)*.66, z-16)+[0, -6, 0], cp(a, ra-4, (ra-4)*.66, z+14)+[0, -6, 0], cp(b, ra-4, (ra-4)*.66, z+14)+[0, -6, 0], 5, "encia", fuera=-cp(a+18, 1), par=False)
        for j in range(n): a = (j+.5*(i % 2))*360/n; o = cp(a, ra, ra*.66, z)+[0, -6, 0]; m.gancho(h, o, uno(-cp(a, 1)+[0, 0, -.25]), (0, 0, 1.3), 21-4*i, 9-1.5*i, "diente", 3, .8, par=False)
    m.pon("fauce3", (0, -6, 6), (50, 34, 3), giro(), "encia", par=False)

    # ---------- Mandibula: dos palas que se cierran en el centro y pueden abrirse a los lados ----------
    J = [(-20, 50, 78, -14, -44), (-60, 30, 82, -14, -56), (-100, 14, 79, -14, -60), (-138, 4, 66, -16, -55), (-168, 2, 46, -20, -45), (-188, 2, 25, -25, -35)]
    SJ = [[np.array(p, float) for p in ((we, yt, z), (we+1, (yt+yb)/2-4, z), (we*.78+wi*.22, yb, z), (wi*.8+we*.2, yb-6, z), (wi, yb-3, z))] for z, wi, we, yt, yb in J]
    for A, B in zip(SJ, SJ[1:]):
        for j, mt in enumerate(("roca", "coraza", "coraza", "vientre")): m.losa("mand_der", A[j], A[j+1], B[j], B[j+1], 9, mt, fuera=np.array([1. if j < 2 else .2, 0 if j < 1 else -1, 0]), largo=1.10)
        m.losa("mand_der", A[0]-[8, 0, 0], A[4]+[1, 10, 0], B[0]-[8, 0, 0], B[4]+[1, 10, 0], 7, "encia", fuera=np.array([-.5, 1, 0.]), largo=1.12)
    for i, (z, x, y, w) in enumerate(((-44, 74, -46, 30), (-84, 72, -54, 34), (-122, 60, -54, 32), (-154, 42, -47, 26))):
        m.pon("mand_der", (x, y, z), (w, 9, 46), giro(-6, 14*(i > 1)+6*i, 52), "coraza", quita=("up",)); m.gancho("mand_der", (x+4, y-9, z+6), (.45, -.8, .6), (0, .1, .9), 22+3*i, 11, "espina", 3, .9, "espina:punta")
    def bajo(t): X = [10, 24, 44, 62, 75, 79, 76]; ZZ = [-187, -182, -166, -140, -106, -72, -40]; Y = [-26, -25, -21, -17, -14, -13, -13]; s = np.linspace(0, 1, 7); return np.array([np.interp(t, s, X), np.interp(t, s, Y), np.interp(t, s, ZZ)])
    for t in np.linspace(0, 1, 13)[:-1]: m.vara("mand_der", bajo(t), bajo(t+1/12), 12, 11, "piel", mas=5)
    for i, t in enumerate(np.linspace(.02, .90, 9)):
        o = bajo(t); k = (1.35, .75, 1.1, .7, 1.2, .75, 1., .65, .7)[i]; m.gancho("mand_der", o+[0, 3, 0], uno(np.array([o[0]*.003, 1, -.2])), uno(np.array([-o[0]*.5, 0, -(o[2]+90)*.3]))*.7+[0, 0, .2], 34*k, 14*k**.5, "diente", 4, .8); m.pon("mand_der", o+[0, 4, 0], (15*k**.5, 9, 15*k**.5), giro(0, 25*i, 0), "encia")
    for i, t in enumerate(np.linspace(.08, .85, 9)): o = bajo(t)*[.80, 1, .94]+[0, 1, -4]; m.gancho("mand_der_det", o, (0, 1, .1), (-.3, 0, .5), az(13, 19), 7, "diente", 3, .8)
    m.gancho("mand_der", (17, -40, -182), (.1, -.35, -.95), (0, .9, -.1), 40, 19, "espina", 4, .9, "espina:punta")                                  # espolones del menton

    m.pon("mandibula", (0, -34, -30), (112, 8, 66), giro(9, 0, 0), "encia", quita=("down",), par=False); m.pon("mandibula", (0, -36, -76), (64, 6, 48), giro(5, 0, 0), "encia", par=False)          # suelo de la boca y la piel entre las dos palas
    for i, (z, y, w) in enumerate(((-74, -46, 54), (-46, -54, 74), (-16, -60, 88), (14, -62, 84))): m.pon("mandibula" if i < 3 else "cuello", (0, y, z), (w, 10, 38), giro(10-3*i, 0, 0), "vientre", quita=("up",), par=False); m.pon("mandibula" if i < 3 else "cuello", (w*.62, y+7, z), (w*.38, 9, 36), giro(10-3*i, 0, 30), "vientre", quita=("up",), par=True)

    # ---------- Mejilla: guarda la bisagra ----------
    for k, (y, z, w, l) in enumerate(((16, -34, 44, 52), (-8, -30, 46, 50), (-30, -20, 38, 42))): m.pon("mejilla_der", (84-k*1.5, y, z), (9, w*.66, l), giro(0, 7, 8-9*k), "coraza", quita=("west",)); m.pon("mejilla_der", (89-k*1.5, y+1, z+4), (6, w*.36, l*.62), giro(0, 7, 8-9*k), "roca", quita=("west",))
    m.cristal("mejilla_der", (90, 20, -18), (1, .5, .3), 9); m.cristal("mejilla_izq", (-88, -20, -24), (-1, .1, .2), 8, 3)

    # ---------- Gola: el collar de escudos que protege el cuello ----------
    for i, (a, w, l) in enumerate(((0, 52, 78), (36, 50, 74), (70, 50, 72), (106, 48, 62), (142, 46, 54))):
        h = "gola%d%s" % (i, "_der" if a else ""); nn = cp(a, 1); o = cp(a, 76, 70, 18); F = marco(Z, nn) @ giro(-21, 0, 0); par = None if a else False
        m.pon(h, o, (w, 11, l), F, "umbra:cicatriz" if i == 2 else "umbra", par=par); m.pon(h, o+nn*8+Z*6, (w*.6, 8, l*.72), F, "umbra", quita=("down",), par=par); m.pon(h, o-nn*3-Z*l*.42, (w*1.05, 9, 18), F, "roca", par=par)
        for q in (-1, 0, 1): m.gancho(h, o+F @ [q*w*.33, 2, l*.46], F @ np.array([q*.18, .1, 1]), (0, 0, .2), (26 if q == 0 else 16)*(1.2-.1*i), 12 if q == 0 else 9, "espina", 3, .7, "espina:punta", par=par)
    m.cristal("gola0", (6, 92, 24), (0, 1, .3), 11, 5); m.cristal("gola1_izq", (-50, 76, 20), (-.5, .8, .3), 10); m.cristal("craneo", (30, 76, -28), (.3, 1, 0), 9); m.cristal("craneo", (-40, 58, -128), (-.4, 1, -.1), 8, 3)
    for j in range(12): a = j*30+15; m.pon("cuello", cp(a, 58, 55, 14), (32, 7, 72), marco(Z, cp(a, 1)), "escama", quita=("down",), par=False)   # funda del cuello

    # ---------- Sensores: palpos articulados que notan temblar el suelo ----------
    for i, (p, d, l, w) in enumerate((((60, 8, -158), (.75, .25, -.62), 92, 11), ((84, 2, -112), (.95, -.1, -.2), 74, 9), ((50, -40, -160), (.55, -.45, -.7), 70, 9), ((74, -44, -104), (.8, -.6, -.1), 54, 8))):
        pad = "craneo" if i < 2 else "mand_der"; p = np.array(p, float); d = uno(d)
        for j in range(4):
            h = "sensor%d%s_der" % (i+1, "abcd"[j]); m.hueso(h, pad, p); q = p+d*l/4; g = w*(1-.21*j)
            m.vara(h, p, q, g, g*.8, "piel", mas=2); m.pon(h, p+d*l*.06, (g*1.35, g*1.15, l*.07), marco(d), "roca")
            if j == 3: m.pon(h, q, (g*1.5, g*1.3, g*1.9), marco(d), "piel"); m.hueso("sensor%dpunta_der_luz" % (i+1), h, q); m.pon("sensor%dpunta_der_luz" % (i+1), q+d*g*.7, (g*1.0, g*.9, g*1.1), marco(d), "luz")
            pad, p = h, q; d = uno(d+[.02, -.10 if i < 2 else .12, .16])
    for i, t in enumerate(np.linspace(.10, .88, 9)): o = labio(t)+[0, 9, 0]; s = uno(np.array([o[0]*.02, .1, -.4 if t < .5 else -.1])); m.gancho("craneo_det", o+s*4, s, (0, -.9, 0), az(13, 20), 5, "piel", 3, .9, par=True)     # palpos cortos del labio
    for z, x, y in ((-146, 66, 10), (-60, 81, 8), (-44, 79, 10)): m.pon("nodos_luz", (x+4, y, z), (2, 3, 3), giro(0, 0, 10), "luz", quita=("west",), par=True)

    # Huesos sin cubos: la ondulacion del cuerpo, que el juego reparte por los anillos
    m.hueso("cuerpo", "raiz", (0, 0, 0))
    for i in range(12): m.hueso("onda%d" % (i+1), "cuerpo", (0, 0, 40+i*160))
    m.hueso("coraza", "cuerpo", (0, 0, 0)); return m

def todo():
    G = dict(cuello=anillo(21, 60, .96, puas=(.55, .38, .26), lado=.55, cic=False),
             torso=anillo(22, puas=(1.12, .72, .52), lado=1.05), torso_viejo=anillo(23, puas=(.95, .62, .40), lado=.95, cristales=3, rotas=.34, cic=True),
             cola=anillo(24, 42, 1., placas=((0, 40), (40, 40), (80, 38), (118, 36)), puas=(.72, .46, .32), lado=.72), punta=punta(), cabeza=cabeza())
    return G
