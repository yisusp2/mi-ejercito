"""Sintetiza los ruidos de la Gran Voragine, sin grabaciones ajenas.   python3 sonidos.py <carpeta assets/miejercito>"""
import sys, os, subprocess, importlib.util, json
import numpy as np
A = os.path.dirname(os.path.abspath(__file__)); _s = importlib.util.spec_from_file_location("ss", A+"/../dragon_sombrio/sonidos.py"); D = importlib.util.module_from_spec(_s); _s.loader.exec_module(D)
S, SR, env, banda, bajo, lento, canto, garganta, junta, eco, siseo, golpe, uno, n_ = D.S, D.SR, D.env, D.banda, D.bajo, D.lento, D.canto, D.garganta, D.junta, D.eco, D.siseo, D.golpe, D.uno, D.n_
fin = D.fin
def bucle(x, c=1.0):
    """Cose el final con el principio para que se repita sin corte."""
    k = int(SR*c); w = np.sqrt(np.linspace(0, 1, k)); y = x[:-k].copy(); y[:k] = x[:k]*w+x[-k:]*w[::-1]; return y
def masa(r, d, lo=32, hi=240, tr=5): n = int(SR*d); return uno(banda(n_(r, d)[:n], lo, hi, 3)*(1+.6*lento(r, n, tr)))                     # tierra que se mueve
def granos(r, d, e, lo=1200, hi=7000, tr=9): x = banda(n_(r, d), lo, hi); n = len(x); return uno(x*env(e, n)*(.55+.45*lento(r, n, tr))*(.8+.5*np.abs(lento(r, n, 160))))   # arena
def crujidos(r, d, m, lo=140, hi=900, k=38): return uno(S.chasquidos(r, d, m, lo, hi, k))
def placa(r, d=.9):      # hueso contra hueso, enorme y hueco
    n = int(SR*d); t = np.arange(n)/SR; y = np.zeros(n); b = r.uniform(70, 115)
    for q, g, k in ((1, 1, 7), (2.32, .6, 10), (3.85, .42, 14), (6.1, .26, 20), (9.3, .14, 28)): y += g*np.sin(2*np.pi*b*q*t+r.uniform(0, 6))*np.exp(-t*k)
    return uno(y)+.35*uno(bajo(n_(r, d), 1800)[:n]*np.exp(-t*26))
def remata_bucle(x, pico): x = S.alto(x, 26); return np.tanh(uno(x)*1.5)/np.tanh(1.5)*pico

def bajo_tierra(r):
    d = 9.; n = int(SR*d); p = .65+.35*np.sin(2*np.pi*np.arange(n)/SR/2.0)**2; return remata_bucle(bucle(junta((masa(r, d, 34, 190)*p, 0, 1), (masa(r, d, 150, 620, 8), 0, .34), (crujidos(r, d, 46, 120, 620, 30), 0, .42), (granos(r, d, [(0, 1), (d, 1)], 500, 2600, 4), 0, .16))[:n]), .80)
def reptar(r):
    d = 8.; n = int(SR*d); return remata_bucle(bucle(junta((granos(r, d, [(0, 1), (d, 1)], 700, 5200, 3), 0, .7), (masa(r, d, 50, 420, 6), 0, 1), *[(placa(r), r.uniform(.2, d-1.2), r.uniform(.2, .42)) for _ in range(12)], (crujidos(r, d, 40, 200, 1600, 50), 0, .35))[:n]), .80)
def vibracion(r):
    d = 4.2; n = int(SR*d); q = []
    for i in range(4): q.append((golpe(r, 1.5, 62, 31, 3.4, .5, 260), .12+i*r.uniform(.68, .78), 1-.17*i))
    return fin(eco(r, junta(*q, (masa(r, d, 36, 160)*env([(0, 0), (1, 1), (d, 0)], n), 0, .5), (crujidos(r, d, 12, 160, 760, 24), .2, .75)), 1.8, .35, 1400), .86, 1.9)
