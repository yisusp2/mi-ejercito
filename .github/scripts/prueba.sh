#!/usr/bin/env bash
# Arranca un servidor, genera una ciudad y comprueba que no haya errores.
set -u
# Las descargas de recursos del juego fallan a veces: se reintentan antes de empezar
for _ in 1 2 3 4; do sh gradlew downloadAssets --no-daemon > /dev/null 2>&1 && break; sleep 5; done
mkdir -p run
echo "eula=true" > run/eula.txt
printf 'level-seed=12345\nonline-mode=false\nmax-tick-time=-1\nspawn-protection=0\n' > run/server.properties
mkfifo entrada
sh gradlew runServer --no-daemon --args="nogui" < entrada > servidor.log 2>&1 &
exec 3> entrada

esperar() { # texto segundos
  for _ in $(seq "$2"); do
    grep -q "$1" servidor.log && return 0
    grep -qE "BUILD FAILED|This crash report has been saved" servidor.log && return 1
    sleep 1
  done
  return 1
}
fallo() { echo "FALLO: $1"; tail -150 servidor.log; exit 1; }

# Un sitio cada vez, con un respiro para que el servidor descargue los chunks del anterior
sitio() {
  antes=$(grep -c 'SelfTest.*TERRENO' servidor.log)
  echo "execute positioned $1 run reino terreno" >&3
  for _ in $(seq 120); do [ "$(grep -c 'SelfTest.*TERRENO' servidor.log)" -gt "$antes" ] && break; sleep 1; done
  sleep 2
}

esperar 'Done (' 600 || fallo "el servidor no arranca"
sitio "0 90 0"
sitio "5000 90 0"
sitio "-9000 90 9000"
# Un glaciar, alta mar y un volcan de esa semilla
sitio "14457 90 -2989"
sitio "-9000 90 -9000"
sitio "13908 90 13847"
# Paisajes de esa semilla: circo, rio subterraneo, sima de lava, montana de colores, acantilado, arco, red de arcos,
# anillo, arco de valle, catedral, esqueleto, arboleda y dragos
for sitio in "2390 90 -1847" "-48 90 -1563" "1248 90 2475" "1826 90 965" "1320 90 -4080" "4688 90 3001" "3780 90 -5390" \
    "2183 90 -4662" "-2902 90 -1233" "2315 90 -329" "540 90 2049" "1752 90 2279" "-576 90 -2122"; do
  sitio "$sitio"
done
# La Cordillera de los Titanes: que el bioma se encuentre, que el comando la de y unos cuantos sitios suyos
echo "locate biome miejercito:cordillera_de_los_titanes" >&3
echo "reino titanes" >&3
for sitio in "2092 300 -2078" "1184 300 -1496" "2011 300 -1200" "2398 300 -2848" "1542 300 -3359" "2875 300 -2869" "674 300 -1165" "448 300 -2811" "183 300 -2173" "2609 300 -468"; do
  sitio "$sitio"
done
esperar 'TERRENO: .*TERRENO\|TERRENO' 300 || echo "say SIN TERRENO" >&3
echo "locate structure miejercito:reino" >&3
esperar 'nearest miejercito:reino is at' 300 || fallo "no se encuentra ninguna ciudad"
linea=$(grep 'nearest miejercito:reino is at' servidor.log | head -1)
echo "$linea"
x=$(echo "$linea" | sed -E 's/.*at \[(-?[0-9]+), [^,]+, (-?[0-9]+)\].*/\1/')
z=$(echo "$linea" | sed -E 's/.*at \[(-?[0-9]+), [^,]+, (-?[0-9]+)\].*/\2/')
echo "forceload add $((x-112)) $((z-112)) $((x+112)) $((z+112))" >&3
sleep 90
echo "say CIUDADANOS" >&3
echo "execute if entity @e[type=miejercito:ciudadano]" >&3
echo "say GUARDIAS" >&3
echo "execute if entity @e[type=miejercito:soldado]" >&3
echo "data get entity @e[type=miejercito:ciudadano,limit=1]" >&3
sleep 60
# Un arquero de muralla tiene que moverse: se anota su posicion varias veces
echo "tag @e[type=miejercito:soldado,nbt={Sentry:1b},limit=1,sort=random] add ronda" >&3
for _ in 1 2 3 4; do
  echo "data get entity @e[type=miejercito:soldado,tag=ronda,limit=1] Pos" >&3
  sleep 9
done
# La capital del primer territorio
for sitio in "832 70 832" "3392 70 832" "832 70 3392" "-1728 70 832" "3392 70 3392"; do
  echo "execute positioned $sitio run reino capital" >&3
