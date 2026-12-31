"""Pinta los bloques del Abismo Eterno.   python3 texturas.py <carpeta assets/miejercito>"""
import sys, numpy as np
from PIL import Image

def ruido(r, n, paso):  # ruido suave que se repite por los bordes
    k = r.random((n//paso, n//paso)); y, x = np.mgrid[0:n, 0:n]/paso; i, j = y.astype(int), x.astype(int); a, b = y-i, x-j
    a, b = a*a*(3-2*a), b*b*(3-2*b); m = n//paso; g = lambda p, q: k[p % m, q % m]
    return (g(i, j)*(1-a)+g(i+1, j)*a)*(1-b)+(g(i, j+1)*(1-a)+g(i+1, j+1)*a)*b

def pinta(paleta, v, f):
    v = (v-v.min())/(v.max()-v.min()); q = np.minimum((v*len(paleta)).astype(int), len(paleta)-1)
    Image.fromarray(np.array(paleta, np.uint8)[q]).save(f)

base = sys.argv[1]+"/textures/block/"
r = np.random.default_rng(4)
capas = np.repeat(np.array([.1, .5, .62, .3, .75, .55, .2, .6, .8, .45, .15, .5, .7, .38, .6, .3])[:, None], 16, 1)
roca = .55*capas+.5*ruido(r, 16, 4)+.35*ruido(r, 16, 2)+.25*r.random((16, 16))
pinta([(18, 22, 31), (25, 31, 42), (32, 39, 53), (40, 49, 65), (50, 60, 78), (64, 76, 96)], roca, base+"roca_abisal.png")
sed = .5*ruido(r, 16, 4)+.3*ruido(r, 16, 2)+.75*r.random((16, 16))
pinta([(43, 46, 56), (51, 55, 66), (58, 63, 74), (66, 71, 82), (77, 82, 92)], sed, base+"sedimento_abisal.png")
