"""Las animaciones, escritas como claves por hueso.  Giros en grados: X+ levanta la punta, Y+ gira a la izquierda, Z+ inclina a la derecha del animal
(ejes de Blockbench con el modelo mirando a -Z).  Posiciones en pixeles (16 = un bloque)."""
import numpy as np
from forma import ESPINA
LOMO = [n for n, _ in ESPINA]
LADOS = (("I", 1), ("D", -1))
# El modelo mira a -Z: su izquierda es -X.  Un hueso de la cola apunta a +Z.

class Anim:
    def __init__(s, nombre, dura, bucle, nota): s.nombre, s.dura, s.bucle, s.nota, s.h = nombre, dura, bucle, nota, {}
    def clave(s, hueso, canal, t, v): s.h.setdefault(hueso, {}).setdefault(canal, {})[round(float(t), 4)] = [round(float(x), 3)+0. for x in v]
    def claves(s, hueso, canal, *tv):
        for t, v in tv: s.clave(hueso, canal, t, v)
    def onda(s, hueso, eje, amp, fase, ciclos=1, base=0., canal="rotation", otros=(0, 0, 0), n=8):
        """Un seno completo con n claves por ciclo."""
        N = n*ciclos
        for i in range(N+1):
            v = list(otros); v[eje] += base+amp*np.sin(2*np.pi*(ciclos*i/N-fase)); s.clave(hueso, canal, s.dura*i/N, v)
    def suma(s, hueso, eje, *ondas, base=0., n=16):
        for i in range(n+1):
            v = [0, 0, 0]; v[eje] = base+sum(a*np.sin(2*np.pi*(c*i/n-f)) for a, c, f in ondas); s.clave(hueso, "rotation", s.dura*i/n, v)

# Cuanto se dobla cada articulacion: la ola nace en el torso y crece hacia la cola
PERFIL = np.array([1.6, 3.0, 4.4, 5.6, 6.6, 7.4, 8.0, 12.0])
FASE = np.array([.10, .20, .31, .42, .53, .63, .73, .86])

def nado(nombre, dura, fuerza, nota, aleta=(8, 10), pegada=0., cabeza=1., ciclos=1, sube=0., vela=1.):
    """Una brazada: olas laterales de la espalda, contrapeso de la cabeza y remada lenta de las aletas."""
    a = Anim(nombre, dura, True, nota); n = 16*ciclos; T = np.arange(n+1)/n
    s = lambda amp, f: amp*np.sin(2*np.pi*(T*ciclos-f))
    for k, b in enumerate(LOMO):
        y = s(PERFIL[k]*fuerza, FASE[k]); x = s(PERFIL[k]*.10*fuerza, FASE[k]*.5+.25); z = s(PERFIL[k]*.22*fuerza, FASE[k]+.12)
        for t, v in zip(T, zip(x, y, z)): a.clave(b, "rotation", t*dura, v)
    for t, y, z in zip(T, s(1.5*fuerza, .02), s(1.3*fuerza, .22)): a.clave("pecho", "rotation", t*dura, (0, y, z))
    for t, x, y in zip(T, s(3.2*fuerza, .58), s(1.6*fuerza, .30)): a.clave("pecho", "position", t*dura, (x, y+sube, 0))
    for t, y in zip(T, s(-2.2*fuerza*cabeza, .06)): a.clave("cuello", "rotation", t*dura, (0, y, 0))
    for t, y, x in zip(T, s(-1.9*fuerza*cabeza, .13), s(.9*fuerza, .4)): a.clave("cabeza", "rotation", t*dura, (x, y, 0))
    bate, gira = aleta
    for l, sg in LADOS:
        d = 0 if l == "I" else .08                                         # las dos aletas no van clavadas
        for t, z, x, yy in zip(T, s(bate, .15+d), s(gira, .40+d), s(bate*.35, .25+d)): a.clave("aleta"+l, "rotation", t*dura, (x, sg*(pegada+yy), sg*(z+pegada*.35)))
        for t, z in zip(T, s(bate*.85, .29+d)): a.clave("aleta2"+l, "rotation", t*dura, (0, sg*pegada*.5, sg*z))
        for t, z in zip(T, s(bate*1.05, .43+d)): a.clave("aleta3"+l, "rotation", t*dura, (0, sg*pegada*.35, sg*z))
        for t, z in zip(T, s(6*fuerza+2, .35+d)): a.clave("pelvica"+l, "rotation", t*dura, (0, sg*pegada*.5, sg*z))
    for t, z in zip(T, s(3*fuerza*vela, .30)): a.clave("dorsal", "rotation", t*dura, (-pegada*.10, 0, z))
    for t, z in zip(T, s(4*fuerza*vela, .48)): a.clave("dorsal2", "rotation", t*dura, (-pegada*.10, 0, z))
    return a

