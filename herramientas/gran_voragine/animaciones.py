"""Las animaciones de la Gran Voragine. Mueven la cabeza y doce huesos sin cubos ('onda1'..'onda12') que el juego reparte por los 200 y pico bloques de
cuerpo: asi cabeza, anillos y cola llevan siempre el mismo reloj. Posicion = desvio del eje, giro Z = alabeo, escala = hinchazon; 'coraza' ahueca las placas."""
import importlib.util, os
import numpy as np
_s = importlib.util.spec_from_file_location("anim_base", os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "dragon_sombrio", "animaciones.py")); _b = importlib.util.module_from_spec(_s); _s.loader.exec_module(_b)
Pose, Anim, tramo, onda, suave = _b.Pose, _b.Anim, _b.tramo, _b.onda, _b.suave
PI, S = np.pi, np.sin

def boca(p, a, lados=None, fauces=0.):
    """a: 0 cerrada, 1 abierta del todo. Sube el craneo, baja la mandibula y sus dos palas se separan."""
    l = a if lados is None else lados; p.g("craneo", 17*a); p.g("mandibula", -50*a); p.g("mand_der", -3*l, -25*l, 5*l); p.g("mejilla_der", -7*a, 9*a)
    for i in range(3): k = 1+fauces*(.13-.03*i); p.e("fauce%d" % (i+1), k, k, 1)
    return p
def sensores(p, t, k=1., alza=0., junta=0.):
    """Cada palpo lleva su compas; 'junta' los echa hacia atras."""
    for i, (v, f) in enumerate(((1, 0.), (2, .3), (1, .55), (2, .8))):
        q = -1 if i > 1 else 1
        for j, h in enumerate("abcd"): p.g("sensor%d%s_der" % (i+1, h), k*(4+2.5*j)*onda(t*v, f+.13*j)+alza*q*(6 if j else 10), -junta*(34 if j == 0 else 9)+k*(3+2*j)*onda(t*v, f+.3+.13*j), 0)
    return p
def gola(p, a):
    """Abre o cierra el collar de escudos."""
    p.g("gola0", -a); p.g("gola1_der", -a*.8, a*.6); p.g("gola2_der", -a*.35, a*.95); p.g("gola3_der", a*.3, a*.95); p.g("gola4_der", a*.85, a*.6); return p
def cuerpo(p, t, x=0., y=0., hincha=0., alabeo=0., v=1, f=.17, placas=0., rampa=None):
    for i in range(12):
        k = 1 if rampa is None else rampa(i/11.); h = 1+hincha*max(0, onda(t*v, f*i))**2*k; p.p("onda%d" % (i+1), x*onda(t*v, f*i)*k, y*onda(t*v, f*i+.25)*k); p.g("onda%d" % (i+1), 0, 0, alabeo*onda(t*v, f*i+.1)*k); p.e("onda%d" % (i+1), h, h, 1)
    p.g("coraza", placas); return p

def reposo(t): p = Pose(); r = onda(t); boca(p, .03+.02*r); gola(p, -3+2*r); sensores(p, t, .35, 0, .9); return cuerpo(p, t, 0, 0, .05, 0, 1, .06, 1.2+1.2*r)
def avance(t): p = Pose(); boca(p, .05+.03*onda(t*2)); gola(p, -7+1.5*onda(t*2)); sensores(p, t, .5, 0, 1.15); p.g("craneo", 2*onda(t*2), 3.5*onda(t)); p.g("cuello", 0, 0, 3*onda(t, .2)); return cuerpo(p, t, 3, 3, .07, 3, 2, .19, .5)
def excava(t): p = avance(t); boca(p, .34+.10*onda(t*2), .8, .5*onda(t*2)); p.g("craneo", 0, 0, 7*onda(t)); return p
def giro(l):
    def f(t): p = avance(t); p.g("craneo", 0, 17*l, -7*l); p.g("cuello", 0, 8*l, -4*l); p.g("gola2_der", 0, -l*6, solo=True); p.g("gola2_izq", 0, -l*6, solo=True); return p
    return f
def descenso(t): p = avance(t); p.g("craneo", -13); p.g("cuello", -6); gola(p, -5); return p
def ascenso(t): p = excava(t); p.g("craneo", 12); p.g("cuello", 7); gola(p, 7); return p
def escucha(t):
    p = Pose(); k = tramo(t, (0, 0), (.12, 1), (.88, 1), (1, 0)); boca(p, .06); sensores(p, t*3, .9*k+.35*(1-k), k*1.1, .9-1.1*k); gola(p, 5*k); g = tramo(t, (0, 0), (.2, 10), (.45, 10), (.62, -11), (.86, -9), (1, 0)); p.g("craneo", 3*k, g, g*.5); return cuerpo(p, t, 0, 0, .03, 0, 1, .06, 2*k)
