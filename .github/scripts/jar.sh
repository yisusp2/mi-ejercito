#!/usr/bin/env bash
# El jar tal como se instala, solo, en un servidor Forge limpio: GeckoLib tiene que ir dentro y la prueba pedida (voragine, dragon o sociedad) tiene que pasar.
set -u
prueba=${1:-voragine}
marca=$(echo "$prueba" | tr a-z A-Z)
jar=$(realpath "$(ls jar/*.jar | head -1)")
unzip -l "$jar" | grep -i "jarjar"
mkdir -p servidor/mods && cd servidor
forge=1.20.1-47.4.0
curl -fsSL --retry 4 -o instalador.jar "https://maven.minecraftforge.net/net/minecraftforge/forge/$forge/forge-$forge-installer.jar" || exit 1
java -jar instalador.jar --installServer > instalar.log 2>&1 || { tail -50 instalar.log; exit 1; }
cp "$jar" mods/
echo "eula=true" > eula.txt
printf 'level-seed=12345\nonline-mode=false\nmax-tick-time=-1\ndifficulty=normal\n' > server.properties
mkfifo entrada
sh run.sh nogui < entrada > servidor.log 2>&1 &
exec 3> entrada
esperar() { for _ in $(seq "$2"); do grep -q "$1" servidor.log && return 0; grep -q "crash report has been saved\|Failed to start" servidor.log && return 1; sleep 1; done; return 1; }
fallo() { echo "FALLO: $1"; tail -80 servidor.log | cut -c1-300; exit 1; }
esperar 'Done (' 600 || fallo "el servidor no arranca"
echo "reino prueba_$prueba" >&3
esperar "$marca FIN" 1900 || fallo "la prueba no acaba en el jar instalado"
echo "stop" >&3
sleep 25
grep -iE "geckolib|$marca (bien|FALLO)" servidor.log | sed -E "s/^.*($marca)/\1/" | cut -c1-260
grep -nE "/ERROR|Exception" servidor.log | head
grep -q "$marca FALLO" servidor.log && { echo "FALLO: alguna prueba no pasa"; exit 1; }
exit 0