def arena(r):
    d = r.uniform(2.4, 3.2); return fin(junta((granos(r, d, [(0, 0), (.35, 1), (1.1, .55), (d, 0)], 900, 6500), 0, 1), (masa(r, d, 90, 500)*env([(0, 0), (.3, 1), (d, 0)], int(SR*d)), 0, .5)), .62, 1.4)
def rugido(r):
    d = 5.6; b = r.uniform(33, 38); x = garganta(r, d, [(0, b*.8), (.7, b*1.9), (1.8, b*2.3), (3.4, b*1.7), (d, b*.7)], [(0, 0), (.3, .6), (1, 1), (3.2, .95), (4.3, .45), (d, 0)], .7, 17); y = canto(r, d, [(0, b*2.6), (.9, b*6.4), (2.0, b*7.2), (3.6, b*4.4), (d, b*2)], [(0, 0), (.6, .7), (2, 1), (3.6, .5), (d, 0)], (1, .7, .45, .35, .2, .12), .03, .9, .35)
    return fin(eco(r, junta((x, 0, 1), (y, .1, .50), (canto(r, d, [(0, 27), (1.2, 41), (d, 23)], [(0, 0), (.5, 1), (3.6, .8), (d, 0)]), 0, .8), (siseo(r, d, [(0, 0), (.8, .8), (3.3, .7), (d, 0)], 500, 3800, 11), 0, .36), (masa(r, d)*env([(0, 0), (1, 1), (d, 0)], int(SR*d)), 0, .3)), 3.0, .38, 4200), .97, 2.5)
def bramido(r):          # el mismo animal, desde muy hondo
    d = 6.5; b = r.uniform(29, 33); return fin(eco(r, junta((canto(r, d, [(0, b), (1.6, b*1.9), (3.4, b*1.35), (d, b*.8)], [(0, 0), (1, .9), (3.6, 1), (d, 0)], (1, .9, .7, .55, .3, .16), .03, .5), 0, 1), (garganta(r, d, [(0, b*1.5), (2, b*2.6), (d, b*1.2)], [(0, 0), (1.5, .8), (4, .7), (d, 0)], .8, 12), 0, .5), (masa(r, d)*env([(0, 0), (2, 1), (d, 0)], int(SR*d)), 0, .4)), 3.5, .5, 900), .90, 1.9)
def mandibula(r): d = 1.9; return fin(eco(r, junta((crujidos(r, d, 34, 110, 1300, 26), 0, 1), (placa(r, 1.1), .05, .6), (placa(r, 1.0), .55, .5), (garganta(r, d, [(0, 40), (1, 62), (d, 44)], [(0, 0), (.6, .9), (d, 0)], .9, 15), .1, .6), (siseo(r, d, [(0, 0), (.9, .7), (d, 0)], 300, 2400, 7), 0, .25)), 1.2, .25), .86, 1.8)
def mordisco(r): return fin(eco(r, junta((siseo(r, .55, [(0, 0), (.42, 1), (.55, 0)], 180, 2200), 0, .6), (golpe(r, 1.5, 120, 33, 5.5, 1.0, 1800), .46, 1.2), (placa(r, 1.0), .47, .9), (crujidos(r, .5, 14, 400, 3200, 60), .47, .6), (garganta(r, 1.5, [(0, 60), (1.5, 36)], [(0, 0), (.1, 1), (1.5, 0)], .8, 20), .2, .6)), 1.6, .28), .96, 2.3)
def emergencia(r):
    d = 5.2; n = int(SR*d); return fin(eco(r, junta((masa(r, d, 32, 260)*env([(0, 0), (.9, .7), (1.2, 1), (3, .6), (d, 0)], n), 0, 1), (golpe(r, 2.6, 88, 26, 2.3, 1.3, 1000), 1.0, 1.5), (golpe(r, 1.8, 70, 30, 3, 1.1, 800), 1.45, .8), (granos(r, 4.4, [(0, 0), (.15, 1), (1.6, .75), (4.4, 0)], 600, 6800), 1.0, .75), (crujidos(r, 3, 60, 130, 1500, 30), .9, .7), *[(placa(r), 1.3+.28*i, .4) for i in range(6)]), 2.8, .32), .97, 2.4)
