"""Sintetiza las voces y los ruidos del Dragon Sombrio, sin grabaciones ajenas.   python3 sonidos.py <carpeta assets/miejercito>"""
import sys, os, subprocess, importlib.util, json
import numpy as np
A = os.path.dirname(os.path.abspath(__file__))
def trae(n, r): s = importlib.util.spec_from_file_location(n, os.path.join(A, "..", r)); m = importlib.util.module_from_spec(s); s.loader.exec_module(m); return m
S, D = trae("bs", "quebrantacumbres/sonidos.py"), trae("ds", "devorador/sonidos.py"); SR, env, banda, bajo, lento, canto = S.SR, S.env, S.banda, S.bajo, S.lento, D.canto
def n_(r, d): return r.normal(0, 1, int(SR*d))
def uno(x): return x/max(np.abs(x).max(), 1e-9)
def junta(*q):
    n = max(len(x)+int(t*SR) for x, t, _ in q); y = np.zeros(n)
    for x, t, g in q: i = int(t*SR); y[i:i+len(x)] += uno(x)*g
    return y
def eco(r, x, dur=1.1, moja=.22, corte=5200):
    """Aire libre: un eco corto y oscuro."""
    n = int(SR*dur); h = bajo(r.normal(0, 1, n)*np.exp(-np.arange(n)/SR*5.5), 1800); h[:int(.03*SR)] = 0; h /= np.sqrt((h**2).sum()); x = bajo(np.r_[x, np.zeros(n)], corte); m = S.fftconvolve(x, h)[:len(x)]; return x*(1-moja)+m*moja*np.abs(x).max()/max(np.abs(m).max(), 1e-9)
def siseo(r, d, e, lo=900, hi=5200, tr=14): x = banda(n_(r, d), lo, hi); return x*env(e, len(x))*(1+.35*lento(r, len(x), tr))
def garganta(r, d, f, a, grano=.9, ron=27):
    """Gruñido de reptil: la voz grave cortada por el ronquido de la garganta, con siseo encima."""
    x = canto(r, d, f, a, (1, .9, .85, .7, .55, .42, .3, .2, .14), .02, .5, .10); n = len(x); t = np.cumsum(ron*(1+.25*lento(r, n, 4)))/SR; p = np.clip(1-((t % 1)*1.5), 0, 1)**1.4; return uno(x*(1-grano+grano*p*1.6))
def fin(x, pico, ap=1.6): return S.remata(x, pico, ap)
def golpe(r, d, f0, f1, k=9, ruido=.5, corte=900):
    n = int(SR*d); t = np.arange(n)/SR; return uno(np.sin(2*np.pi*np.cumsum(f1+(f0-f1)*np.exp(-t*30))/SR)*np.exp(-t*k))+ruido*uno(bajo(n_(r, d), corte)*np.exp(-t*k*1.6))

def respiracion(r):
    d = r.uniform(2.6, 3.1); return fin(junta((siseo(r, d, [(0, 0), (.5, .7), (1.1, .2), (1.35, .1), (1.9, 1), (d, 0)], 180, 1500, 9), 0, 1), (garganta(r, 1.3, [(0, 34), (1.3, 29)], [(0, 0), (.3, .5), (1.3, 0)]), 1.3, .35)), .55, 1.3)
def grunido(r):
    d = r.uniform(1.8, 2.3); b = r.uniform(44, 52); return fin(eco(r, junta((garganta(r, d, [(0, b), (.5, b*1.25), (d, b*.8)], [(0, 0), (.15, .9), (1.1, .8), (d, 0)]), 0, 1), (siseo(r, d, [(0, 0), (.3, .5), (d, 0)], 700, 3600), 0, .22)), .8, .15), .80, 1.8)
def rugido(r):
    d = 3.5; b = r.uniform(62, 70); x = garganta(r, d, [(0, b*.7), (.35, b*1.7), (1.1, b*2.05), (2.0, b*1.5), (d, b*.6)], [(0, 0), (.16, .7), (.5, 1), (1.9, .9), (2.7, .4), (d, 0)], .55, 31); y = canto(r, d, [(0, b*2.2), (.45, b*4.9), (1.2, b*5.4), (2.1, b*3.4), (d, b*1.6)], [(0, 0), (.3, .8), (1.3, .9), (2.2, .4), (d, 0)], (1, .5, .35, .2, .1), .02, .8, .3)
    return fin(eco(r, junta((x, 0, 1), (y, .05, .42), (canto(r, d, [(0, 34), (.8, 46), (d, 27)], [(0, 0), (.3, 1), (2, .8), (d, 0)]), 0, .7), (siseo(r, d, [(0, 0), (.4, .9), (2, .6), (d, 0)], 900, 5200), 0, .30)), 2.2, .32), .97, 2.4)