def accion(nombre, dura, nota, bucle=False): return Anim(nombre, dura, bucle, nota)

def todas():
    A = []
    # ---------- Natacion y estados de calma (capa de nado) ----------
    A += [nado("reposo", 7.0, .30, "Suspendido en el agua: la cola apenas corrige y las aletas mantienen el sitio", (9, 12)),
          nado("descanso", 9.0, .13, "Duerme cerca del fondo, casi inmovil", (3.5, 4), sube=-3), nado("nado_lento", 5.2, .68, "Crucero sin prisa", (9, 8), pegada=6), nado("nado_normal", 3.6, 1.0, "Natacion sostenida", (8, 7), pegada=12),
          nado("nado_rapido", 2.0, 1.42, "Persecucion: la cola manda y las aletas van pegadas al cuerpo", (5, 3), pegada=34, cabeza=1.1), nado("acecho", 6.4, .42, "Se acerca sin mover el agua, con la cabeza baja", (4, 4), pegada=18, cabeza=.5)]
    p = nado("patrulla", 10.4, .78, "Ronda por su zona: dos brazadas y una mirada a cada lado", (9, 9), pegada=6, ciclos=2)
    for i in range(33):
        t = i/32; m = 9*np.sin(2*np.pi*t)*np.sin(np.pi*t)**2 if t < .5 else -9*np.sin(2*np.pi*(t-.5))*np.sin(np.pi*t)**2
        v = p.h["cabeza"]["rotation"][round(p.dura*t, 4)]; p.clave("cabeza", "rotation", p.dura*t, (v[0], v[1]+m, v[2]))
    A.append(p)
    v = nado("investigacion", 7.0, .50, "Ladea la cabeza y tantea lo que ha notado", (11, 12))
    for i in range(17):
        t = i/16; q = v.h["cabeza"]["rotation"][round(v.dura*t, 4)]; v.clave("cabeza", "rotation", v.dura*t, (q[0]-5+4*np.sin(4*np.pi*t), q[1]+13*np.sin(2*np.pi*t), q[2]+9*np.sin(2*np.pi*(t-.12))))
        q = v.h["cuello"]["rotation"][round(v.dura*t, 4)]; v.clave("cuello", "rotation", v.dura*t, (q[0]-3, q[1]+8*np.sin(2*np.pi*(t-.06)), 0))
    A.append(v)
    ac = nado("aceleracion", 1.5, 1.75, "Un coletazo amplio para arrancar", (3, 2), pegada=30); ac.bucle = False
    for i in range(17):
        t = i/16; k = np.sin(np.pi*min(1, t*1.25)) if t < .8 else 0; q = ac.h["pecho"]["position"][round(1.5*t, 4)]; ac.clave("pecho", "position", 1.5*t, (q[0], q[1], 9*k*(1-2*t)))
    A.append(ac)
    de = nado("deceleracion", 2.2, .55, "Abre las aletas como frenos y deja de empujar", (4, 4)); de.bucle = False
    for l, sg in LADOS:
        for i in range(17):
            t = i/16; k = np.sin(np.pi*t)**.7; q = de.h["aleta"+l]["rotation"][round(2.2*t, 4)]; de.clave("aleta"+l, "rotation", 2.2*t, (q[0]-38*k, q[1]-sg*14*k, q[2]-sg*10*k))
            q = de.h["pelvica"+l]["rotation"][round(2.2*t, 4)]; de.clave("pelvica"+l, "rotation", 2.2*t, (-26*k, q[1], q[2]))
    A.append(de)
    # ---------- Giros (capa _g: balanceo del cuerpo y timon de las aletas) ----------
    for nom, s, nota in (("giro_izquierda", 1, "Se tumba hacia la izquierda; la aleta de dentro frena y la de fuera empuja"), ("giro_derecha", -1, "Lo mismo hacia la derecha")):
        a = Anim(nom, 2.4, True, nota)
        for t, k in ((0, 1), (.6, 1.06), (1.2, 1), (1.8, .95), (2.4, 1)):
            a.clave("raiz_g", "rotation", t, (0, 0, 13*s*k)); dentro, fuera = ("I", "D") if s > 0 else ("D", "I"); q = {"I": 1, "D": -1}
            a.clave("aleta%s_g" % dentro, "rotation", t, (-24*k, -q[dentro]*16*k, q[dentro]*14*k)); a.clave("aleta%s_g" % fuera, "rotation", t, (14*k, q[fuera]*10*k, -q[fuera]*16*k))
        A.append(a)
    for nom, s, nota in (("giro_ascenso", 1, "Inclina las aletas para subir"), ("giro_descenso", -1, "Inclina las aletas para bajar")):
        a = Anim(nom, 2.4, True, nota)
        for t, k in ((0, 1), (.6, 1.08), (1.2, 1), (1.8, .94), (2.4, 1)):
            for l, sg in LADOS: a.clave("aleta%s_g" % l, "rotation", t, (24*s*k, 0, -sg*8*s*k))
        A.append(a)
    # ---------- Cabeza, mandibula y branquias ----------
    a = Anim("movimiento_cabeza", 8.0, True, "Gestos pequenos de la cabeza mientras nada"); a.claves("cabeza_a", "rotation", (0, (0, 0, 0)), (1.3, (1.5, 3.5, 1.5)), (2.6, (-1, 1, 0)), (4.1, (-2, -4, -2)), (5.4, (1.5, -2.5, 0)), (6.8, (1, 1.5, 1)), (8, (0, 0, 0))); A.append(a)
    a = Anim("movimiento_mandibula", 5.0, True, "Bombea agua por la boca al respirar"); a.claves("mandibula", "rotation", (0, (-1, 0, 0)), (1.0, (-3, 0, 0)), (1.9, (-6.5, 0, 0)), (2.7, (-5.5, 0, 0)), (3.7, (-1.5, 0, 0)), (5, (-1, 0, 0))); A.append(a)
    a = Anim("movimiento_branquias", 5.0, True, "Las cuatro tapas se abren de delante a atras despues de cada bocanada")
    for k in range(4):
        for l, sg in LADOS: a.claves("branquia%d%s" % (k+1, l), "rotation", (0, (0, sg*.5, 0)), (1.7+k*.16, (0, sg*1, 0)), (2.9+k*.18, (0, sg*(15-k), 0)), (3.5+k*.18, (0, sg*9, 0)), (4.3+k*.14, (0, sg*1.5, 0)), (5, (0, sg*.5, 0)))
    A.append(a)
    # ---------- Acciones (capa _a, se suman a la natacion) ----------
    def espalda(a, t, ys, xs=None):
        for b, y, x in zip(LOMO, ys, xs or [0]*8): a.clave(b+"_a", "rotation", t, (x, y, 0))
    CERO = [0]*8; Z3 = (0, 0, 0)
    a = accion("alerta", 2.6, "Ha notado algo: se frena, alza la cabeza y abre las branquias")
    a.claves("cabeza_a", "rotation", (0, Z3), (.5, (11, 0, 0)), (1.7, (9, 0, 2)), (2.6, Z3)); a.claves("cuello_a", "rotation", (0, Z3), (.5, (7, 0, 0)), (1.7, (6, 0, 0)), (2.6, Z3)); a.claves("mandibula_a", "rotation", (0, Z3), (.7, (-13, 0, 0)), (1.6, (-9, 0, 0)), (2.3, Z3), (2.6, Z3))
    for l, sg in LADOS: a.claves("aleta%s_a" % l, "rotation", (0, Z3), (.6, (-16, 0, -sg*12)), (1.8, (-12, 0, -sg*9)), (2.6, Z3))
    A.append(a)
    a = accion("vocalizacion", 4.0, "Llamada grave: abre la boca y el sonido recorre el cuerpo")
    a.claves("cabeza_a", "rotation", (0, Z3), (.9, (9, 0, 0)), (2.9, (7, 0, 0)), (4, Z3)); a.claves("mandibula_a", "rotation", (0, Z3), (.9, (-24, 0, 0)), (1.6, (-28, 0, 0)), (2.8, (-22, 0, 0)), (3.6, (-2, 0, 0)), (4, Z3)); a.claves("cuello_a", "rotation", (0, Z3), (1, (4, 0, 0)), (2.9, (3, 0, 0)), (4, Z3)); A.append(a)
    a = accion("preparacion", 1.2, "Recoge el cuerpo en S y abre las fauces: viene el golpe")
    a.claves("raiz_a", "position", (0, Z3), (.7, (0, 0, 22)), (1.2, (0, 0, 28))); a.claves("cuello_a", "rotation", (0, Z3), (.7, (-6, 10, 0)), (1.2, (-7, 12, 0))); a.claves("cabeza_a", "rotation", (0, Z3), (.7, (10, -9, 0)), (1.2, (13, -11, 0))); a.claves("mandibula_a", "rotation", (0, Z3), (.6, (-10, 0, 0)), (1.2, (-20, 0, 0)))
    espalda(a, 0, CERO); espalda(a, .7, [6, 9, 7, -4, -11, -14, -12, -8]); espalda(a, 1.2, [7, 11, 9, -5, -14, -18, -15, -10])
    for l, sg in LADOS: a.claves("aleta%s_a" % l, "rotation", (0, Z3), (.7, (-20, -sg*12, -sg*12)), (1.2, (-24, -sg*14, -sg*14)))
    A.append(a)
    a = accion("mordisco", 1.4, "Se lanza con la boca abierta del todo, cierra de golpe y sacude la presa")
    a.claves("raiz_a", "position", (0, (0, 0, 10)), (.22, (0, 0, 20)), (.45, (0, 2, -46)), (.60, (0, 0, -50)), (.9, (0, 0, -28)), (1.4, Z3)); a.claves("raiz_a", "rotation", (0, Z3), (.45, (0, 0, 8)), (.8, (0, 0, -6)), (1.4, Z3))
    a.claves("cuello_a", "rotation", (0, Z3), (.25, (10, 0, 0)), (.45, (-4, 0, 0)), (.65, (-7, 9, 0)), (.80, (-4, -11, 0)), (.97, (-2, 7, 0)), (1.4, Z3)); a.claves("cabeza_a", "rotation", (0, Z3), (.28, (24, 0, 0)), (.42, (20, 0, 0)), (.50, (-8, 0, 0)), (.65, (-5, 12, 9)), (.80, (-3, -14, -10)), (.97, (0, 9, 5)), (1.4, Z3))
    a.claves("mandibula_a", "rotation", (0, (-12, 0, 0)), (.28, (-46, 0, 0)), (.42, (-44, 0, 0)), (.50, (3, 0, 0)), (.62, (1, 0, 0)), (1.1, (0, 0, 0)), (1.4, Z3))
    espalda(a, 0, CERO); espalda(a, .22, [-4, -7, -7, 0, 8, 12, 12, 10]); espalda(a, .45, [3, 5, 4, -4, -10, -14, -16, -20]); espalda(a, .75, [-3, -5, -3, 5, 9, 10, 10, 12]); espalda(a, 1.4, CERO)
    for l, sg in LADOS: a.claves("aleta%s_a" % l, "rotation", (0, Z3), (.25, (-18, 0, -sg*16)), (.48, (12, sg*26, sg*14)), (.8, (-8, 0, 0)), (1.4, Z3))
    A.append(a)
    a = accion("embestida", 1.2, "Cuerpo recto, boca cerrada y cabeza baja, con coletazos muy rapidos", True)
    for i in range(13):
        t = i/12; f = lambda am, fa: am*np.sin(2*np.pi*(2*t-fa)); espalda(a, 1.2*t, [f(PERFIL[k]*.75, FASE[k]) for k in range(8)]); a.clave("cabeza_a", "rotation", 1.2*t, (-9, f(-2.5, .1), 0)); a.clave("cuello_a", "rotation", 1.2*t, (4, f(-1.5, 0), 0)); a.clave("mandibula_a", "rotation", 1.2*t, (3, 0, 0))
        for l, sg in LADOS: a.clave("aleta%s_a" % l, "rotation", 1.2*t, (4, sg*24, sg*(16+f(2, .2))))
    A.append(a)
    a = accion("recuperacion", 1.8, "Despues de la embestida: abre las aletas, sacude la cabeza y se recoloca")
    a.claves("cabeza_a", "rotation", (0, (-9, 0, 0)), (.3, (7, 8, 5)), (.65, (3, -9, -6)), (1.0, (2, 5, 3)), (1.8, Z3)); a.claves("mandibula_a", "rotation", (0, Z3), (.4, (-16, 0, 0)), (1.1, (-8, 0, 0)), (1.8, Z3))
    for l, sg in LADOS: a.claves("aleta%s_a" % l, "rotation", (0, (4, sg*24, sg*16)), (.4, (-34, -sg*14, -sg*14)), (1.1, (-20, -sg*6, -sg*6)), (1.8, Z3))
    A.append(a)
    for nom, s in (("barrido_izquierda", 1), ("barrido_derecha", -1)):
        a = accion(nom, 1.7, "Carga la cola hacia un lado y la descarga en arco ("+("de derecha a izquierda" if s > 0 else "de izquierda a derecha")+")")
        C1 = np.array([4, 7, 9, 11, 12, 12, 11, 10])*-s; C2 = np.array([-7, -10, -12, -13, -13, -12, -12, -18])*-s*1.15; C3 = np.array([-5, -8, -11, -14, -16, -17, -18, -26])*-s
        espalda(a, 0, CERO); espalda(a, .45, C1); espalda(a, .60, C1*1.08); espalda(a, .80, list(C1[:3]*-.5)+list(C1[3:]*.9)); espalda(a, .98, C2); espalda(a, 1.12, C3); espalda(a, 1.7, CERO)
        a.claves("raiz_a", "rotation", (0, Z3), (.5, (0, 16*s, 10*s)), (.95, (0, -26*s, -14*s)), (1.15, (0, -22*s, -9*s)), (1.7, Z3)); a.claves("cuello_a", "rotation", (0, Z3), (.5, (0, 8*s, 0)), (.95, (0, 12*s, 0)), (1.7, Z3)); a.claves("cabeza_a", "rotation", (0, Z3), (.5, (2, 9*s, 0)), (.95, (4, 14*s, 0)), (1.7, Z3)); a.claves("mandibula_a", "rotation", (0, Z3), (.5, (-10, 0, 0)), (1.1, (-14, 0, 0)), (1.7, Z3))
        for l, sg in LADOS: a.claves("aleta%s_a" % l, "rotation", (0, Z3), (.5, (-14, -sg*8, -sg*12)), (1.0, (-22, -sg*12, -sg*10)), (1.7, Z3))
        A.append(a)
    a = accion("dano", .7, "Se encoge y suelta un quejido")
    a.claves("cabeza_a", "rotation", (0, Z3), (.12, (10, 9, 6)), (.35, (-4, -4, -2)), (.7, Z3)); a.claves("cuello_a", "rotation", (0, Z3), (.12, (5, 8, 0)), (.7, Z3)); a.claves("mandibula_a", "rotation", (0, Z3), (.12, (-19, 0, 0)), (.4, (-6, 0, 0)), (.7, Z3)); a.claves("raiz_a", "rotation", (0, Z3), (.14, (0, 0, -7)), (.4, (0, 0, 3)), (.7, Z3)); espalda(a, 0, CERO); espalda(a, .16, [-4, -5, -5, -5, -4, -2, 2, 6]); espalda(a, .7, CERO); A.append(a)
    a = accion("muerte", 7.0, "Se retuerce, deja de nadar, rueda panza arriba y se hunde"); a.bucle = "hold_on_last_frame"
    a.claves("raiz_a", "rotation", (0, Z3), (.5, (8, 0, 10)), (1.1, (4, 0, -14)), (2.0, (-4, 0, 24)), (3.4, (-9, 0, 96)), (4.8, (-10, 0, 158)), (6, (-7, 0, 172)), (7, (-6, 0, 170))); a.claves("raiz_a", "position", (0, Z3), (2, (0, -6, 0)), (7, (0, -40, 0)))
    a.claves("cabeza_a", "rotation", (0, Z3), (.4, (18, 12, 0)), (1.0, (-4, -14, 0)), (1.8, (8, 6, 0)), (3.5, (-10, 4, 5)), (7, (-13, 3, 6))); a.claves("cuello_a", "rotation", (0, Z3), (.4, (10, 8, 0)), (1, (-2, -9, 0)), (3, (-8, 2, 0)), (7, (-11, 2, 0))); a.claves("mandibula_a", "rotation", (0, Z3), (.4, (-36, 0, 0)), (1.3, (-22, 0, 0)), (2.0, (-31, 0, 0)), (4, (-17, 0, 0)), (7, (-19, 0, 0)))
    for t, k in ((0, 0), (.4, 1), (.9, -1.1), (1.5, .8), (2.3, -.4), (3.4, .1)): espalda(a, t, [k*q for q in (5, 8, 9, 10, 11, 12, 12, 16)])
    espalda(a, 5.5, [3, 4, 4, 3, 2, 1, -1, -3], [-3, -4, -5, -6, -6, -6, -5, -6]); espalda(a, 7, [3, 4, 4, 3, 2, 1, -1, -3], [-4, -5, -6, -7, -7, -7, -6, -8])
    for l, sg in LADOS: a.claves("aleta%s_a" % l, "rotation", (0, Z3), (.5, (-20, 0, -sg*24)), (1.2, (10, 0, sg*12)), (3, (-6, sg*14, sg*20)), (7, (-4, sg*22, sg*30)))
    A.append(a)
    return A
