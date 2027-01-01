"""El huevo: casquillos facetados, escamas que se solapan, vetas de luz y grietas que van apareciendo."""
import numpy as np
from cubos import Modelo, giro, marco, uno
import montaje, animaciones as A
def huevo():
    m = Modelo(); r = np.random.default_rng(3); m.hueso("raiz", None, (0, 0, 0)); m.hueso("huevo", "raiz", (0, 0, 0)); m.hueso("tapa", "huevo", (0, 9.5, 0))
    for h in ("vetas_luz", "grieta1_luz", "grieta2_luz", "grieta3_luz"): m.hueso(h, "huevo", (0, 8, 0))
    m.hueso("grieta4_luz", "tapa", (0, 9.5, 0)); R = lambda y: 6.3*np.sqrt(max(0, 1-((y-6.6)/(6.7 if y < 6.6 else 9.3))**2))                 # perfil
    for y in np.arange(.4, 15.4, 1.5):
        w = R(y+.75)*2
        if w < 1: continue
        h = "tapa" if y > 9 else "huevo"
        for g in (0, 45): m.pon(h, (0, y+.75, 0), (w*.90, 1.6, w*.90), giro(0, g, 0), "cascara", par=False)
    for w, y, t in ((4.6, 15.4, 1.3), (2.4, 16.1, .9)): m.pon("tapa", (0, y, 0), (w, t, w), giro(0, 20, 0), "cascara", par=False)
    for j, y in enumerate((2.2, 4.8, 7.4, 10.4, 12.8)):
        n = (8, 9, 9, 8, 6)[j]
        for i in range(n):
            a = 2*np.pi*(i+.5*(j % 2))/n+r.uniform(-.06, .06); q = R(y); nn = uno(np.array([np.sin(a), (.55 if y > 7 else -.12)*(y-6)/5, np.cos(a)])); o = np.array([np.sin(a)*q, y, np.cos(a)*q]); t = r.uniform(.8, 1.15)
            m.pon("tapa" if y > 9 else "huevo", o+nn*.1, (2*np.pi*q/n*.96, 3.4*t, 1.0), marco(nn, (0, 1, 0)) @ giro(12, 0, r.uniform(-6, 6)), "placa" if r.random() < .7 else "carbon", quita=("north",), par=False)
    for i in range(7):
        a = 2*np.pi*i/7+.3; y = r.uniform(3, 11); q = R(y); nn = np.array([np.sin(a), .1, np.cos(a)]); m.pon("vetas_luz", (np.sin(a)*(q+.15), y, np.cos(a)*(q+.15)), (.5, r.uniform(1.6, 3), .9), marco(nn) @ giro(0, 0, r.uniform(-35, 35)), "luz", par=False)
    def grieta(h, a, y, pasos, dy):
        x = a; yy = y; ant = np.array([np.sin(x)*(R(yy)+.72), yy, np.cos(x)*(R(yy)+.72)])
        for k in range(pasos): x += r.uniform(.12, .30)*(1 if k % 2 else -1)*1.1+.05; yy += dy*r.uniform(.8, 1.2); s = np.array([np.sin(x)*(R(yy)+.72), yy, np.cos(x)*(R(yy)+.72)]); m.vara(h, ant, s, .55, .8, "luz", arriba=uno((ant+s)*[1, 0, 1]), mas=.3, par=False); ant = s
    grieta("grieta1_luz", .4, 8.8, 3, -1.3); grieta("grieta1_luz", 2.6, 8.9, 2, -1.2); grieta("grieta2_luz", 4.3, 8.9, 4, -1.4); grieta("grieta2_luz", 1.5, 8.8, 3, -1.3); grieta("grieta3_luz", 5.4, 8.9, 4, -1.5); grieta("grieta3_luz", 3.4, 8.8, 4, -1.4); grieta("grieta4_luz", .5, 9.6, 3, 1.2); grieta("grieta4_luz", 3.2, 9.6, 3, 1.2)
    return m
P, S = A.Pose, np.sin
def reposo(t): return P().e("vetas_luz", 1+.02*A.onda(t), 1, 1+.02*A.onda(t))
def incubando(t):
    l = max(0, 1-abs(t-.12)/.08)+.6*max(0, 1-abs(t-.30)/.08); return P().e("huevo", 1+.022*l, 1+.014*l, 1+.022*l).e("vetas_luz", 1+.06*l, 1, 1+.06*l)
def inquieto(t): k = np.clip(S(np.pi*np.clip((t-.55)/.3, 0, 1)), 0, 1); p = incubando(t*2 % 1); return p.g("huevo", 0, 0, 6*k*S(t*70)).g("huevo", 3*k*S(t*53))
def eclosion(t):
    p = P(); k = np.clip(t/.72, 0, 1); p.g("huevo", 5*k*S(t*95)*(t < .78), 0, (4+8*k)*S(t*78)*(t < .78)*(.35+.65*(S(t*26) > 0))); b = np.clip((t-.78)/.22, 0, 1)
    p.p("tapa", 0, 26*b-34*b*b, 15*b); p.g("tapa", 250*b, 30*b, 0); e = 1-.25*max(0, b-.5)*2; p.e("huevo", 1+.12*b, e, 1+.12*b); return p
def saca(base):
    import exportar; A.E = dict(A.forma.ADULTO); m = huevo(); tex, _ = montaje.hornea(m, 128); N = A.Anim
    exportar.saca(base, m, "huevo_sombrio", tex, [N("reposo", 4, True, reposo, ""), N("incubando", 2.2, True, incubando, "", 30), N("inquieto", 3, True, inquieto, "", 80), N("eclosion", 5, "fija", eclosion, "", 140)], "textures/entity/dragon_sombrio/huevo.png"); return m, tex