def amenaza(r):
    d = 2.9; b = r.uniform(48, 54); return fin(eco(r, junta((garganta(r, d, [(0, b*.9), (.9, b*1.15), (1.5, b*1.7), (d, b*.9)], [(0, 0), (.3, .7), (1.5, 1), (2.2, .5), (d, 0)], .95, 21), 0, 1), (siseo(r, d, [(0, 0), (.8, .35), (1.5, 1), (2.3, .5), (d, 0)], 1400, 6000, 20), 0, .42)), 1.2, .2, 6500), .92, 2.0)
def paso(r): return fin(junta((golpe(r, .55, 92, 40, 11, .7, 700), 0, 1), (S.chasquidos(r, .3, 7, 500, 2600, 60), .02, .22), (siseo(r, .45, [(0, 0), (.03, 1), (.45, 0)], 300, 1800), .01, .25)), .62, 1.5)
def aleteo(r):
    d = .95; x = banda(n_(r, d), 60, 620)*env([(0, 0), (.16, 1), (.34, .45), (d, 0)], int(SR*d)); return fin(junta((x, 0, 1), (golpe(r, .5, 70, 36, 8, .4, 400), .10, .6), (siseo(r, .5, [(0, 0), (.07, 1), (.5, 0)], 900, 3400, 24), .12, .20)), .80, 1.6)
def despegue(r): return fin(eco(r, junta((golpe(r, .7, 88, 34, 7, .9, 800), 0, .9), (aleteo(r), .08, 1), (garganta(r, 1.0, [(0, 50), (.3, 74), (1, 48)], [(0, 0), (.1, .8), (1, 0)]), .05, .45), (aleteo(r), .66, .8)), .8, .15), .92, 1.8)
def aterrizaje(r): return fin(eco(r, junta((aleteo(r), 0, .7), (golpe(r, .9, 80, 29, 5.5, 1.1, 700), .34, 1.1), (S.chasquidos(r, .6, 16, 300, 2200, 45), .36, .4), (golpe(r, .6, 84, 36, 8, .8, 600), .52, .6)), 1.0, .2), .95, 1.9)
def carga(r):
    d = 1.0; return fin(junta((siseo(r, d, [(0, 0), (.8, 1), (d, .2)], 250, 1900, 12), 0, .8), (canto(r, d, [(0, 40), (d, 96)], [(0, 0), (.8, 1), (d, 0)], aspero=.6), 0, .8), (D.burbujas(r, d, 20, 160, 700), .1, .35)), .72, 1.6)
def aliento(r):      # chorro de niebla que borbotea
    d = 2.6; return fin(junta((siseo(r, d, [(0, 0), (.10, 1), (2.2, .9), (d, 0)], 350, 4300, 17), 0, 1), (garganta(r, d, [(0, 62), (.4, 84), (2.2, 76), (d, 50)], [(0, 0), (.1, 1), (2.2, .8), (d, 0)], .5, 34), 0, .55), (D.burbujas(r, d, 90, 220, 1300), 0, .5)), .88, 1.9)
def mordisco(r): return fin(junta((siseo(r, .3, [(0, 0), (.2, 1), (.3, 0)], 300, 2600), 0, .5), (golpe(r, .4, 150, 62, 17, .5, 2400), .22, 1), (S.chasquidos(r, .16, 5, 900, 3800, 110), .215, .7), (garganta(r, .7, [(0, 84), (.7, 54)], [(0, 0), (.05, 1), (.7, 0)]), 0, .55)), .90, 2.1)
def zarpazo(r): return fin(junta((siseo(r, .42, [(0, 0), (.17, 1), (.42, 0)], 500, 4200, 20), 0, .9), (siseo(r, .25, [(0, 0), (.04, 1), (.25, 0)], 1800, 6500, 40), .2, .55), (golpe(r, .5, 96, 44, 12, .6, 900), .22, .9)), .84, 1.8)
def coletazo(r): return fin(junta((banda(n_(r, .8), 110, 1100)*env([(0, 0), (.42, 1), (.8, 0)], int(SR*.8)), 0, 1), (golpe(r, .7, 92, 36, 9, .9, 800), .44, .9)), .88, 1.8)
def oscuridad(r):    # un vacio que se traga el aire y luego golpea
    d = 1.1; asp = canto(r, d, [(0, 120), (.7, 58), (d, 30)], [(0, 0), (.6, 1), (.74, .1), (d, 0)], (1, .7, .5, .6, .3, .4), .03, .4)[::-1].copy(); return fin(eco(r, junta((asp, 0, .6), (golpe(r, 1.9, 74, 22, 2.6, .6, 420), .55, 1.2), (canto(r, 2.0, [(0, 148), (.5, 92), (2, 62)], [(0, 0), (.02, 1), (2, 0)], (1, 0, .6, .3, .45, .2), .04, .5), .55, .45), (siseo(r, 1.6, [(0, 0), (.05, 1), (1.6, 0)], 200, 1500, 8), .55, .4)), 2.0, .38, 3600), .95, 2.1)