def hundimiento(r):
    d = 5.; n = int(SR*d); return fin(eco(r, junta((masa(r, d, 32, 240)*env([(0, 0), (.5, 1), (2.6, .9), (d, 0)], n), 0, 1), (granos(r, d, [(0, 0), (.6, 1), (3.2, .7), (d, 0)], 500, 5200), 0, .8), (golpe(r, 2, 74, 28, 3, 1.1, 700), .35, 1), *[(placa(r), .5+.45*i, .36-.03*i) for i in range(7)], (crujidos(r, 4, 36, 120, 900, 26), .3, .5)), 2.2, .3, 3400), .92, 2.1)
def placas(r): return fin(eco(r, junta(*[(placa(r), .05+r.uniform(.10, .19)*i, r.uniform(.5, 1)) for i in range(6)], (crujidos(r, 1.2, 18, 300, 2200, 60), 0, .35)), 1., .22), .70, 1.6)
def sensores(r):         # chasquidos que tantean el suelo
    q = []; t = .02
    for i in range(r.integers(7, 11)): q.append((golpe(r, .12, r.uniform(240, 330), 130, 45, .25, 2400), t, r.uniform(.6, 1))); t += .13*.90**i+.035
    return fin(eco(r, junta(*q, (siseo(r, 1.4, [(0, 0), (.4, .6), (1.4, 0)], 250, 1500, 20), 0, .2)), 1.1, .35, 2600), .58, 1.4)
def barrido(r): d = 2.6; return fin(eco(r, junta((granos(r, d, [(0, 0), (.9, 1), (1.3, .8), (d, 0)], 500, 6200), 0, 1), (masa(r, d, 40, 420)*env([(0, 0), (1, 1), (d, 0)], int(SR*d)), 0, 1), (golpe(r, 1.3, 78, 30, 4, 1, 700), .9, .9), (placa(r), .8, .4), (placa(r), 1.1, .35)), 1.5, .25), .92, 2.0)
def herida(r): d = r.uniform(1.6, 2.0); b = r.uniform(46, 54); return fin(eco(r, junta((garganta(r, d, [(0, b), (.2, b*2.3), (.8, b*1.6), (d, b*.8)], [(0, 0), (.06, 1), (.9, .7), (d, 0)], .6, 22), 0, 1), (placa(r), 0, .5), (siseo(r, d, [(0, 0), (.1, 1), (d, 0)], 600, 3800), 0, .3)), 1.5, .28), .90, 2.1)
def muerte(r):
    d = 9.; b = 36; return fin(eco(r, junta((garganta(r, d, [(0, b*1.4), (.8, b*3.1), (2.4, b*2.2), (4.4, b*1.5), (6.6, b), (d, b*.6)], [(0, 0), (.2, 1), (2.6, .9), (3.6, .45), (4.8, .7), (7.2, .3), (d, 0)], .65, 15), 0, 1), (canto(r, d, [(0, 90), (1, 240), (3, 150), (d, 50)], [(0, 0), (.5, .9), (3.2, .5), (d, 0)], (1, .6, .4, .3, .2), .03, .9, .4), 0, .4), (golpe(r, 3, 72, 25, 2, 1.3, 800), 5.3, 1.3), (granos(r, 3.6, [(0, 0), (.2, 1), (3.6, 0)], 500, 5600), 5.3, .7), *[(placa(r), 5.3+.22*i, .4) for i in range(7)]), 3.2, .36), .96, 2.2)