def acecho(t): p = Pose(); boca(p, .10+.05*onda(t)); gola(p, -4); sensores(p, t, .8, .5, .1); p.g("craneo", 2*onda(t, .2), 7*onda(t)); return cuerpo(p, t, 2, 1.5, .05, 2, 1, .15, .6)
def emerge_lenta(t):
    p = Pose(); a = tramo(t, (0, .05), (.35, .10), (.62, .42), (.78, .50), (1, .16)); boca(p, a, None, a); gola(p, tramo(t, (0, -7), (.4, -4), (.65, 16), (1, 5))); sensores(p, t*2, .5, tramo(t, (.3, 0), (.7, 1.1), (1, .4)), tramo(t, (0, 1.1), (.45, .9), (.72, -.2), (1, .1)))
    w = S(PI*np.clip(t, 0, 1)); p.g("craneo", 0, 5*w*onda(t*3), 7*w*onda(t*2)); p.g("cuello", 0, 0, 5*w*onda(t*2, .1)); return cuerpo(p, t, 3*w, 3*w, .10*w, 5*w, 4, .17, 5*w)
def emerge_rapida(t):
    p = Pose(); a = tramo(t, (0, .25), (.16, 1.0), (.60, 1.05), (.80, .35), (1, .15)); boca(p, a, None, a); gola(p, tramo(t, (0, -6), (.16, 22), (.6, 17), (1, 4))); sensores(p, t*2, .6, tramo(t, (0, 0), (.3, 1.4), (1, .3)), tramo(t, (0, 1.2), (.3, .7), (1, .1)))
    k = np.exp(-t*3.2); p.g("craneo", 0, 0, 16*k*onda(t*4)); p.g("cuello", 0, 0, 12*k*onda(t*4, .08)); return cuerpo(p, t, 5*k, 5*k, .14, 12*k, 5, .15, 8*k)
def erguida(t): p = Pose(); r = onda(t); boca(p, .14+.05*r, None, .2*r); gola(p, 4+3*r); sensores(p, t*2, 1., .5+.3*r, -.1); p.g("craneo", 3*onda(t, .2), 9*onda(t, .1), 4*onda(t)); return cuerpo(p, t, 5, 3, .05, 3, 1, .11, 2+1.5*r)
def mandibula(t): p = Pose(); a = tramo(t, (0, .1), (.30, .95), (.72, 1.0), (1, .12)); boca(p, a, None, a*(.7+.5*abs(onda(t*4)))); gola(p, 14*a); sensores(p, t*3, .7, a, .3*a); return cuerpo(p, t, 0, 0, .06*a, 0, 3, .1, 3*a)
def mordisco(t):
    p = Pose(); a = tramo(t, (0, .15), (.34, 1.08), (.50, 1.05), (.60, 0.), (.76, 0.), (1, .12)); boca(p, a, None, a); gola(p, tramo(t, (0, 3), (.34, 20), (.6, -9), (1, 3))); sensores(p, t*2, .5, .8*a, .8*a+.5*S(PI*t)); k = np.clip((t-.58)/.12, 0, 1)*np.exp(-max(0, t-.58)*9)
    p.g("craneo", -9*k, 0, 9*k*onda(t*14)); p.g("cuello", -6*k); return cuerpo(p, t, 4*k, 3*k, .12*a, 0, 3, .12, 6*a)
def rugido(t):
    p = Pose(); a = tramo(t, (0, .1), (.10, .0), (.24, 1.1), (.76, 1.05), (1, .1)); v = onda(t*26)*a; boca(p, a+.02*v, None, a*(1+.3*v)); gola(p, tramo(t, (0, 2), (.10, -6), (.26, 26), (.76, 22), (1, 3))+1.5*v); sensores(p, t*6, .8*a+.3, a, .5*a); p.g("craneo", tramo(t, (0, 0), (.10, -12), (.26, 9), (.76, 7), (1, 0)), 8*a*onda(t*2), 1.2*v); p.g("cuello", 5*a); return cuerpo(p, t, 2*a, 2*a, .11*a, 2*a, 6, .14, 9*a)
