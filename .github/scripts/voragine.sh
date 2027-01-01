#!/usr/bin/env bash
# La Gran Voragine, y nada mas: su bateria de pruebas en un servidor, el mundo cerrado y vuelto a abrir, y fotos y vuelo en un cliente de verdad.
set -u
# Las descargas de recursos del juego fallan a veces: se reintentan antes de empezar
for _ in 1 2 3 4; do sh gradlew downloadAssets --no-daemon > /dev/null 2>&1 && break; sleep 5; done
mkdir -p run
echo "eula=true" > run/eula.txt
printf 'level-seed=12345\nonline-mode=false\nmax-tick-time=-1\nspawn-protection=0\ngamemode=creative\ndifficulty=normal\n' > run/server.properties
export MIEJERCITO_RUTA=voragine
fotos() {
pip install -q pillow 2>/dev/null || pip install -q --break-system-packages pillow
# Hojas de contactos dentro del propio registro, para poder verlas sin descargar nada
python3 - <<'PY'
import base64, glob, io, os
from PIL import Image, ImageDraw
files = sorted(glob.glob("run/screenshots/*.png"))
groups = {k: [f for f in files if os.path.basename(f)[0] == k[1]] for k in ("g1", "g2", "g3", "g4", "g5", "g6", "g7", "g8", "g9")}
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

servidor . voragine.log
echo "reino prueba_voragine" >&3
esperar 'VORAGINE FIN' ${ESPERA:-1900} voragine.log || fallo "la prueba de la voragine no termina" voragine.log
parar voragine.log
servidor . recarga.log
echo "reino prueba_voragine recargada" >&3
esperar 'VORAGINE FIN' 120 recarga.log || fallo "la recarga no termina" recarga.log
echo "forceload remove all" >&3
parar recarga.log
echo "===== VORAGINE ====="
cat voragine.log recarga.log | grep "VORAGINE" | sed -E 's/^.*VORAGINE/VORAGINE/' | cut -c1-1500
grep -nE "ERROR|Exception|Couldn't (parse|load)|geckolib.*WARN" voragine.log recarga.log | head -30
cat run/world/serverconfig/miejercito-gran-voragine.toml | grep "=" 

sudo apt-get update -qq && sudo apt-get install -y -qq xvfb libgl1-mesa-dri libglx-mesa0 libgl1 libxrandr2 libxinerama1 libxcursor1 libxi6 > /dev/null
mkdir -p run/saves && rm -rf run/saves/foto && mv run/world run/saves/foto
printf 'onboardAccessibility:false\nrenderDistance:11\nsimulationDistance:10\nguiScale:2\nmaxFps:60\ngraphicsMode:1\nenableVsync:false\ntutorialStep:none\npauseOnLostFocus:false\n' > run/options.txt
export ALSOFT_DRIVERS=null LIBGL_ALWAYS_SOFTWARE=1 GALLIUM_DRIVER=llvmpipe MIEJERCITO_FOTOS=true
timeout 2400 xvfb-run -a -s "-screen 0 1280x720x24" sh gradlew runClient --no-daemon --args="--quickPlaySingleplayer foto --width 1280 --height 720" > cliente.log 2>&1 &
esperar 'FOTOS FIN' 2400 cliente.log || fallo "el cliente no acaba las fotos" cliente.log
echo "===== FOTOS ====="
grep "FOTOS" cliente.log | sed -E 's/^.*FOTOS/FOTOS/' | cut -c1-300
grep -nE "ERROR|Exception|Missing sound|Unable to|geckolib.*WARN|Unable to find animation" cliente.log | head -30
fotos
cat voragine.log recarga.log cliente.log | grep -qE "VORAGINE FALLO" && { echo "FALLO: alguna prueba de la voragine no pasa"; exit 1; }
exit 0
