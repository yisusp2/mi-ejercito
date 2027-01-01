"""Sintetiza las voces del Devorador Abisal, sin grabaciones ajenas.   python3 sonidos.py <carpeta assets/miejercito>"""
import sys, os, subprocess, importlib.util
import numpy as np
_s = importlib.util.spec_from_file_location("base_sonidos", os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "quebrantacumbres", "sonidos.py")); S = importlib.util.module_from_spec(_s); _s.loader.exec_module(S)
SR, env, banda, bajo, lento = S.SR, S.env, S.banda, S.bajo, S.lento

def canto(r, d, f, a, arm=(1, .62, .40, .26, .15, .09, .05), vib=.012, aspero=.25, soplo=.05):
    """Voz de animal enorme: muchos armonicos, tono que se desliza y batido entre dos gargantas."""
    n = int(SR*d); f0 = env(f, n)*(1+vib*lento(r, n, 5)+.006*lento(r, n, 17)); y = np.zeros(n)
    for des, g in ((1, 1), (1.012, .55), (.5, .5)):
        ph = 2*np.pi*np.cumsum(f0*des)/SR
        for i, k in enumerate(arm): y += g*k*np.sin(ph*(i+1)+r.uniform(0, 6))*(1+aspero*lento(r, n, 26+5*i))
    return (y/np.abs(y).max()+soplo*banda(r.normal(0, 1, n), 150, 1400)/2)*env(a, n)
def agua(r, x, dur=1.6, moja=.42, corte=1500):
    """El mar: los agudos se pierden y queda un eco largo y apagado."""
    n = int(SR*dur); h = r.normal(0, 1, n)*np.exp(-np.arange(n)/SR*3.2); h = bajo(h, 900); h[:int(.02*SR)] = 0; h /= np.sqrt((h**2).sum()); x = bajo(np.r_[x, np.zeros(n)], corte); m = S.fftconvolve(x, h)[:len(x)]; return x*(1-moja)+m*moja*np.abs(x).max()/max(np.abs(m).max(), 1e-9)
def burbujas(r, d, m, lo=180, hi=900):
    n = int(SR*d); y = np.zeros(n)
    for _ in range(m):
        i = int(r.uniform(0, .8)*n); q = min(n-i, int(SR*r.uniform(.03, .12))); t = np.arange(q)/SR; f = r.uniform(lo, hi); y[i:i+q] += np.sin(2*np.pi*(f*t+f*3.5*t*t))*np.exp(-t*38)*r.uniform(.2, 1)
    return y
def oleada(r, d, p, lo=60, hi=700): n = int(SR*d); return banda(r.normal(0, 1, n), lo, hi)*env(p, n)*(1+.5*lento(r, n, 9))
def fin(x, pico, aprieta=1.5): return S.remata(x, pico, aprieta)

def vocalizacion(r):
    d = r.uniform(4.2, 5.2); b = r.uniform(40, 48); return fin(agua(r, canto(r, d, [(0, b*.8), (.9, b*1.1), (d*.55, b*1.28), (d, b*.62)], [(0, 0), (.7, .8), (d*.5, 1), (d*.8, .5), (d, 0)], (1, .8, .7, .5, .32, .2, .12)), 2.2, .48), .92, 1.9)
def comunicacion(r):
    d = 3.4; b = r.uniform(74, 92); x = canto(r, d, [(0, b), (.6, b*1.5), (1.3, b*1.42), (1.9, b*2.05), (2.6, b*1.3), (d, b*.9)], [(0, 0), (.3, .8), (1.2, .7), (1.45, .15), (1.8, .9), (2.7, .6), (d, 0)], vib=.02, aspero=.12); return fin(agua(r, x, 2.4, .55, 1900), .80, 1.4)
def alerta(r):
    d = 1.7; b = r.uniform(58, 66); return fin(agua(r, canto(r, d, [(0, b*.8), (.25, b*1.7), (.8, b*1.5), (d, b*.9)], [(0, 0), (.06, 1), (.7, .7), (d, 0)], (1, .9, .8, .6, .4, .3, .2), aspero=.55), 1.4, .4, 1900), .92, 2.1)
def deteccion(r):      # chasquidos graves de sonar, cada vez mas juntos
    d = 2.0; y = np.zeros(int(SR*d)); t = .05
    for i in range(14):
        k = int(t*SR); q = min(len(y)-k, int(.09*SR))
        if q < 200: break
        u = np.arange(q)/SR; y[k:k+q] += (np.sin(2*np.pi*(150+30*i)*u)+.7*banda(r.normal(0, 1, q), 300, 1700))*np.exp(-u*85)*(.5+.5*i/14); t += .24*.87**i+.03
    return fin(agua(r, y, 1.5, .45, 2600), .78, 1.5)