done
esperar 'La capital de este territorio' 300 || fallo "ningun territorio tiene capital"
sleep 20
linea=$(grep 'La capital de este territorio' servidor.log | head -1)
echo "$linea"
x=$(echo "$linea" | sed -E 's/.*x=(-?[0-9]+) z=.*/\1/')
z=$(echo "$linea" | sed -E 's/.*z=(-?[0-9]+).*/\1/')
echo "forceload remove all" >&3
echo "forceload add $((x-120)) $((z-120)) $((x+120)) $((z+120))" >&3
sleep 100
echo "say REY" >&3
echo 'execute if entity @e[type=miejercito:ciudadano,nbt={NobleTitle:"Rey"}]' >&3
echo "say REINA" >&3
echo 'execute if entity @e[type=miejercito:ciudadano,nbt={NobleTitle:"Reina"}]' >&3
echo "say CACIQUE" >&3
echo 'execute if entity @e[type=miejercito:ciudadano,nbt={NobleTitle:"Cacique"}]' >&3
echo 'execute if entity @e[type=miejercito:ciudadano,nbt={NobleTitle:"Cacica"}]' >&3
echo "say TOTAL" >&3
echo "execute if entity @e[type=miejercito:ciudadano]" >&3
echo "execute if entity @e[type=miejercito:soldado]" >&3
sleep 10
echo "execute positioned $x 70 $z run reino caminos" >&3
esperar 'en el territorio' 300 || echo "say SIN CAMINOS" >&3
echo "forceload remove all" >&3
echo "forceload add -16 -48 64 176" >&3
sleep 15
echo "reino prueba_arco" >&3
sleep 40
echo "say ARCO (sin datos = diana abatida)" >&3
echo "data get entity @e[tag=diana_techo,limit=1] Health" >&3
echo "data get entity @e[tag=diana_lejos,limit=1] Health" >&3
sleep 5
echo "reino prueba_asedio 1" >&3
sleep 25
echo "reino prueba_asedio 2" >&3
sleep 8
echo "reino prueba_asedio 3" >&3
sleep 10
echo "reino prueba_asedio 4" >&3
sleep 5
echo "reino prueba_asedio 5" >&3
sleep 3
echo "save-all" >&3
echo "stop" >&3
esperar 'BUILD SUCCESSFUL' 300 || fallo "el servidor no se cierra bien"

# El mismo mundo, cerrado y vuelto a abrir
mv servidor.log servidor-nuevo.log
exec 3>&-
rm -f entrada; mkfifo entrada
sh gradlew runServer --no-daemon --args="nogui" < entrada > servidor.log 2>&1 &
exec 3> entrada
esperar 'Done (' 600 || fallo "el mundo no se vuelve a abrir"
echo "reino terreno" >&3
echo "execute positioned 5300 90 0 run reino terreno" >&3
echo "stop" >&3
esperar 'BUILD SUCCESSFUL' 300 || fallo "el mundo reabierto no se cierra bien"
echo "===== REABIERTO ====="
grep -E "SelfTest.*TERRENO|Done \\(" servidor.log | cut -c1-400
grep -nE "ERROR|Exception" servidor.log | head
cat run/world/serverconfig/miejercito-terreno.toml | grep -v "#" | head -30
mv servidor-nuevo.log servidor.log

# Otro servidor con el terreno clasico, para comparar tiempos y ver que la opcion funciona
mv servidor.log servidor-nuevo.log
exec 3>&-
rm -rf run/world entrada; mkfifo entrada
printf 'level-seed=12345\nlevel-type=miejercito\\:clasico\nonline-mode=false\nmax-tick-time=-1\nspawn-protection=0\n' > run/server.properties
sh gradlew runServer --no-daemon --args="nogui" < entrada > servidor.log 2>&1 &
exec 3> entrada
esperar 'Done (' 600 || fallo "el servidor clasico no arranca"
echo "reino terreno" >&3
echo "execute positioned 5000 90 0 run reino terreno" >&3
echo "execute positioned -9000 90 9000 run reino terreno" >&3
echo "locate structure miejercito:reino" >&3
esperar 'nearest miejercito:reino is at' 300 || fallo "no hay ciudades en el terreno clasico"
echo "stop" >&3
esperar 'BUILD SUCCESSFUL' 300 || fallo "el servidor clasico no se cierra bien"
echo "===== CLASICO ====="
grep -E "SelfTest.*TERRENO|nearest miejercito|Done \(" servidor.log | cut -c1-300
grep -nE "ERROR|Exception" servidor.log | head
mv servidor-nuevo.log servidor.log

echo "===== RESULTADO ====="
grep -E "entity data: \[-?[0-9]|nearest miejercito|La capital|arretera|CIUDADANOS|GUARDIAS|REY|REINA|CACIQUE|TOTAL|ARCO|SelfTest.*TERRENO|PAISAJE|itan|Done \(|ASEDIO|No entity was found|Can.t keep up|Test passed|Test failed|has the following entity data" servidor.log | cut -c1-600
echo "===== ERRORES ====="
grep -nE "ERROR|Exception|Parsing error|Couldn't (parse|load)|miejercito.*(WARN|rror)" servidor.log | head -60
grep -A12 -m5 -E "Exception" servidor.log | head -80
