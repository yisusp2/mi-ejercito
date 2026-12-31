"""Sintetiza las voces y pasos del Quebrantacumbres (sin grabaciones ajenas).  python3 sonidos.py <carpeta assets/miejercito>"""
import sys, os, subprocess, numpy as np
from scipy.signal import butter, sosfilt, iirpeak, lfilter, fftconvolve
SR = 44100

def env(pts, n):
    t, v = np.array(pts, float).T; return np.interp(np.arange(n)/SR, t, v)
def banda(x, lo, hi, o=2): return sosfilt(butter(o, [lo, min(hi, SR*.48)], "band", fs=SR, output="sos"), x)
def bajo(x, f, o=2): return sosfilt(butter(o, f, "low", fs=SR, output="sos"), x)
def alto(x, f, o=2): return sosfilt(butter(o, f, "high", fs=SR, output="sos"), x)
def lento(r, n, f):  # ruido lento entre -1 y 1
    k = max(4, int(n/SR*f)+3); return np.interp(np.linspace(0, k-1, n), np.arange(k), r.uniform(-1, 1, k))

def garganta(r, n, f0, aspereza, doble, soplo):
    """Pulsos de una laringe grande: tiemblan, se doblan y arrastran aire."""
    f = f0*(1+.035*lento(r, n, 9)+.05*aspereza*lento(r, n, 38)); fase = np.cumsum(f)/SR; c = np.floor(fase).astype(int); u = fase-c
    amp = r.uniform(1-.55*aspereza, 1, c.max()+2)[c]*np.where(c % 2, 1-doble, 1)
    p = np.where(u < .62, np.sin(np.pi*u/.62)**2, 0)*amp; p = np.diff(p, prepend=0)*SR/250
    a = r.normal(0, 1, n)*(.25+.75*np.clip(np.where(u < .62, np.sin(np.pi*u/.62), 0), 0, 1)*amp)
    return p*(1-soplo)+a*soplo*.55

def boca(x, formantes, abre=None):
    y = np.zeros_like(x)
    for i, (f, q, g) in enumerate(formantes):
        b, a = iirpeak(f, q, fs=SR); k = lfilter(b, a, x)*g
        y += k*(1 if abre is None else abre**(i*.55))
    return y

def sala(r, x, seco=.86, dur=.35):
    n = int(SR*dur); h = r.normal(0, 1, n)*np.exp(-np.arange(n)/SR*13); h = bajo(h, 2600); h /= np.sqrt((h**2).sum())
    x = np.r_[x, np.zeros(n)]; return x*seco+fftconvolve(x, h)[:len(x)]*(1-seco)

def remata(x, pico=.89, apriete=1.6):
    x = alto(x, 28); x = x/np.abs(x).max(); x = np.tanh(x*apriete)/np.tanh(apriete); n = 300
    x[:n] *= np.linspace(0, 1, n); x[-2000:] *= np.linspace(1, 0, 2000); return x/np.abs(x).max()*pico

F_CERRADA = [(170, 3, 1.3), (390, 4, .8), (900, 5, .28), (1900, 5, .10)]
F_ABIERTA = [(230, 2.5, 1.2), (560, 3, 1.15), (1050, 4, .75), (2100, 4, .38), (3300, 4, .16)]

def voz(r, dur, f0, amp, aspereza, doble, soplo, form, abre=None, sub=.13):
    n = int(SR*dur); f = env(f0, n); x = garganta(r, n, f, aspereza, doble, soplo); y = boca(x, form, None if abre is None else env(abre, n))
    y += sub*bajo(garganta(r, n, f*.5, .3, .2, 0), 120)*np.abs(y).max()/3                 # pecho
    y = y*.55+2.2*alto(y, 330)+2.0*alto(y, 800)                          # que se oiga tambien en altavoces pequenos
    y *= 1+.30*aspereza*lento(r, n, 27); return y*env(amp, n)

def grunido(r):
    d = r.uniform(1.3, 1.9); b = r.uniform(44, 54)
    return remata(sala(r, voz(r, d, [(0, b*.9), (d*.35, b*1.15), (d, b*.8)], [(0, 0), (.12, .7), (d*.45, 1), (d*.8, .55), (d, 0)], .75, .45, .30, F_CERRADA)), .8)
