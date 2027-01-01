"""Genera el proyecto de Blockbench desde cero.   python3 crear.py      (OJO: pisa lo que se haya retocado a mano en el .bbmodel)
Despues hay que pasar exportar.py para llevarlo al juego."""
import os
import forma as F, montaje as M, blockbench as B, animaciones as A
if __name__ == "__main__":
    P = F.piezas(); M.reparte(P); tex, luz = M.hornea(P); G = M.mallas(P); f = os.path.dirname(os.path.abspath(__file__))+"/devorador_abisal.bbmodel"
    B.escribe(f, F.HUESOS, G, A.todas(), tex, luz); print(os.path.getsize(f)//1024, "KB", sum(len(q) for _, _, q in G.values()), "caras")