def ataque(r):
    d = 2.3; x = S.voz(r, d, [(0, 42), (.3, 74), (.9, 82), (1.6, 60), (d, 36)], [(0, 0), (.08, .8), (.4, 1), (1.3, .9), (d, 0)], 1, .55, .45, S.F_ABIERTA, [(0, .4), (.3, 1), (d, .4)]); x = x/np.abs(x).max()+canto(r, d, [(0, 36), (.5, 52), (d, 30)], [(0, 0), (.1, .7), (1.2, .7), (d, 0)])*.8; return fin(agua(r, x, 1.5, .35, 2300), .97, 2.5)
def mordisco(r):
    d = .9; n = int(SR*d); y = oleada(r, d, [(0, 0), (.16, 1), (.24, .2), (d, 0)], 90, 1200)*1.4; i = int(.22*SR); q = n-i; t = np.arange(q)/SR
    y[i:] += (np.sin(2*np.pi*np.cumsum(58*(1+2.2*np.exp(-t*50)))/SR)*np.exp(-t*13)*1.5+banda(r.normal(0, 1, q), 500, 3600)*np.exp(-t*75)*2.2+S.chasquidos(r, q/SR, 6, 500, 1900, 90)[:q]*.5)*np.abs(y).max(); return fin(agua(r, y, .8, .28, 3400), .96, 2.2)
def embestida(r):
    d = 2.1; x = oleada(r, d, [(0, 0), (.5, .7), (1.0, 1), (1.5, .6), (d, 0)], 45, 620)*1.3; x = x/np.abs(x).max()+canto(r, d, [(0, 40), (.8, 66), (d, 44)], [(0, 0), (.3, .7), (1.2, .8), (d, 0)], aspero=.6)*.8+burbujas(r, d, 26)*.12; return fin(agua(r, x, 1.0, .3, 2200), .93, 2.0)
def nado(r):
    d = r.uniform(2.2, 2.8); x = oleada(r, d, [(0, 0), (d*.35, 1), (d*.6, .45), (d, 0)], 40, 380); return fin(agua(r, x/np.abs(x).max()+burbujas(r, d, 9)*.10, .8, .3, 1100), .55, 1.2)
def herido(r):
    d = r.uniform(1.0, 1.3); b = r.uniform(66, 80); return fin(agua(r, canto(r, d, [(0, b), (.10, b*1.9), (.5, b*1.5), (d, b*.8)], [(0, 0), (.04, 1), (.5, .7), (d, 0)], (1, .9, .8, .7, .5, .3, .2), aspero=.7), 1.2, .35, 2400), .9, 2.1)
def muerte(r):
    d = 6.2; x = canto(r, d, [(0, 62), (.5, 104), (1.6, 80), (3.2, 52), (4.8, 34), (d, 22)], [(0, 0), (.08, 1), (1.4, .85), (2.2, .5), (3.2, .7), (5, .4), (d, 0)], (1, .85, .7, .55, .35, .2, .12), .03, .45); return fin(agua(r, x+burbujas(r, d, 50, 120, 600)*.14, 2.6, .5, 1900), .95, 1.9)

TODO = [("vocalizacion", vocalizacion, 3), ("comunicacion", comunicacion, 3), ("alerta", alerta, 2), ("deteccion", deteccion, 2), ("ataque", ataque, 2), ("mordisco", mordisco, 2), ("embestida", embestida, 2), ("nado", nado, 4), ("herido", herido, 3), ("muerte", muerte, 1)]
if __name__ == "__main__":
    out = sys.argv[1]+"/sounds/devorador_abisal"; os.makedirs(out, exist_ok=True)
    for s, (n, f, k) in enumerate(TODO):
        for i in range(k):
            x = f(np.random.default_rng(900*s+i+11)); assert np.isfinite(x).all()
            subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-f", "f32le", "-ar", str(SR), "-ac", "1", "-i", "-", "-map_metadata", "-1", "-fflags", "+bitexact", "-flags:a", "+bitexact", "-c:a", "libvorbis", "-q:a", "3", "%s/%s%d.ogg" % (out, n, i+1)], input=x.astype("<f4").tobytes(), check=True)
            X = np.abs(np.fft.rfft(x))**2; fr = np.fft.rfftfreq(len(x), 1/SR); print("%-14s%d %.1fs  energia>150Hz %.0f%%" % (n, i+1, len(x)/SR, 100*X[fr > 150].sum()/X.sum()))