def rugido(r):
    d = 2.6; b = r.uniform(74, 86)
    x = voz(r, d, [(0, b*.75), (.25, b*1.25), (.7, b*1.55), (1.5, b*1.2), (d, b*.6)], [(0, 0), (.10, .45), (.35, 1), (1.4, .95), (2.0, .5), (d, 0)], 1, .35, .42, F_ABIERTA, [(0, .3), (.35, 1), (1.5, .9), (d, .25)])
    return remata(sala(r, x, .74, .9), .97, 2.6)
def respira(r):
    d = r.uniform(1.5, 1.9); n = int(SR*d); a = r.normal(0, 1, n)
    x = banda(a, 180, 900)*env([(0, 0), (.25, .5), (.55, .35), (.68, 0), (d, 0)], n)+banda(a, 110, 620)*env([(0, 0), (.75, 0), (.95, 1), (1.2, .7), (d, 0)], n)*1.3
    x += voz(r, d, [(0, 38), (d, 34)], [(0, 0), (.78, 0), (1.0, .35), (d, 0)], .6, .4, .5, F_CERRADA)*.35; return remata(x, .5, 1.1)
def olfatea(r):
    t = 0; x = np.zeros(int(SR*1.7))
    for i in range(6):
        n = int(SR*r.uniform(.10, .15)); k = int(t*SR); a = banda(r.normal(0, 1, n), 700, 3400)+.6*banda(r.normal(0, 1, n), 260, 700); x[k:k+n] += a*np.sin(np.pi*np.linspace(0, 1, n))**1.3*r.uniform(.6, 1); t += r.uniform(.17, .27)
    return remata(x, .55, 1.2)
def golpe_grave(r, d, f, k): n = int(SR*d); t = np.arange(n)/SR; return np.sin(2*np.pi*np.cumsum(f*(1+1.6*np.exp(-t*55)))/SR)*np.exp(-t*k)
def chasquidos(r, d, m, lo, hi, k=130):
    n = int(SR*d); x = np.zeros(n)
    for _ in range(m):
        i = int(r.uniform(0, .45)*n); q = n-i; t = np.arange(q)/SR; f = r.uniform(lo, hi); x[i:] += (np.sin(2*np.pi*f*t+r.uniform(0, 6))*np.exp(-t*k)+.8*banda(r.normal(0, 1, q), f*.7, f*1.4)*np.exp(-t*k*1.3))*r.uniform(.3, 1)
    return x
def paso(r):
    d = .34; n = int(SR*d); t = np.arange(n)/SR; x = golpe_grave(r, d, r.uniform(52, 66), 21)*.6+banda(r.normal(0, 1, n), 110, 620)*np.exp(-t*34)*1.9
    x += chasquidos(r, d, 4, 1500, 4200)*.34+banda(r.normal(0, 1, n), 700, 3800)*np.exp(-t*24)*.20*(1+lento(r, n, 90)); return remata(x, .7, 1.4)
def araniazo(r):  # la zarpa corta el aire, con esfuerzo
    d = .62; n = int(SR*d); a = r.normal(0, 1, n); x = banda(a, 420, 2400)*env([(0, 0), (.10, .3), (.20, 1), (.30, .15), (d, 0)], n)*1.2
    return remata(x+voz(r, d, [(0, 80), (.2, 112), (d, 66)], [(0, 0), (.06, .8), (.25, 1), (d, 0)], .9, .4, .42, F_ABIERTA)*1.1, .85, 1.8)
def mordisco(r):
    d = .55; n = int(SR*d); x = voz(r, d, [(0, 92), (.15, 120), (d, 70)], [(0, 0), (.05, .9), (.15, .8), (.24, .1), (d, 0)], .9, .3, .4, F_ABIERTA)
    i = int(.19*SR); k = n-i; t = np.arange(k)/SR; x[i:] += (chasquidos(r, k/SR, 1, 900, 1300, 190)*1.5+banda(r.normal(0, 1, k), 800, 5000)*np.exp(-t*150)*2.2+golpe_grave(r, k/SR, 95, 45)*.9)[:k]*np.abs(x).max(); return remata(x, .9, 1.7)
