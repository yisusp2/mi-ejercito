#!/usr/bin/env bash
# Servidor Forge de produccion con el jar del mod, Iron's Spells y sus dependencias.
set -u
jar=$(ls jar/*.jar | head -1); jar=$(realpath "$jar")
mkdir -p servidor/mods && cd servidor
forge=1.20.1-47.4.0
curl -fsSL -o instalador.jar "https://maven.minecraftforge.net/net/minecraftforge/forge/$forge/forge-$forge-installer.jar" || exit 1
java -jar instalador.jar --installServer > instalar.log 2>&1 || { tail -50 instalar.log; exit 1; }
cp "$jar" mods/
python3 - <<'PY' || exit 1
import json, urllib.parse, urllib.request
def get(url):
    return urllib.request.urlopen(urllib.request.Request(url, headers={"User-Agent": "yisusp2/mi-ejercito CI"}))
query = urllib.parse.urlencode({"loaders": '["forge"]', "game_versions": '["1.20.1"]'})
# Versiones publicadas que no arrancan ni sin este mod (a irons_lib 2.5.1 le falta el refmap de sus mixins)
broken = {"irons_lib-1.20.1-2.5.1.jar"}
pending, seen = ["irons-spells-n-spellbooks", "geckolib", "curios", "caelus", "playeranimator"], set()
while pending:
    project = pending.pop(0)
    info = json.load(get("https://api.modrinth.com/v2/project/" + project))
    if info["id"] in seen:
        continue
    seen.add(info["id"])
    version = next(v for v in json.load(get(f"https://api.modrinth.com/v2/project/{info['id']}/version?{query}"))
                   if not any(f["filename"] in broken for f in v["files"]))
    file = next((f for f in version["files"] if f["primary"]), version["files"][0])
    print("descargado", file["filename"])
    open("mods/" + file["filename"], "wb").write(get(file["url"]).read())
    pending += [d["project_id"] for d in version["dependencies"] if d["dependency_type"] == "required" and d["project_id"]]
# Muebles, ventanas, vallas y lamparas
for project in ["terrablender", "lithostitched", "macaws-windows", "macaws-fences-and-walls", "macaws-lights-and-lamps"]:
    version = json.load(get(f"https://api.modrinth.com/v2/project/{project}/version?{query}"))[0]
    file = next((f for f in version["files"] if f["primary"]), version["files"][0])
    print("descargado", file["filename"])
    open("mods/" + file["filename"], "wb").write(get(file["url"]).read())
for name, number, file in [("refurbished-furniture-897116", 7110922, "refurbished-furniture-897116"),
                           ("framework-549225", 6531428, "framework-549225")]:
    url = f"https://cursemaven.com/curse/maven/{name}/{number}/{file}-{number}.jar"
    print("descargado", file)
    open(f"mods/{file}.jar", "wb").write(get(url).read())
PY
echo "eula=true" > eula.txt
printf 'level-seed=12345\nonline-mode=false\nmax-tick-time=-1\nspawn-protection=0\n' > server.properties
mkfifo entrada
bash run.sh nogui < entrada > servidor.log 2>&1 &
pid=$!
exec 3> entrada

esperar() { # texto segundos
  for _ in $(seq "$2"); do
    grep -q "$1" servidor.log && return 0
    grep -q "This crash report has been saved" servidor.log && return 1
    kill -0 $pid 2>/dev/null || return 1
    sleep 1
  done
  return 1
}
fallo() { echo "FALLO: $1"; grep -m3 -B5 -A60 -E "Exception|Missing or unsupported" servidor.log; tail -80 servidor.log; exit 1; }

esperar 'Done (' 600 || fallo "el servidor no arranca"
echo "forceload add -48 -48 80 80" >&3
sleep 20
echo "execute positioned 0 100 0 run reino prueba_magia" >&3
esperar 'PRUEBA MAGIA' 300 || fallo "la prueba de magia no termina"
# Deja que proyectiles, invocaciones y objetos hagan sus ticks
sleep 120
echo "execute if entity @e[type=miejercito:soldado]" >&3
echo 'data get entity @e[type=miejercito:soldado,tag=pergamino,limit=1] HandItems' >&3
echo 'data get entity @e[type=miejercito:soldado,tag=mochila,limit=1] Backpack' >&3
sleep 10
echo "reino prueba_muebles" >&3
esperar 'PRUEBA MUEBLES:' 300 || fallo "la prueba de muebles no termina"
# La capital del primer territorio, con los mods de decoracion puestos
# (no todos los territorios tienen: alguno es todo mar o alta montana)
for sitio in "832 70 832" "3392 70 832" "832 70 3392" "-1728 70 832" "3392 70 3392"; do
  echo "execute positioned $sitio run reino capital" >&3
done
esperar 'La capital de este territorio' 300 || fallo "no hay capital"
linea=$(grep 'La capital de este territorio' servidor.log | head -1)
echo "$linea"
x=$(echo "$linea" | sed -E 's/.*x=(-?[0-9]+) z=.*/\1/')
z=$(echo "$linea" | sed -E 's/.*z=(-?[0-9]+).*/\1/')
echo "forceload remove all" >&3
echo "forceload add $((x-120)) $((z-120)) $((x+120)) $((z+120))" >&3
sleep 150
echo "execute positioned $x 90 $z run reino contar_muebles" >&3
esperar 'PRUEBA CIUDAD:' 300 || fallo "no se pudo contar la ciudad"
# El bioma propio tiene que convivir con TerraBlender
echo "forceload remove all" >&3
echo "locate biome miejercito:cordillera_de_los_titanes" >&3
echo "execute positioned 2875 300 -2869 run reino terreno" >&3
esperar 'SelfTest.*TERRENO: .*cordillera_de_los_titanes' 300 || fallo "el bioma no sale con TerraBlender"
echo "stop" >&3
for _ in $(seq 120); do kill -0 $pid 2>/dev/null || break; sleep 1; done
ls crash-reports 2>/dev/null && fallo "hubo un crasheo"
grep -q 'Stopping the server' servidor.log || fallo "el servidor no llego a cerrarse"

echo "===== RESULTADO ====="
grep -m5 'PRUEBA CIUDAD tipos' servidor.log | cut -c1-6000
grep -E "nearest miejercito|PAISAJE" servidor.log | cut -c1-300
grep -E "PRUEBA (MAGIA|MUEBLES|CIUDAD|perg|invocacion|hechizo.*no se)|Test passed|Test failed|entity data|No entity was found" servidor.log | sed -E 's/^.*\]: //' | cut -c1-200
grep -q 'entity data: .*irons_spellbooks:scroll' servidor.log && fallo "el mago no gasto su pergamino"
grep -q 'entity data: \[\]' servidor.log || fallo "el soldado no uso el pergamino de su mochila"
echo "===== AVISOS DE MAGIA ====="
grep -A8 -m6 "Error al usar Iron\|No se pudo leer Curios" servidor.log | head -80
echo "===== ERRORES ====="
grep -nE "/ERROR\]|Exception" servidor.log | head -40