def sacudida(t): p = Pose(); k = S(PI*np.clip(t, 0, 1))**.7; boca(p, .15+.2*k); gola(p, 12*k+5*k*onda(t*9)); sensores(p, t*5, 1.3*k+.3, 0, .6*k); p.g("craneo", 0, 7*k*onda(t*5), 20*k*onda(t*6)); p.g("cuello", 0, 0, 14*k*onda(t*6, .07)); return cuerpo(p, t, 11*k, 5*k, .04, 17*k, 6, .13, 12*k)
def superficie(t): p = Pose(); r = onda(t*2); boca(p, .16+.06*r, None, .3*r); gola(p, 2+2*r); sensores(p, t, .9, .4, .25); p.g("craneo", 4*onda(t*2, .1), 9*onda(t), 5*onda(t, .2)); p.g("cuello", 0, 4*onda(t, .1)); return cuerpo(p, t, 10, 6, .09, 6, 2, .17, 2.5+1.5*r)
def ondulacion(t): return cuerpo(Pose(), t, 9, 7, .10, 7, 1, .17, 3)
def barrido(t):
    p = Pose(); k = tramo(t, (0, 0), (.22, 1), (.75, 1), (1, 0)); boca(p, .15+.35*k); gola(p, 10*k); sensores(p, t*3, .7, .2, .9*k); g = tramo(t, (0, 0), (.22, -16), (.45, 18), (.75, 14), (1, 0)); p.g("craneo", 0, g, g*.7); p.g("cuello", 0, g*.5, g*.6); return cuerpo(p, t, 6*k, 4*k, .08*k, 15*k, 3, .09, 9*k)
def hundimiento(t): p = Pose(); a = tramo(t, (0, .2), (.25, .70), (.7, .55), (1, .08)); boca(p, a, None, a*.5); gola(p, tramo(t, (0, 4), (.3, 9), (.75, -9), (1, -7))); sensores(p, t*2, .4, 0, tramo(t, (0, .1), (.5, 1.2), (1, 1.2))); w = S(PI*t); p.g("craneo", -8*w, 0, 11*w*onda(t*3)); p.g("cuello", -5*w, 0, 7*w*onda(t*3, .1)); return cuerpo(p, t, 3*w, 3*w, .12, 7*w, 5, .17, 3*w)
def herida(t): p = Pose(); k = np.exp(-t*4)*np.clip(t*14, 0, 1); boca(p, .12+.55*k); gola(p, 14*k); sensores(p, t*2, .6, 0, 1.0*k); p.g("craneo", 8*k, -14*k, 12*k*onda(t*4)); return cuerpo(p, t, 7*k, 4*k, 0, 9*k, 3, .12, 8*k)
def muerte(t):
    p = Pose(); a = tramo(t, (0, .2), (.08, 1.1), (.34, 1.0), (.52, .45), (.62, .70), (.80, .52), (1, .50)); k = tramo(t, (0, 1), (.45, 1), (.62, 0)); boca(p, a, None, a); gola(p, tramo(t, (0, 4), (.1, 24), (.4, 16), (.7, -6), (1, -8))); sensores(p, t*6, .9*k+.02, k, tramo(t, (0, 0), (.6, .2), (1, .9)))
    p.g("craneo", tramo(t, (0, 0), (.1, 14), (.4, 8), (.66, -16), (1, -19)), 12*k*onda(t*4), tramo(t, (.4, 0), (.7, 13), (1, 15))+9*k*onda(t*7)); return cuerpo(p, t, 8*k, 6*k, .03, 14*k, 7, .13, 10*k)

def todas():
    A = Anim; return [A("reposo", 9, True, reposo, "Reposo subterraneo: respira muy despacio"), A("avance", 3.2, True, avance, "Avance subterraneo"), A("excava", 2.4, True, excava, "Avanza royendo la tierra"), A("giro_izquierda", 3.2, True, giro(1), "Giro"), A("giro_derecha", 3.2, True, giro(-1), "Giro"),
        A("descenso", 3.2, True, descenso, "Baja"), A("ascenso", 2.4, True, ascenso, "Sube"), A("escucha", 5, True, escucha, "Abre los sensores y busca la vibracion"), A("acecho", 4, True, acecho, "Quieta bajo la presa"), A("emerge_lenta", 9, "fija", emerge_lenta, "Sale despacio"), A("emerge_rapida", 3.2, "fija", emerge_rapida, "Rompe el suelo"),
        A("erguida", 6, True, erguida, "Alzada sobre la arena"), A("abre_mandibula", 2.4, False, mandibula, "Ensenia las fauces"), A("mordisco", 1.5, False, mordisco, "Mordisco", 45), A("rugido", 4.6, False, rugido, "Rugido", 150), A("sacudida", 3, False, sacudida, "Sacude la coraza", 90), A("superficie", 3.6, True, superficie, "Repta por encima"), A("ondulacion", 4, True, ondulacion, "Solo el cuerpo"),
        A("barrido", 3.4, False, barrido, "Barre con el cuerpo", 80), A("hundimiento", 4.5, "fija", hundimiento, "Se entierra"), A("herida", .9, False, herida, "Le duele", 24), A("muerte", 9, "fija", muerte, "Se desploma", 200)]
