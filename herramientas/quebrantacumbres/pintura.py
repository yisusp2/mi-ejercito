"""Pinta cada material a partir del punto 3D: asi el dibujo no se corta en las costuras."""
import numpy as np
import forma as F
from ruido import noise, cells

def mix(a, b, t): t = np.clip(t, 0, 1)[:, None]; return a*(1-t)+np.asarray(b, float)*t
def rampa(x, a, b): t = np.clip((x-a)/(b-a), 0, 1); return t*t*(3-2*t)

def oclusion(p, n, cual):
    f = {"cuerpo": F.cuerpo}.get(cual, lambda q: np.minimum(F.cabeza(q), np.minimum(F.mandibula(q), F.cuerpo(q))))
    o = np.zeros(len(p))
    for d, w in ((.02, 1.), (.05, .7), (.11, .45), (.2, .3)): o += w*np.clip((d-f(p+n*d))/d, 0, 1)
    return np.clip(1-o*.42, .25, 1)

def tono_pelo(y, z, r):
    """Gris arriba, pardo en los costados y casi negro abajo."""
    c = np.tile(np.array([[104., 97, 90]]), (len(y), 1)); k = y+(r-.5)*.30
    c = mix(c, [164, 159, 150], rampa(k, 1.02, 1.48)); c = mix(c, [86, 71, 57], rampa(-k, -1.05, -.72)); c = mix(c, [54, 45, 38], rampa(-k, -.66, -.30))
    return mix(c, [84, 74, 65], rampa(-z, .25, .75)*.6)

def hebras(p, fl, f, s):
    """Ruido estirado a lo largo del pelo."""
    q = p-fl*((p*fl).sum(1, keepdims=True))*.90
    return noise(q, f, s, 2)

def pelo(p, n, cual):
    from piezas import corriente, norm
    fl = corriente(p, cual != "cuerpo"); fl = norm(fl-n*(fl*n).sum(1, keepdims=True))
    h = hebras(p, fl, 95, 3)*.6+hebras(p, fl, 42, 4)*.5; m = noise(p, 9, 5, 2)
    return tono_pelo(p[:, 1], p[:, 2], .5+m*.5)*(.70+.26*h+.10*m)[:, None]

def relieve_piel(p):
    """Arrugas: surcos que cruzan frente y hocico, y grano fino."""
    w = np.stack([noise(p, 11, 40+i, 2) for i in range(3)], 1)*.028; q = p+w; x = np.abs(q[:, 0])
    a = np.sin((q[:, 1]*1.0+.55*x**1.2+q[:, 2]*.35)*190); b = np.sin((x*1.1-q[:, 1]*.45+q[:, 2]*.5)*150)
    morro = rampa(p[:, 2], 1.10, 1.20)*rampa(-p[:, 1], -1.19, -1.10)
    g = np.maximum(0, a)**.6*(1-.6*morro)+np.maximum(0, b)**.6*morro
    c = cells(p, 105, 9); return g*.62+np.clip((c[:, 1]-c[:, 0])*1.7, 0, 1)*.38

def con_luz(f, p, n, fuerza, e=.0022):
    """Sombreado del relieve fino, con luz desde arriba y delante."""
    from piezas import norm
    l = norm(np.array([[.25, 1., .45]])); l = l-n*(l*n).sum(1, keepdims=True)
    return np.clip((f(p-l*e)-f(p+l*e))*-fuerza, -1, 1)

def piel(p, n, cual):
    r = relieve_piel(p); m = noise(p, 7, 12, 3); s = con_luz(relieve_piel, p, n, .55)
    c = np.tile(np.array([[134., 127, 117]]), (len(p), 1)); c = mix(c, [164, 158, 148], .5+m*.9); c = mix(c, [58, 50, 45], (1-r)**2*.80)
    c = mix(c, [112, 84, 68], rampa(noise(p, 14, 77, 2), .15, .6)*.45)
    return c*(1+.30*s)[:, None]

def cara(p, n):
    q = F._abs(F.plano(p)); c = piel(p, n, "cabeza"); f = pelo(p, n, "cabeza"); b = noise(p, 26, 8, 2)*.035
    k = np.maximum(rampa(np.abs(p[:, 0])+b, .165, .215), np.maximum(rampa(-p[:, 2]+b, -1.055, -1.00), 0))
    k = np.maximum(k*(1-rampa(p[:, 2], 1.12, 1.16)), rampa(-p[:, 1]+b, -.99, -.96)*rampa(-p[:, 2], -1.16, -1.10))
    c = c*(1-k[:, None])+f*k[:, None]
    nariz = rampa(-F.elip(q, (0, 1.104, 1.40), (.066, .036, .042)), -.012, .004); g = cells(p, 150, 3)
    c = c*(1-nariz[:, None])+(np.array([[84., 73, 67]])*(.75+.6*np.clip(g[:, 1]-g[:, 0], 0, 1))[:, None])*nariz[:, None]
    ojo = np.linalg.norm(p*np.array([1., 1, 1])-np.c_[np.sign(p[:, 0])*F.OJO[0], np.full(len(p), F.OJO[1]), np.full(len(p), F.OJO[2])], axis=1)
    c = mix(c, [30, 23, 20], 1-rampa(ojo, .034, .062))
    # brasa: la piel alrededor del ojo recoge su luz
    c = mix(c, [170, 82, 30], (1-rampa(ojo, .036, .048))*.35)
    boca = rampa(-F.boca(q), -.012, .002)*rampa(-n[:, 1], .1, .5); boca = np.maximum(boca, rampa(-F.boca(q), -.004, .004))
    carne = np.array([[112., 40, 36]])*(.8+.35*noise(p, 60, 2, 2))[:, None]*(1-.55*rampa(-p[:, 2], -1.22, -1.08))[:, None]
    c = c*(1-boca[:, None])+carne*boca[:, None]
    labio = rampa(-F.boca(q), -.026, -.010)*(1-boca); c = mix(c, [44, 30, 29], labio*.85)
    hueco = rampa(-F.elip(q, (.036, 1.094, 1.412), (.017, .013, .024)), -.012, 0); return mix(c, [14, 10, 10], hueco)

