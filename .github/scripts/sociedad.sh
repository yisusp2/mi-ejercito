#!/usr/bin/env bash
# Conversaciones, voces, razas y familias, y nada mas: bateria en un servidor, el mismo mundo reabierto, y un cliente de verdad con fotos y sonido grabado.
set -u
for _ in 1 2 3 4; do sh gradlew downloadAssets --no-daemon > /dev/null 2>&1 && break; sleep 5; done
mkdir -p run
echo "eula=true" > run/eula.txt
printf 'level-seed=12345\nonline-mode=false\nmax-tick-time=-1\nspawn-protection=0\ngamemode=creative\ndifficulty=peaceful\nspawn-monsters=false\n' > run/server.properties
export MIEJERCITO_RUTA=sociedad
fotos() {
pip install -q pillow 2>/dev/null || pip install -q --break-system-packages pillow
# Hojas de contactos dentro del propio registro, para poder verlas sin descargar nada
python3 - <<'PY'
import base64, glob, io, os
from PIL import Image, ImageDraw
files = sorted(glob.glob("run/screenshots/*.png"))
groups = {"s" + d: [f for f in files if os.path.basename(f)[0] == d] for d in "12345678"}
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

servidor . sociedad.log
echo "reino prueba_sociedad" >&3
esperar 'SOCIEDAD FIN' 600 sociedad.log || fallo "la prueba no termina" sociedad.log
parar sociedad.log
# El mismo mundo, cerrado y vuelto a abrir
servidor . recarga.log
echo "reino prueba_sociedad recargada" >&3
esperar 'SOCIEDAD FIN' 120 recarga.log || fallo "la recarga no termina" recarga.log
parar recarga.log
echo "===== SOCIEDAD ====="
cat sociedad.log recarga.log | grep -E "SOCIEDAD|Conversaciones:|Textos de conv" | sed -E 's/^.*(SOCIEDAD|Conversaciones:|Textos)/\1/' | cut -c1-900
grep -nE "ERROR|Exception|Couldn't (parse|load)" sociedad.log recarga.log | head -30
cat run/world/serverconfig/miejercito-sociedad.toml

sudo apt-get update -qq && sudo apt-get install -y -qq xvfb libgl1-mesa-dri libglx-mesa0 libgl1 libxrandr2 libxinerama1 libxcursor1 libxi6 > /dev/null
mkdir -p run/saves && rm -rf run/saves/foto && mv run/world run/saves/foto
printf 'onboardAccessibility:false\nrenderDistance:6\nsimulationDistance:5\nguiScale:2\nmaxFps:60\ngraphicsMode:1\nenableVsync:false\ntutorialStep:none\npauseOnLostFocus:false\nsoundCategory_music:0.0\nsoundCategory_ambient:0.0\nsoundCategory_weather:0.0\n' > run/options.txt
# OpenAL escribe en un archivo lo que sonaria por los altavoces
printf '[general]\ndrivers = wave\n[wave]\nfile = %s/juego.wav\n' "$PWD" > alsoft.conf
export ALSOFT_CONF=$PWD/alsoft.conf ALSOFT_DRIVERS=wave
export LIBGL_ALWAYS_SOFTWARE=1 GALLIUM_DRIVER=llvmpipe MIEJERCITO_FOTOS=true
timeout 1500 xvfb-run -a -s "-screen 0 1280x720x24" sh gradlew runClient --no-daemon --args="--quickPlaySingleplayer foto --width 1280 --height 720" > cliente.log 2>&1 &
esperar 'FOTOS FIN' 1500 cliente.log || fallo "el cliente no acaba las fotos" cliente.log
sleep 12
echo "===== FOTOS ====="
grep -E "FOTOS|VOZ" cliente.log | sed -E 's/^.*(FOTOS|VOZ)/\1/' | cut -c1-300
grep -nE "ERROR|Exception|Missing sound|Unable to|OpenAL|Sound engine" cliente.log | head -30
ls -la juego.wav
pip install -q sherpa-onnx numpy soundfile scipy 2>/dev/null || pip install -q --break-system-packages sherpa-onnx numpy soundfile scipy
curl -fsSL --retry 3 https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-whisper-small.tar.bz2 | tar xj
python3 herramientas/voces/escucha.py juego.wav cliente.log sherpa-onnx-whisper-small
fotos
grep -q "SOCIEDAD FALLO" sociedad.log recarga.log && { echo "FALLO: alguna prueba no pasa"; exit 1; }
exit 0
