#!/usr/bin/env bash
# La criatura: primero su bateria de pruebas en un servidor, y luego un cliente de verdad (sin pantalla) que hace fotos.
set -u
# Las descargas de recursos del juego fallan a veces: se reintentan antes de empezar
for _ in 1 2 3 4; do sh gradlew downloadAssets --no-daemon > /dev/null 2>&1 && break; sleep 5; done
mkdir -p run
echo "eula=true" > run/eula.txt
printf 'level-seed=12345\nonline-mode=false\nmax-tick-time=-1\nspawn-protection=0\ngamemode=creative\ndifficulty=normal\n' > run/server.properties
mkfifo entrada
sh gradlew runServer --no-daemon --args="nogui" < entrada > bestia.log 2>&1 &
exec 3> entrada
fotos() {
pip install -q pillow 2>/dev/null || pip install -q --break-system-packages pillow
# Hojas de contactos dentro del propio registro, para poder verlas sin descargar nada
python3 - <<'PY'
import base64, glob, io, os
from PIL import Image, ImageDraw
files = sorted(glob.glob("run/screenshots/*.png"))
groups = {"retratos": [f for f in files if os.path.basename(f)[0] in "01"], "vida": [f for f in files if os.path.basename(f)[0] in "24"], "pelea": [f for f in files if os.path.basename(f)[0] == "3"]}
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
esperar 'Done (' 700 bestia.log || fallo "el servidor no arranca" bestia.log
echo "forceload add -16 -16 144 48" >&3
sleep 12
echo "execute positioned 0 100 0 run reino prueba_bestia" >&3
esperar 'BESTIA FIN' 200 bestia.log || fallo "la prueba de la criatura no termina" bestia.log
echo "forceload remove all" >&3
for sitio in "2011 300 -1200" "2875 300 -2869" "1542 300 -3359" "5000 90 0"; do
  set -- $sitio
  echo "forceload add $(($1-70)) $(($3-70)) $(($1+70)) $(($3+70))" >&3
  sleep 25
  echo "execute positioned $sitio run reino prueba_bestia sitios" >&3
  sleep 2
  echo "forceload remove all" >&3
done
echo "stop" >&3
esperar 'BUILD SUCCESSFUL' 300 bestia.log || fallo "el servidor no se cierra bien" bestia.log
echo "===== BESTIA ====="
tail -25 bestia.log | cut -c1-300
grep "BESTIA" bestia.log | sed -E 's/^.*BESTIA/BESTIA/' | cut -c1-2500
grep -nE "ERROR|Exception|Couldn't (parse|load)" bestia.log | head -40
grep -q "apunta a hostil true" bestia.log && fallo "ataca a otra criatura hostil" bestia.log

sudo apt-get update -qq && sudo apt-get install -y -qq xvfb libgl1-mesa-dri libglx-mesa0 libgl1 libxrandr2 libxinerama1 libxcursor1 libxi6 > /dev/null
mkdir -p run/saves && mv run/world run/saves/foto
printf 'onboardAccessibility:false\nrenderDistance:8\nsimulationDistance:6\nguiScale:2\nmaxFps:60\ngraphicsMode:1\nenableVsync:false\ntutorialStep:none\npauseOnLostFocus:false\n' > run/options.txt
export LIBGL_ALWAYS_SOFTWARE=1 GALLIUM_DRIVER=llvmpipe MIEJERCITO_FOTOS=true
timeout 1500 xvfb-run -a -s "-screen 0 1280x720x24" sh gradlew runClient --no-daemon --args="--quickPlaySingleplayer foto --width 1280 --height 720" > cliente.log 2>&1 &
esperar 'FOTOS FIN' 1500 cliente.log || fallo "el cliente no acaba las fotos" cliente.log
echo "===== FOTOS ====="
grep "FOTOS" cliente.log | sed -E 's/^.*FOTOS/FOTOS/' | cut -c1-400
grep -nE "ERROR|Exception|Missing sound|Unable to|miejercito.*WARN" cliente.log | head -40
ls run/screenshots | wc -l
fotos
