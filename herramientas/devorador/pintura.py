"""Texturas del Devorador Abisal a 16 pixeles por bloque: paletas cortas y escamas dibujadas sobre la propia superficie."""
import sys, os
import numpy as np
sys.path.append(os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "quebrantacumbres"))
from ruido import noise, cells
import forma as F

def hexa(t): return np.array([[int(c[i:i+2], 16) for i in (0, 2, 4)] for c in t.split()], float)
LOMO = hexa("0c131d 121d2b 1a2b3d 233a50 2e4a63 3c5d78 51768f")
FLANCO = hexa("121b26 1b2a38 27394a 344b5d 445e70 587486 708c9b")
VIENTRE = hexa("2b333a 3c464e 515c64 687279 7f898e 969f a2a9a9".replace("969f a2a9a9", "979fa1 b0b6b4"))
PLACA = hexa("0e1a28 18293c 243c54 325470 446b88 5b84a0 7ea1b5")
CARNE = hexa("2a1218 3e1a22 56262e 70353a 8a484a a36360")
HUESO = hexa("6d6250 8d8068 aa9d80 c4b998 dad1b2 ece6cf")
LUZ = np.array([92., 226, 214])

def rampa(pal, k, p, ruido=.5):
    """Elige el tono de la paleta; un poco de ruido mezcla los limites como en un dibujo a pixeles."""
    k = np.clip(k, 0, .9999)*len(pal)+(hash3(p)-.5)*ruido; return pal[np.clip(np.floor(k), 0, len(pal)-1).astype(int)]
def hash3(p): q = np.floor(p*16+.5); return (np.sin(q @ np.array([12.9898, 78.233, 37.719]))*43758.5453) % 1
def mezcla(a, b, t): return np.where((np.asarray(t) > .5)[:, None], b, a)

def escamas(s, t, ancho, largo):
    """Tejas solapadas: devuelve sombreado 0-1 y numero de escama. s crece hacia la cola."""
    f = np.floor(t/ancho); u = s/largo+.5*(f % 2); c = np.floor(u); x = u-c; y = (t/ancho-f)*2-1; borde = .98-.42*y*y           # contorno redondeado
    k = np.where(x > borde, c+1, c); d = np.where(x > borde, x-borde, x+1-borde+.0)
    luz = np.clip(.30+.75*d, 0, 1)*(1-.35*np.abs(y)**3); luz = np.where(d < .13, .05, luz); return luz, np.sin(k*17.3+f*91.7)*.5+.5

def piel(p, n, par, r):
    z, a = par[:, 0], par[:, 1]; s = -z*16; peri = 128*(np.interp(z, [-20, -14, -8, 0, 7], [.14, .36, .62, 1, .85])); t = a*128
    zona = noise(p, .55, 3, 2); gr = np.where(a > .62, 1.35, np.where(a > .30, 1.0, .8)); esc = np.where(gr > 1.2, 12., np.where(gr > .9, 8.5, 6.)); filas = np.where(gr > 1.2, 11.64, np.where(gr > .9, 8.53, 5.57))
    filas = filas*np.where(z < -11, 1.5, 1); e, q = escamas(s, t, filas, esc); g = noise(p, 1.5, 9, 2)
    k = .24+.42*e+.16*(q-.5)+.20*g; c = rampa(LOMO, k, p); f = rampa(FLANCO, k+.04, p); v = rampa(VIENTRE, .30+.48*e+.12*(q-.5)+.14*g, p)
    lim = a+zona*.10+(q-.5)*.05; c = mezcla(c, f, lim < .60); c = mezcla(c, v, lim < .30)
    # Franjas oscuras que bajan del lomo, rotas por las escamas
    b = np.sin(z*1.55+zona*2.6+np.sin(z*.6)*1.2)+(q-.5)*.5; fr = (b > .50) & (a+.10*(b-.5) > .44) & (z < 2.5); c = np.where(fr[:, None], c*.66, c)
    placas = (a < .13); pl = (s/15) % 1; c = np.where(placas[:, None], rampa(VIENTRE, .45+.28*pl-.45*(pl < .10)+.1*g, p), c)       # escudos anchos del vientre
    # Linea de puntos de luz en el costado, pequenos y salteados
    br = np.zeros((len(p), 3)); 
    for a0, paso, z0, z1 in ((.47, 1.55, -18, 1.5), (.335, 2.35, -12, .5)):
        i = np.round((z-z0)/paso); zc = z0+i*paso; ac = a0+.018*np.sin(i*2.1); d = np.hypot((z-zc)*16, (a-ac)*peri); on = (zc < z1) & (F.hash2(i, 4) > .22)
        nuc = on & (d < 1.35); hal = on & (d < 2.5) & ~nuc; c = np.where(nuc[:, None], LUZ*.85, np.where(hal[:, None], c*.6+LUZ*.16, c)); br = np.where(nuc[:, None], LUZ*.80, np.where(hal[:, None], LUZ*.16, br))
    return c, br