def embiste(r):
    d = 1.5; n = int(SR*d); x = voz(r, d, [(0, 58), (.3, 92), (.9, 104), (d, 74)], [(0, 0), (.08, .7), (.5, 1), (1.1, .8), (d, 0)], 1, .5, .40, F_ABIERTA, [(0, .4), (.4, .9), (d, .6)])
    return remata(sala(r, x+banda(r.normal(0, 1, n), 300, 1500)*env([(0, 0), (.05, .8), (.25, .1), (d, 0)], n)*np.abs(x).max()*.5), .93, 2.1)
def impacto(r):
    d = .7; n = int(SR*d); t = np.arange(n)/SR; x = golpe_grave(r, d, 52, 12)*.8+banda(r.normal(0, 1, n), 90, 1100)*np.exp(-t*20)*2.6+chasquidos(r, d, 9, 500, 2600, 60)*.4; return remata(sala(r, x), .95, 2.4)
def herido(r):
    d = r.uniform(.55, .75); b = r.uniform(98, 118)
    return remata(sala(r, voz(r, d, [(0, b*.9), (.10, b*1.45), (d, b*.7)], [(0, 0), (.03, 1), (.25, .8), (d, 0)], .95, .35, .35, F_ABIERTA)), .88, 1.9)
def muere(r):
    d = 3.0; x = voz(r, d, [(0, 88), (.3, 122), (1.1, 84), (2.0, 52), (d, 33)], [(0, 0), (.06, 1), (.8, .85), (1.4, .5), (2.1, .42), (d, 0)], 1, .5, .48, F_ABIERTA, [(0, 1), (1.2, .8), (d, .15)]); i = int(2.05*SR); g = golpe_grave(r, .8, 44, 9); x[i:i+len(g)] += g*np.abs(x).max()*.9
    return remata(sala(r, x, .8, .7), .93, 2.0)
def descansa(r):  # ronquido hondo y suspiro
    d = 3.2; n = int(SR*d); x = voz(r, d, [(0, 27), (1.2, 31), (d, 25)], [(0, 0), (.4, .7), (1.2, 1), (1.45, 0), (d, 0)], .9, .5, .45, F_CERRADA)
    a = banda(r.normal(0, 1, n), 120, 640)*env([(0, 0), (1.6, 0), (1.9, .55), (2.4, .4), (d, 0)], n); return remata(x/np.abs(x).max()+a/np.abs(a).max()*.6, .55, 1.3)
def rasca(r):
    d = .5; n = int(SR*d); a = r.normal(0, 1, n); x = banda(a, 1300, 5200)*env([(0, 0), (.05, .8), (.28, 1), (.36, .1), (d, 0)], n)*(1+.7*lento(r, n, 170))+chasquidos(r, d, 6, 1800, 4500)*.35+banda(a, 250, 800)*env([(0, 0), (.1, .5), (.35, .1), (d, 0)], n)*.8
    return remata(x, .6, 1.3)

TODO = [("respiracion", respira, 3), ("paso", paso, 5), ("grunido", grunido, 4), ("rugido", rugido, 2), ("olfateo", olfatea, 2), ("embestida", embiste, 2), ("impacto", impacto, 2), ("zarpazo", araniazo, 3), ("mordisco", mordisco, 2),
        ("herido", herido, 3), ("muerte", muere, 1), ("descanso", descansa, 2), ("rascar", rasca, 3)]
if __name__ == "__main__":
    out = sys.argv[1]+"/sounds/quebrantacumbres"; os.makedirs(out, exist_ok=True)
    for s, (n, f, k) in enumerate(TODO):
        for i in range(k):
            x = f(np.random.default_rng(1000*s+i+5)); assert np.isfinite(x).all()
            subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-f", "f32le", "-ar", str(SR), "-ac", "1", "-i", "-", "-map_metadata", "-1", "-fflags", "+bitexact", "-flags:a", "+bitexact", "-c:a", "libvorbis", "-q:a", "4", "%s/%s%d.ogg" % (out, n, i+1)], input=x.astype("<f4").tobytes(), check=True)