def manto(r): d = 2.4; return fin(eco(r, junta((siseo(r, d, [(0, 0), (.9, 1), (d, 0)], 180, 1300, 6), 0, 1), (canto(r, d, [(0, 70), (1, 104), (d, 52)], [(0, 0), (.9, .8), (d, 0)], (1, .2, .7, .2, .4), .05, .3), 0, .5)), 1.6, .4, 3000), .70, 1.5)
def herido(r): d = r.uniform(.9, 1.2); b = r.uniform(84, 98); return fin(eco(r, junta((garganta(r, d, [(0, b), (.12, b*2.1), (.5, b*1.5), (d, b*.8)], [(0, 0), (.04, 1), (.5, .7), (d, 0)], .4, 36), 0, 1), (siseo(r, d, [(0, 0), (.05, 1), (d, 0)], 1100, 5200), 0, .3)), .8, .2), .88, 2.0)
def muerte(r):
    d = 5.6; return fin(eco(r, junta((garganta(r, d, [(0, 80), (.5, 168), (1.4, 120), (2.8, 66), (4.2, 42), (d, 26)], [(0, 0), (.08, 1), (1.4, .85), (2.2, .4), (3.1, .6), (4.8, .3), (d, 0)], .6, 24), 0, 1), (siseo(r, d, [(0, 0), (.4, .8), (1.6, .4), (3.4, .6), (d, 0)], 300, 2600, 7), 0, .35), (golpe(r, 1.4, 70, 26, 4, 1.1, 600), 2.75, .9)), 2.4, .35), .95, 2.0)
def ronroneo(r): d = 2.6; return fin(junta((garganta(r, d, [(0, 40), (1.2, 46), (d, 38)], [(0, 0), (.5, .8), (2, .8), (d, 0)], 1, 19), 0, 1), (siseo(r, d, [(0, 0), (1, .5), (d, 0)], 200, 900, 5), 0, .15)), .60, 1.4)
def olfateo(r): return fin(junta(*[(siseo(r, .22, [(0, 0), (.1, 1), (.22, 0)], 500, 3000), .30*i+r.uniform(0, .05), r.uniform(.6, 1)) for i in range(4)]), .50, 1.3)
def chilla(r, d, f, a, asp=.35, son=(1, .55, .32, .16, .08)): return canto(r, d, f, a, son, .03, asp, .12)
def cria_piar(r): b = r.uniform(430, 540); return fin(junta((chilla(r, .42, [(0, b*.7), (.12, b*1.5), (.42, b*.9)], [(0, 0), (.05, 1), (.42, 0)]), 0, 1), (chilla(r, .34, [(0, b), (.1, b*1.7), (.34, b)], [(0, 0), (.04, 1), (.34, 0)]), .48, .8)), .62, 1.4)
def cria_contenta(r): b = r.uniform(300, 360); return fin(junta((garganta(r, 1.2, [(0, b*.5), (.6, b*.62), (1.2, b*.5)], [(0, 0), (.2, .8), (1.2, 0)], .9, 26), 0, 1), (chilla(r, .3, [(0, b*1.5), (.3, b*2.3)], [(0, 0), (.1, 1), (.3, 0)]), .9, .5)), .55, 1.4)
def cria_queja(r): b = r.uniform(360, 420); d = .9; return fin(chilla(r, d, [(0, b), (.3, b*1.35), (d, b*.62)], [(0, 0), (.1, 1), (.5, .7), (d, 0)], .5), .55, 1.4)
def cria_rugido(r): b = r.uniform(190, 230); d = 1.0; return fin(junta((garganta(r, d, [(0, b), (.25, b*1.9), (d, b)], [(0, 0), (.08, 1), (.6, .8), (d, 0)], .5, 40), 0, 1), (siseo(r, d, [(0, 0), (.2, 1), (d, 0)], 1800, 6500), 0, .35)), .68, 1.7)
def cria_herida(r): b = r.uniform(560, 660); return fin(chilla(r, .5, [(0, b), (.08, b*1.7), (.5, b*.7)], [(0, 0), (.02, 1), (.5, 0)], .7), .66, 1.7)
def latido(r): return fin(junta((golpe(r, .35, 66, 44, 16, .15, 300), 0, 1), (golpe(r, .35, 60, 40, 18, .15, 260), .26, .7)), .62, 1.4)
def grieta(r): return fin(junta((S.chasquidos(r, .5, 14, 900, 4200, 130), 0, 1), (golpe(r, .2, 420, 210, 40, .6, 3800), .02, .5)), .66, 1.6)
def eclosion(r): return fin(junta((S.chasquidos(r, 1.3, 50, 700, 4600, 110), 0, 1), (golpe(r, .5, 240, 90, 15, .9, 2600), .9, .9), (S.chasquidos(r, .8, 26, 500, 3000, 70), 1.0, .7), (cria_piar(r), 1.7, .6)), .82, 1.7)

