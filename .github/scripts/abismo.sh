#!/usr/bin/env bash
# El Abismo Eterno: comprobaciones en un servidor, un mundo de la version anterior, y fotos a distintas profundidades.
set -u
# Las descargas de recursos del juego fallan a veces: se reintentan antes de empezar
for _ in 1 2 3 4; do sh gradlew downloadAssets --no-daemon > /dev/null 2>&1 && break; sleep 5; done
mkdir -p run
echo "eula=true" > run/eula.txt
printf 'level-seed=12345\nonline-mode=false\nmax-tick-time=-1\nspawn-protection=0\ngamemode=creative\ndifficulty=peaceful\n' > run/server.properties
export MIEJERCITO_RUTA=abismo
fotos() {
pip install -q pillow 2>/dev/null || pip install -q --break-system-packages pillow
# Hojas de contactos dentro del propio registro, para poder verlas sin descargar nada
python3 - <<'PY'
import base64, glob, io, os
from PIL import Image, ImageDraw
files = sorted(glob.glob("run/screenshots/*.png"))
groups = {"baja": [f for f in files if os.path.basename(f)[0] in "012" and os.environ.get("MIEJERCITO_RUTA")], "sitios": [f for f in files if os.path.basename(f)[0] == "3" and os.environ.get("MIEJERCITO_RUTA")]} if os.environ.get("MIEJERCITO_RUTA") else {"retratos": [f for f in files if os.path.basename(f)[0] in "01"], "vida": [f for f in files if os.path.basename(f)[0] in "24"], "pelea": [f for f in files if os.path.basename(f)[0] == "3"]}
for name, group in groups.items():
    for n in range(0, len(group), 6):
        part = group[n:n + 6]
        w, h = 960, 540
        sheet = Image.new("RGB", (w * 2, h * ((len(part) + 1) // 2)))
        for i, f in enumerate(part):
            m = Image.open(f).convert("RGB").resize((w, h), Image.LANCZOS)
            ImageDraw.Draw(m).text((8, 6), os.path.basename(f), fill=(255, 255, 0))
            sheet.paste(m, (i % 2 * w, i // 2 * h))
        out = io.BytesIO()
        sheet.save(out, "JPEG", quality=84)
        text = base64.b64encode(out.getvalue()).decode()
        for i in range(0, len(text), 8000):
            print("FOTO64", f"{name}{n // 6}", text[i:i + 8000])
PY
}
esperar() { # texto segundos archivo
  for _ in $(seq "$2"); do
    grep -q "$1" "$3" && return 0
    grep -qE "BUILD FAILED|This crash report has been saved" "$3" && return 1
    sleep 1
  done
  return 1
}
fallo() { echo "FALLO: $1"; fotos; for f in run/crash-reports/*.txt; do [ -f "$f" ] && head -60 "$f"; done; grep -v "narrator\|flite" "$2" | tail -60 | cut -c1-400; exit 1; }

servidor() { # carpeta registro
  rm -f entrada; mkfifo entrada
  (cd "$1" && sh gradlew runServer --no-daemon --args="nogui") < entrada > "$2" 2>&1 &
  exec 3> entrada
  esperar 'Done (' 700 "$2" || fallo "el servidor no arranca" "$2"
}
parar() { echo "stop" >&3; esperar 'BUILD SUCCESSFUL' 300 "$1" || fallo "el servidor no se cierra bien" "$1"; exec 3>&-; }

servidor . abismo.log
echo "locate biome miejercito:abismo_eterno" >&3
echo "reino abismo" >&3
echo "reino prueba_abismo" >&3
esperar 'ABISMO FIN' 400 abismo.log || fallo "la prueba del Abismo no termina" abismo.log
parar abismo.log
echo "===== ABISMO ====="
grep -E "ABISMO|Abismo|abismo_eterno|profundidad\)" abismo.log | sed -E 's/^\[[^]]*\] //' | cut -c1-1500
grep -nE "ERROR|Exception|Couldn't (parse|load)" abismo.log | head -30
grep -oE "ABISMO [a-z]+ en .*aire [1-9][0-9]*" abismo.log && AIRE=1
mv run/world mundo_nuevo

# Un mundo hecho con la version anterior tiene que seguir igual
git worktree add -q viejo 2ad4a98 && mkdir -p viejo/run && cp run/eula.txt run/server.properties viejo/run/
servidor viejo viejo.log
echo "forceload add -64 -64 64 64" >&3; sleep 25; echo "save-all flush" >&3; sleep 5
parar viejo.log
mv viejo/run/world run/world; git worktree remove --force viejo
servidor . antiguo.log
echo "forceload add 80 -64 200 64" >&3; sleep 25
echo "reino terreno" >&3
echo "reino prueba_abismo" >&3
esperar 'ABISMO FIN' 200 antiguo.log || fallo "el mundo antiguo falla" antiguo.log
parar antiguo.log
echo "===== MUNDO ANTIGUO ====="
grep -E "ABISMO|SelfTest.*TERRENO" antiguo.log | sed -E 's/^\[[^]]*\] //' | cut -c1-900
grep -nE "ERROR|Exception|WARN.*(chunk|height)" antiguo.log | head -20

sudo apt-get update -qq && sudo apt-get install -y -qq xvfb libgl1-mesa-dri libglx-mesa0 libgl1 libxrandr2 libxinerama1 libxcursor1 libxi6 > /dev/null
mkdir -p run/saves && rm -rf run/saves/foto && mv mundo_nuevo run/saves/foto
printf 'onboardAccessibility:false\nrenderDistance:9\nsimulationDistance:5\nguiScale:2\nmaxFps:60\ngraphicsMode:1\nenableVsync:false\ntutorialStep:none\npauseOnLostFocus:false\n' > run/options.txt
export LIBGL_ALWAYS_SOFTWARE=1 GALLIUM_DRIVER=llvmpipe MIEJERCITO_FOTOS=true
timeout 1500 xvfb-run -a -s "-screen 0 1280x720x24" sh gradlew runClient --no-daemon --args="--quickPlaySingleplayer foto --width 1280 --height 720" > cliente.log 2>&1 &
esperar 'FOTOS FIN' 1500 cliente.log || fallo "el cliente no acaba las fotos" cliente.log
echo "===== FOTOS ====="
grep "FOTOS" cliente.log | sed -E 's/^.*FOTOS/FOTOS/' | cut -c1-300
grep -nE "ERROR|Exception" cliente.log | head -20
fotos
[ -z "${AIRE:-}" ] || { echo "FALLO: hay aire bajo el mar"; exit 1; }