def craneo(p, n, par, r):
    z, a = par[:, 0], par[:, 1]; g = noise(p, 2.2, 5, 3); cz = cells(p*np.array([1, 1, .7]), 2.6, 8); junta = cz[:, 1]-cz[:, 0]; k = .46+.26*g+.10*np.clip(junta, 0, .6)+.12*(a-.5); k = np.where(junta < .09, k-.24, k)
    c = rampa(PLACA, k, p); c = mezcla(c, rampa(FLANCO, k+.08, p), a+g*.10 < .40)
    labio = a+g*.03 < .085; c = mezcla(c, rampa(VIENTRE, .30+.3*g, p), labio)
    oj = np.linalg.norm(p*[1, 1, 1]-F.OJO, axis=1); c = np.where((oj < .74)[:, None], rampa(LOMO, .10+.2*(oj-.4), p), c)
    nar = np.hypot((z-12.15)*1.0, (a-.60)*3.2) < .20; c = np.where(nar[:, None], LOMO[0]*.6, c)
    # Arrugas del hocico y cicatrices viejas
    ar = (np.sin(z*7.5+g*3+a*5) > .80) & (z > 8.6) & (a > .1) & (a < .55); c = np.where(ar[:, None], c*.72, c)
    for z0, a0, dz, da in ((9.6, .30, .9, .20), (9.95, .28, .9, .21), (6.0, .62, -.8, .16)):
        t = (z-z0)/dz; on = (t > 0) & (t < 1) & (np.abs(a-a0-da*t) < .012); c = np.where(on[:, None], VIENTRE[4]*.9, c)
    br = np.zeros((len(p), 3))
    for z0, a0 in ((7.0, .30), (7.55, .25), (8.15, .22), (8.75, .235), (9.3, .27), (10.4, .40), (11.1, .42)):
        d = np.hypot((z-z0)*16, (a-a0)*70); nu = d < 1.25; ha = (d < 2.3) & ~nu; c = np.where(nu[:, None], LUZ*.8, np.where(ha[:, None], c*.6+LUZ*.14, c)); br = np.where(nu[:, None], LUZ*.66, np.where(ha[:, None], LUZ*.12, br))
    return c, br

def quijada(p, n, par, r):
    z, a = par[:, 0], par[:, 1]; g = noise(p, 2.4, 15, 3); cz = cells(p, 2.9, 18); j = cz[:, 1]-cz[:, 0]; k = .44+.28*g; k = np.where(j < .10, k-.22, k); c = rampa(FLANCO, k, p); v = rampa(VIENTRE, k, p); c = mezcla(c, v, a+g*.12 > .46)
    c = mezcla(c, rampa(VIENTRE, .28+.3*g, p), a+g*.03 < .09); pli = (np.sin(p[:, 0]*9+g*2) > .72) & (a > .62) & (z < 9.5); return np.where(pli[:, None], c*.74, c), None
def boca(p, n, par, r):
    z, b = par[:, 0], par[:, 1]; g = noise(p, 3, 2, 2); k = .62+.25*g-.55*F.suave(-z, -8, -5); cr = np.sin(z*6.5+np.abs(b-1)*3) > .55; return np.where((cr & (b > .2))[:, None], rampa(CARNE, k, p)*.78, rampa(CARNE, k, p)), None