TODO = [("respiracion", respiracion, 3), ("grunido", grunido, 3), ("rugido", rugido, 2), ("amenaza", amenaza, 2), ("paso", paso, 4), ("aleteo", aleteo, 4), ("despegue", despegue, 2), ("aterrizaje", aterrizaje, 2), ("carga", carga, 1), ("aliento", aliento, 2), ("mordisco", mordisco, 2), ("zarpazo", zarpazo, 2), ("coletazo", coletazo, 2), ("oscuridad", oscuridad, 2), ("manto", manto, 1),
        ("herido", herido, 3), ("muerte", muerte, 1), ("ronroneo", ronroneo, 2), ("olfateo", olfateo, 2), ("cria_piar", cria_piar, 4), ("cria_contenta", cria_contenta, 3), ("cria_queja", cria_queja, 2), ("cria_rugido", cria_rugido, 2), ("cria_herida", cria_herida, 2), ("latido", latido, 1), ("grieta", grieta, 3), ("eclosion", eclosion, 1)]
TITULO = dict(respiracion="Dragón Sombrío respira", grunido="Dragón Sombrío gruñe", rugido="Dragón Sombrío ruge", amenaza="Dragón Sombrío amenaza", paso="Pasos pesados", aleteo="Batir de alas", despegue="Dragón Sombrío alza el vuelo", aterrizaje="Dragón Sombrío aterriza", carga="Dragón Sombrío toma aire", aliento="Aliento venenoso", mordisco="Dragón Sombrío muerde", zarpazo="Zarpazo de dragón", coletazo="Coletazo de dragón", oscuridad="Estalla la oscuridad", manto="Una sombra envuelve al dragón",
    herido="Dragón Sombrío herido", muerte="Dragón Sombrío muere", ronroneo="Dragón Sombrío ronronea", olfateo="Dragón Sombrío olfatea", cria_piar="Cría de dragón llama", cria_contenta="Cría de dragón ronronea", cria_queja="Cría de dragón se queja", cria_rugido="Cría de dragón ruge", cria_herida="Cría de dragón herida", latido="Late un huevo", grieta="Se agrieta un huevo", eclosion="Nace un dragón")
if __name__ == "__main__":
    b = sys.argv[1]; out = b+"/sounds/dragon_sombrio"; os.makedirs(out, exist_ok=True); J = json.load(open(b+"/sounds.json")); L = json.load(open(b+"/lang/es_es.json")); tot = 0
    for s, (n, f, k) in enumerate(TODO):
        for i in range(k):
            x = f(np.random.default_rng(700*s+i+5)); assert np.isfinite(x).all(); p = "%s/%s%d.ogg" % (out, n, i+1)
            subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-f", "f32le", "-ar", str(SR), "-ac", "1", "-i", "-", "-map_metadata", "-1", "-fflags", "+bitexact", "-flags:a", "+bitexact", "-c:a", "libvorbis", "-q:a", "3", p], input=x.astype("<f4").tobytes(), check=True); tot += os.path.getsize(p)
            X = np.abs(np.fft.rfft(x))**2; fr = np.fft.rfftfreq(len(x), 1/SR); print("%-14s%d %.1fs pico %.2f  >150Hz %.0f%%" % (n, i+1, len(x)/SR, np.abs(x).max(), 100*X[fr > 150].sum()/X.sum()))
        J["dragon_sombrio."+n] = {"subtitle": "subtitles.miejercito.dragon_sombrio."+n, "sounds": ["miejercito:dragon_sombrio/%s%d" % (n, i+1) for i in range(k)]}
    json.dump(J, open(b+"/sounds.json", "w"), indent=2, ensure_ascii=False); print(tot//1024, "KB")
    print("titulos:", json.dumps({"subtitles.miejercito.dragon_sombrio."+n: t for n, t in TITULO.items()}, ensure_ascii=False)[:80])