def mandibula(p, n):
    q = F._abs(F.plano(p)); c = piel(p, n, "mandibula"); f = pelo(p, n, "mandibula")
    k = rampa(-p[:, 1]+noise(p, 26, 8, 2)*.02, -.925, -.905)
    c = c*(1-k[:, None])+f*k[:, None]
    d = F.caja(q, (0, .985, 1.20), (.038, .022, .125), .016); boca = np.maximum(rampa(-d, -.010, .001), rampa(n[:, 1], .5, .9)*rampa(p[:, 1], .945, .955)*rampa(-d, -.02, -.008))
    c = mix(c, [44, 30, 29], rampa(-d, -.024, -.012)*.9)
    return c*(1-boca[:, None])+np.array([[108., 38, 35]])*(.8+.3*noise(p, 60, 2, 2))[:, None]*boca[:, None]

def cuerpo(p, n):
    f = pelo(p, n, "cuerpo"); s = piel(p, n, "cuerpo")*np.array([[.62, .58, .55]]); g = cells(p, 62, 4)
    esc = np.clip((g[:, 1]-g[:, 0])*2.2, 0, 1); s = s*(.62+.5*esc)[:, None]                # pie: piel gruesa y escamosa
    k = rampa(-p[:, 1]+noise(p, 16, 2, 2)*.05, -.30, -.17)
    c = f*(1-k[:, None])+s*k[:, None]
    return mix(c, [34, 29, 27], rampa(-p[:, 1], -.035, -.012)*.8)

def _roca(p): 
    c = cells(p+noise(p, 20, 60, 2)[:, None]*.018, 8.5, 31); g = np.clip((c[:, 1]-c[:, 0])*9, 0, 1)
    return g, noise(p, 34, 70, 4), noise(p, 120, 71, 2)

def roca(p, n, canto):
    g, a, b = _roca(p); est = noise(p*np.array([1., 5, 1]), 13, 80, 3)
    c = np.tile(np.array([[104., 101, 97]]), (len(p), 1)); c = mix(c, [134, 131, 125], .5+a*1.2); c = mix(c, [86, 82, 79], rampa(est, .05, .5)*.7)
    c = mix(c, [131, 118, 92], rampa(noise(p, 17, 90, 2), .22, .55)*.55)                     # liquen y oxido
    c = c*(.93+.17*b)[:, None]; c = mix(c, [136, 92, 52], (1-g)*.55); c = mix(c, [40, 34, 31], rampa(1-g, .55, .95))   # grieta con fondo ocre
    return mix(c, [168, 164, 156], rampa(canto, .4, 1)*.40)

def cuerno(p, n, u):
    s = np.sin(u*95+noise(p, 16, 3, 2)*3.2); g, a, b = _roca(p*1.3); v = noise(p, 55, 14, 3)
    c = np.tile(np.array([[104., 99, 92]]), (len(p), 1)); c = mix(c, [132, 126, 114], u*1.1); c = mix(c, [60, 54, 49], rampa(s, .35, .95)*.75)
    c = mix(c, [152, 146, 133], rampa(-s, .5, 1)*.45); c = mix(c, [52, 45, 41], (1-g)*.45); c = mix(c, [48, 43, 40], rampa(u, .80, 1)*.75); return c*(.88+.28*v)[:, None]

def mechon(ancho, alto, k):
    """Un mechon: hebras que se juntan y se abren, con la punta deshilachada. Gris, el color va en los vertices."""
    r = np.random.default_rng(100+k); img = np.zeros((alto, ancho, 4)); prof = np.full((alto, ancho), -1.)
    y = np.arange(alto)/alto
    for h in range(46):
        x0 = r.uniform(.10, .90); fin = r.uniform(.60, 1.0)-abs(x0-.5)*.45*(r.random()); xf = .5+(x0-.5)*r.uniform(.15, .75)+r.normal(0, .05); z = r.random()
        on = r.uniform(0, 6.3); am = r.uniform(.01, .045); cen = x0*(1-y**1.4)+xf*y**1.4+am*np.sin(y*r.uniform(4, 9)+on)*np.minimum(y*3, 1)
        an = r.uniform(.050, .10)*np.clip((fin-y)/.35, 0, 1)**.7
        for j in range(alto):
            if y[j] > fin: break
            a, b = (cen[j]-an[j])*ancho, (cen[j]+an[j])*ancho
            for i in range(max(0, int(a)), min(ancho, int(b)+1)):
                t = ((i+.5)/ancho-cen[j])/max(an[j], .5/ancho)
                if abs(t) > 1 or z*.6-abs(t)*.3 < prof[j, i]: continue
                prof[j, i] = z*.6-abs(t)*.3; l = (150+85*z)*(1-.38*abs(t)-.12*(t > 0))*(.52+.50*min(1, y[j]*1.7+.05))
                img[j, i] = (l, l*.985, l*.96, 255)
    base = y < .10
    img[base] = np.where(img[base][..., 3:] > 0, img[base], np.array([62, 60, 58, 255.]))
    # colorea lo transparente con su vecino para que no salgan bordes negros
    from scipy.ndimage import distance_transform_edt as edt
    v = img[..., 3] == 0; i = edt(v, return_distances=False, return_indices=True); img[..., :3] = img[i[0], i[1], :3]
    return img
