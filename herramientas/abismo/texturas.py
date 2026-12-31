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
# Grano fino y manchas irregulares, sin franjas: asi no se nota la repeticion entre bloques
roca = .22*ruido(r, 16, 4)+.35*ruido(r, 16, 2)+.75*r.random((16, 16))
roca = .6*roca+.2*np.roll(roca, 1, 1)+.2*np.roll(roca, (1, 1), (0, 1))
pinta([(36, 43, 57), (42, 50, 65), (48, 57, 74), (55, 65, 83), (63, 74, 93), (74, 86, 107)], roca, base+"roca_abisal.png")
sed = .5*ruido(r, 16, 4)+.3*ruido(r, 16, 2)+.75*r.random((16, 16))
pinta([(66, 71, 82), (76, 82, 94), (86, 92, 104), (97, 103, 114), (111, 117, 127)], sed, base+"sedimento_abisal.png")