TODO = [("bajo_tierra", bajo_tierra, 1), ("reptar", reptar, 1), ("vibracion", vibracion, 4), ("arena", arena, 4), ("rugido", rugido, 2), ("bramido", bramido, 3), ("mandibula", mandibula, 2), ("mordisco", mordisco, 2), ("emergencia", emergencia, 2), ("hundimiento", hundimiento, 2), ("placas", placas, 4), ("sensores", sensores, 3), ("barrido", barrido, 2), ("herida", herida, 3), ("muerte", muerte, 1)]
TITULO = dict(bajo_tierra="Algo inmenso se mueve bajo tierra", reptar="Un cuerpo gigantesco se arrastra", vibracion="El suelo retumba", arena="La arena se desliza", rugido="La Gran Vorágine ruge", bramido="Un bramido sube de las profundidades", mandibula="Unas fauces enormes se abren", mordisco="La Gran Vorágine muerde", emergencia="La tierra se abre", hundimiento="La Gran Vorágine se entierra", placas="Crujen placas de hueso", sensores="Chasquidos bajo la arena", barrido="La Gran Vorágine barre el suelo", herida="La Gran Vorágine herida", muerte="La Gran Vorágine muere")
INGLES = dict(bajo_tierra="Something immense moves underground", reptar="A gigantic body drags along", vibracion="The ground rumbles", arena="Sand slides", rugido="The Great Vortex roars", bramido="A bellow rises from the depths", mandibula="Huge jaws open", mordisco="The Great Vortex bites", emergencia="The earth splits open", hundimiento="The Great Vortex burrows", placas="Bone plates creak", sensores="Clicking beneath the sand", barrido="The Great Vortex sweeps the ground", herida="The Great Vortex is hurt", muerte="The Great Vortex dies")
if __name__ == "__main__":
    b = sys.argv[1]; out = b+"/sounds/gran_voragine"; os.makedirs(out, exist_ok=True); J = json.load(open(b+"/sounds.json")); tot = 0
    for s, (n, f, k) in enumerate(TODO):
        for i in range(k):
            x = f(np.random.default_rng(900*s+i+11)); assert np.isfinite(x).all(); p = "%s/%s%d.ogg" % (out, n, i+1)
            subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-f", "f32le", "-ar", str(SR), "-ac", "1", "-i", "-", "-map_metadata", "-1", "-fflags", "+bitexact", "-flags:a", "+bitexact", "-c:a", "libvorbis", "-q:a", "3", p], input=x.astype("<f4").tobytes(), check=True); tot += os.path.getsize(p)
            X = np.abs(np.fft.rfft(x))**2; fr = np.fft.rfftfreq(len(x), 1/SR); print("%-12s%d %.1fs pico %.2f  >120Hz %.0f%%" % (n, i+1, len(x)/SR, np.abs(x).max(), 100*X[fr > 120].sum()/X.sum()))
        J["gran_voragine."+n] = {"subtitle": "subtitles.miejercito.gran_voragine."+n, "sounds": [{"name": "miejercito:gran_voragine/%s%d" % (n, i+1), "attenuation_distance": 64} for i in range(k)]}
    json.dump(J, open(b+"/sounds.json", "w"), indent=2, ensure_ascii=False); print(tot//1024, "KB")
    for l in ("es_es", "es_mx", "es_ar", "en_us"):
        p = b+"/lang/%s.json" % l; L = json.load(open(p)); en = l == "en_us"
        for n in TITULO: L["subtitles.miejercito.gran_voragine."+n] = (INGLES if en else TITULO)[n]
        L["entity.miejercito.gran_voragine"] = "The Great Vortex" if en else "La Gran Vorágine"; L["item.miejercito.huevo_gran_voragine"] = "Great Vortex Spawn Egg" if en else "Huevo generador de La Gran Vorágine"; json.dump(L, open(p, "w"), indent=2, ensure_ascii=False)
