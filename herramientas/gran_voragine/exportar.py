"""Escribe los modelos, las texturas y las animaciones que lee el juego, y los proyectos de Blockbench.   python3 exportar.py <carpeta assets/miejercito>"""
import sys, os, importlib.util
import forma, montaje, animaciones                                           # primero los de aqui: el exportador del dragon los encuentra ya cargados
_s = importlib.util.spec_from_file_location("exporta_base", forma.AQUI+"/../dragon_sombrio/exportar.py"); X = importlib.util.module_from_spec(_s); _s.loader.exec_module(X); X.AQUI = forma.AQUI
X.ident = lambda *t: str(X.uuid.uuid5(X.uuid.NAMESPACE_URL, "miejercito/gran_voragine/"+"/".join(map(str, t))))
if __name__ == "__main__":
    b = sys.argv[1]
    for n, m in forma.todo().items():
        tex, _ = montaje.hornea(m, 1024 if n == "cabeza" else 512); X.saca(b, m, "gran_voragine_"+n, tex, animaciones.todas() if n == "cabeza" else [], "textures/entity/gran_voragine/%s.png" % n)
        if n != "cabeza": os.remove(b+"/animations/entity/gran_voragine_%s.animation.json" % n)