def lengua(p, n, par, r):
    z, b = par[:, 0], par[:, 1]; g = noise(p, 3.5, 4, 2); k = .58+.25*g-.50*F.suave(-z, -8, -5)+.22*(b > .62); c = rampa(CARNE, k, p); return np.where((b > .97)[:, None], c*.75, c), None
def mejilla(p, n, par, r): g = np.sin(par[:, 1]*26+noise(p, 3, 6)*2); return rampa(CARNE, .34+.20*g, p), None
def branquia(p, n, par, r):
    t, u = par[:, 0], par[:, 1]; g = noise(p, 3, 7, 2); k = .34+.30*u+.22*g; c = rampa(FLANCO, k, p); c = np.where((u > .86)[:, None], rampa(FLANCO, .80+.2*g, p), c); return np.where(((np.sin(t*40+u*4) > .8) & (u > .3) & (u < .86))[:, None], c*.8, c), None
def filamento(p, n, par, r): return rampa(CARNE, .10+.45*par[:, 1]+.25*(np.sin(par[:, 0]*80) > .2)+.1*noise(p, 4, 3), p), None
def espolon(p, n, par, r): return rampa(HUESO, .10+.62*par[:, 0]**1.3+.14*noise(p*[1, 1, .5], 5, 3), p)*np.array([.80, .84, .88]), None
def aleta(p, n, par, r):
    u, v = par[:, 0], par[:, 1]; rad = (v*r["n"]) % 1; rayo = np.abs(rad-.5) > .34; g = noise(p, 1.9, 23, 2); k = .50+.20*g-.30*u+.12*(u > .2)*np.sin(u*34+v*9)*.5
    c = rampa(FLANCO, k-.04, p); m = rampa(LOMO, k-.02-.10*(v > .7), p); c = np.where(rayo[:, None], c, m); borde = (u > .93) | (v > .955); c = np.where(borde[:, None], rampa(LOMO, .10+.1*g, p), c)
    man = noise(p, .9, 40, 2) > .30; return np.where((man & ~borde)[:, None], c*.74, c), None
def espina(p, n, par, r): return rampa(HUESO, .15+.55*par[:, 0]+.1*noise(p, 5, 3), p)*.86, None
def placa(p, n, par, r):
    S, T = par[:, 0], par[:, 1]; b = np.maximum(np.abs(S), np.abs(T)); g = noise(p, 2.6, 51, 3); k = .50+.26*g+.14*(1-b)+.10*(np.abs(T) < .1); k = np.where(b > .80, .70+.15*g, k); k = np.where(b > .93, .08, k); ani = np.sin(b*19+g*1.5) > .72; c = rampa(PLACA, k, p)
    return np.where((ani & (b < .78))[:, None], c*.80, c), None
def diente(p, n, par, r): u = par[:, 0]; return rampa(HUESO, .02+.95*F.suave(u, .02, .5)+.10*(np.sin(par[:, 1]*30) > .3)-.05, p, .9), None
def ojo(p, n, par, r):
    u, v = par[:, 0]*1.5, par[:, 1]*2*np.pi; x, y = np.sin(u)*np.cos(v), np.sin(u)*np.sin(v); d = np.hypot(x, y); pup = (x/.17)**2+(y/.62)**2; iris = np.clip(1-d/.95, 0, 1); rad = .5+.5*np.sin(v*11)
    c = np.stack([118+90*iris+20*rad, 176+60*iris+10*rad, 150+40*iris], 1)*(.55+.45*iris)[:, None]; c = np.where((d > .86)[:, None], LOMO[0], c); br = c*.50*(d < .86)[:, None]
    neg = pup < 1; c = np.where(neg[:, None], [4, 8, 12], c); br = np.where(neg[:, None], 0, br); bri = np.hypot(x+.34, y-.36) < .15; return np.where(bri[:, None], [214, 244, 240], c), np.where(bri[:, None], [120, 150, 148], br)
MAT = dict(piel=piel, craneo=craneo, quijada=quijada, boca=boca, lengua=lengua, mejilla=mejilla, branquia=branquia, filamento=filamento, aleta=aleta, espina=espina, espolon=espolon, placa=placa, diente=diente, ojo=ojo)
