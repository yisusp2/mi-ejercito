# Mi Ejercito y Reinos (Forge 1.20.1) - version 8.0.0

## Conseguir el .jar
**Con GitHub:** pestaña *Actions*, abre la ultima ejecucion y descarga `miejercito-jar`.
**En tu PC** (Java 17 JDK e internet): `gradlew.bat build` (Windows) o `sh gradlew build`. Queda en `build/libs/`.
Copialo a `.minecraft/mods` (Forge 1.20.1, 47.x).

**El Abismo Eterno necesita un mundo nuevo**, porque el mundo baja hasta y=-1024. Los creados con la 6.0 o la 6.1 se abren y siguen
generando el mismo terreno, sin el Abismo. En uno creado con la 5.0, 5.1 o 5.2 habria cortes entre lo ya explorado y lo nuevo. Los mundos anteriores a la 5.0 siguen con el terreno de Minecraft, sin cambios.

## Tu ejercito
Sus objetos estan en la pestaña del creativo "Mi Ejército y Reino" y en el libro de recetas.

| Objeto | Para que | Como se consigue |
|---|---|---|
| Contrato de recluta | Clic en el suelo para reclutar | papel + esmeralda, o el cartografo |
| Baston de mando | Dar ordenes | oro, palo y esmeralda en diagonal, o el cartografo |
| Silbato de mando | Elegir a que escuadron obedece el baston | oro + hierro + esmeralda, o el cartografo |
| Canion de mano y mortero | Artilleria | receta, o el armero de armas |
| Bala de canion (x4) | Municion | hierro + polvora |

- Clic derecho sobre tu soldado: inventario. Los huecos de equipo aceptan cualquier objeto.
- La comida le cura; las flechas sirven para arco o ballesta.

| Baston | Orden |
|---|---|
| Clic en una criatura (hasta 64 bloques) | Atacar |
| Clic en un bloque | Ir en formacion y vigilar |
| Clic en tu soldado | Te sigue o queda libre |
| Agachado + clic al aire | Cambia a todos: seguir / quieto / vigilar |
| Agachado + clic en un bloque | Defensivo / Agresivo / Pasivo |

**Escuadrones** (boton del inventario): Infanteria (+4 armadura, menos retroceso), Caballeria (monta caballos
ensillados que hayas domado), Arqueros (mas alcance y fuerza), Artilleros (canion y mortero), Magos (hechizos).
**Rangos** por bajas: Recluta 0, Soldado 3, Cabo 10, Sargento 25, Capitan 50. Un cabo o superior puede dar mando.
**Escudos, tridentes y pociones:** los usan solos.

## El terreno
Al crear un mundo con el tipo *Por defecto* se usa un generador propio (de y=-1024 a y=768). Si prefieres el de
Minecraft, elige *Terreno clásico (vanilla)* en "Tipo de mundo". Al abrir el mundo, el juego puede avisar de
"ajustes experimentales": es por la altura ampliada, acepta y sigue.

- **Planeta:** continentes de miles de bloques separados por oceanos, mares interiores, archipielagos, arcos de
  islas volcanicas e islotes remotos. Las cordilleras salen de los choques entre placas.
- **Relieve:** picos de mas de y=400, macizos, mesetas con canones, valles de rift, volcanes, crateres, agujas de
  roca, acantilados y playas.
- **Paisajes singulares**, mas o menos uno cada 400 bloques:
  - *Costa:* paredones a plomo con rocas al pie, arcos nudosos con cuernos, redes de arcos sobre lagunas, agujas e
    islas de caliza en terrazas.
  - *Valles y montes:* circos con varias cascadas, arcos de lado a lado del rio, puentes naturales, anillos de piedra.
  - *Desierto:* crestas talladas por el viento, montanas de franjas de colores, catedrales de roca con el techo
    agujereado y esqueletos de bestias enormes.
  - *Bosque y costa calida:* arboledas gigantes con charcas y helechos, y dragos sobre losas de caliza.
  - *Bajo tierra:* cuevas con claraboya y jardin, simas con rios y cascadas de lava, salas de estalactitas.
- **Agua:** los rios (de 13 a 92 bloques de ancho, con pozas y vados) nacen en lo alto, reciben afluentes, forman
  lagos y bajan hasta el mar o hasta una cuenca cerrada. Si se meten en una cueva siguen por dentro: llanos, en
  rapidos o cayendo en cascada, hasta un lago subterraneo. Nunca cruzan una ciudad: la rodean.
- **Fondo del mar:** plataforma, talud, llanuras abisales, dorsales, fosas, montes submarinos y arrecifes.
- **Subsuelo:** galerias y pozos que unen cuatro familias de grandes cavernas; las mas hondas tienen mares, y en
  el fondo hay basalto y lava. Los diamantes estan sobre todo por debajo de y=-176.

### Cordillera de los Titanes
Un bioma propio (`miejercito:cordillera_de_los_titanes`), poco comun y enorme: regiones de 5000 a 8000 bloques de largo
con cordilleras paralelas, macizos sueltos, mesetas, puertos, gargantas y valles hondos. Las cumbres llegan a y=600-690.
La roca cambia con la altura (granito, piedra y andesita, diorita) y hay nieve perpetua en lo alto.

Guarda **esqueletos de titanes**, mas o menos uno por kilometro cuadrado, de 80 a 430 bloques de largo. Tres especies
(gigante, bestia y sierpe) y seis maneras de encontrarlos: caidos en un valle, enterrados en una ladera, fosilizados en
una pared, craneos que asoman del monte, costillares en pie que hacen de arco y brazos con la mano abierta. Unos estan
casi enteros y otros rotos y comidos por el tiempo.

Estan hechos de tres bloques nuevos: **hueso ancestral**, **hueso fosilizado** y **hueso colosal**. Cada uno da 9 de
polvo de hueso, y dos ancestrales con dos fosilizados dan cuatro colosales.

Para encontrarla (operadores): `/reino titanes` da la mas cercana y botones para ir a sus esqueletos, o
`/locate biome miejercito:cordillera_de_los_titanes`. Todo se ajusta en el apartado `[titanes]` del archivo de abajo:
frecuencia y tamano del bioma, altura media y maxima, anchura, densidad y valles; y de los esqueletos, frecuencia,
tamanos, cuantos estan enterrados o completos y lo erosionados que estan.

### Abismo Eterno
Un oceano sin fondo (`miejercito:abismo_eterno`), raro y enorme: regiones de 5000 a 10000 bloques, siempre en mar abierto. Se entra
por un borde escalonado que baja hasta llanuras a unos 400 bloques de profundidad, y las fosas llegan a mas de 1000.

- **Terreno:** fosas ramificadas, canones, cordilleras sumergidas, mesas, volcanes con crater y vetas de magma, columnas, arcos y
  puentes de pared a pared, cornisas, y cavernas y tuneles inundados. La roca cambia con la profundidad.
- **La luz se apaga al bajar:** azul claro con rayos de sol, azul oscuro, y negro casi total. Desde media profundidad ya no se ve
  la superficie. Abajo del todo hacen falta faroles, linternas de mar o vision nocturna; alumbran algo mas que arriba.
- Solo cambia dentro del bioma y bajo el agua. Con un paquete de shaders puesto, manda el paquete.
- Bloques nuevos: **roca abisal** y **sedimento abisal**. Sin estructuras ni criaturas nuevas.

Para encontrarlo (operadores): `/reino abismo` da el mas cercano y botones para ir a su fosa, canon, cordillera, volcan, llanura,
borde y arco. Se ajusta en `[abismo]` del archivo de abajo (frecuencia, tamano, profundidades, fosas, cordilleras y cavernas).
Cada jugador puede suavizar la oscuridad o quitar los rayos en `config/miejercito-vista.toml`.
Las texturas se generan con `herramientas/abismo/texturas.py`.

### Devorador Abisal
El animal mas grande del Abismo Eterno (`miejercito:devorador_abisal`): unos 37 bloques de largo, solitario y rarisimo. No es un jefe: no
tiene barra, ni musica, ni avisos. Se puede explorar durante horas sin ver ninguno.

- **Donde:** solo en el Abismo Eterno, a mas de 250 bloques de profundidad, con sitio para nadar, uno solo, y nunca a la vista de un jugador.
  Con los ajustes de fabrica aparece de media uno cada doce a diecisiete horas de juego en sus aguas. No desaparece al alejarse.
- **Como vive:** ronda su zona, descansa, investiga lo que se mueve cerca, acecha cuando tiene hambre y se muda si no encuentra comida. Nota
  mejor a quien nada deprisa; agachado y quieto se pasa mas inadvertido. Si lo pierde de vista o subes hacia la superficie, lo deja.
- **Ataques:** mordisco, embestida y barrido de cola. Tiene 450 de vida y un mordisco puede matar a un jugador sin armadura.
- **Que caza:** calamares, delfines, tortugas, peces y jugadores. A los hostiles no les hace caso si no le atacan. Se amplia con la etiqueta
  `miejercito:criaturas/presas_abisales` o en los ajustes.
- **Ajustes:** `saves/tu_mundo/serverconfig/miejercito-criaturas.toml` (rareza, profundidad, separacion, vida, danio, presas y a quien respeta).
- **Probarlo ya:** huevo generador en la pestania del mod, o `/summon miejercito:devorador_abisal` bajo el agua, en un sitio amplio y hondo.
- **Modelo:** `herramientas/devorador/devorador_abisal.bbmodel` se abre y se edita con Blockbench 5 o posterior. Despues,
  `python3 herramientas/devorador/exportar.py src/main/resources/assets/miejercito` lo lleva al juego. `crear.py` lo regenera desde cero
  (pisa los cambios hechos a mano) y `sonidos.py` crea las voces. En la linea de tiempo, los huesos acabados en `_a` son de las acciones y los
  acabados en `_g`, de los giros.

### La Gran Voragine
Un gusano excavador de entre 240 y 300 bloques de largo que vive bajo los desiertos. Casi siempre esta enterrada: lo normal es ver pasar el monticulo,
notar como tiembla el suelo y no saber nada mas.
- **Donde:** en cualquier bioma de la etiqueta `miejercito:habitat_gran_voragine` (desierto, las tres tierras baldias y los desiertos de otros mods que
  usen las etiquetas comunes). Para anadir otro basta con ponerlo en esa etiqueta con un paquete de datos. Vale tambien en mundos ya creados.
- **Cuantas:** como mucho una por region de 2048 bloques, y solo en algo mas de la mitad de las que tienen desierto de sobra. Nace lejos de los jugadores.
  `/reino voragine` (operador) dice donde esta la mas cercana, a que hondura y que hace. Tambien hay huevo generador: aparece bajo tierra y acude.
- **Como caza:** apenas ve, nota las vibraciones. Correr, picar, construir o una explosion la atraen; andar, menos; **agachado no te nota**. Primero
  escucha, luego va a ver, acecha desde abajo y solo entonces sale. Si te quedas quieto puede perder el rastro. Una casa o un suelo construido te protegen:
  solo sale por terreno natural.
- **Que hace:** emergencia colosal, mordisco (se ve venir: aparta), barrido con el cuello y hundimiento. Tras cada encuentro pasa unos minutos en lo hondo.
  Ninguna rompe bloques: la arena que se levanta es solo un dibujo y vuelve a su sitio.
- **Pelear con ella:** 1000 de vida y mucha coraza en el cuerpo; dentro de la boca abierta, ninguna. Bajo tierra no se la puede tocar.
- **Ajustes** en `mundo/serverconfig/miejercito-gran-voragine.toml`: aparicion, region, territorio, vida, danios, descansos, agresividad y calma.
- Los modelos editables y lo que los genera estan en `herramientas/gran_voragine/`.

## Dragon Sombrio
Dragon de las cienagas (`miejercito:dragon_sombrio`): unos 15 bloques de largo, 20 de envergadura y la cabeza a 6 del suelo. Muy raro,
solitario y territorial. Es una criatura propia del mod.

- **Donde:** solo en su nido, un cuenco de barro, raices, roca oscura y costillas de titan en un pantano o manglar. Un nido, un adulto; no
  aparece en ningun otro sitio ni cerca de ti. Los nidos salen en terreno que aun no se haya generado. Para encontrarlo (operadores):
  `/locate structure miejercito:nido_sombrio` (te deja a menos de 60 bloques).
- **Como vive:** duerme de dia en el nido y de noche ronda por el aire, pasea, vigila y va a ver que ha sonado. Ataca a **todo** lo que entra
  en su territorio, tambien a otros hostiles. A un jugador le avisa antes, si no esta ya encima. Si sales de su zona, te deja. Dormido, y
  contigo agachado, te puedes acercar mucho.
- **Combate:** mordisco, zarpazo, coletazo, aliento venenoso, onda de oscuridad (ciega), rugido (acobarda) y manto de sombras (le protege). Si no
  te alcanza, despega. 360 de vida.
- **El huevo:** uno de cada doce nidos de hembra tiene uno. Se recoge a mano; la madre ira a por ti. Solo ponen las hembras adultas.

**Incubarlo.** Ponlo donde quieras, pero solo avanza si esta a gusto. Tocalo con la mano vacia para notar como esta; tambien se ve: pavesas
violetas si va bien, humo si le falta algo, escarcha, llamas o ceniza si se ha parado. (Lo que sigue destripa el misterio.)

| Necesita | Si no |
|---|---|
| Oscuridad: luz 7 o menos, y sin cielo encima de dia | se para |
| Calor suave: el de un pantano o un llano; en sitios frios, magma o lava **tapada** cerca; nunca un desierto al aire | se para |
| Lecho: 8 bloques de barro, raices, musgo, tierra de almas, pizarra profunda... alrededor | va a menos de la mitad |
| Veneno: ojos de arania, patatas venenosas, pez globo o pociones de veneno (clic derecho), de vez en cuando | va a menos de la mitad |
| Humedad: agua a menos de tres bloques, o lluvia | va algo mas despacio |

Con todo a favor tarda cuatro dias de juego. Un comparador lee el avance. Si lo recoges no pierde nada.

**Criarlo.** La cria se queda con quien la incubo. Come carne cruda, podrida y, lo que mas le gusta, cosas venenosas. Pasa por cuatro edades
(cria, joven, subadulto y adulto), cada una con su modelo, y crece en unos nueve dias de juego; bien alimentada, antes. La confianza se
gana dandole de comer, acariciandola (mano vacia), estando juntos y defendiendola; pegarle la quita.

| Confianza | |
|---|---|
| 400 | obedece: agachado y con la mano vacia cambias entre seguir, quedarse, vigilar y rondar |
| 650 | de adulto, te deja montar (clic con la mano vacia) |

Sigue siendo un dragon: defiende a quien lo cuida, gruñe a los extraños y, con mucha hambre, caza ganado suelto sin nombre.

**Volar.** Se dirige con la mirada. Espacio: despegar y subir. W: batir las alas; sin tocar nada, planea; S: frenar y quedarse en el aire. En
picado coge velocidad y al subir la pierde. Correr: ir a fondo. Z: bajar; al tocar el suelo despacio, se posa. R: aliento (mantener), G: onda de
oscuridad, V: rugido, B: manto, clic izquierdo con la mano vacia: mordisco. Todo se cambia en Controles. Las habilidades gastan fuerza
sombria, que vuelve antes a oscuras.

- **Ajustes:** `saves/tu_mundo/serverconfig/miejercito-dragon-sombrio.toml` (nidos, huevos, incubacion, crecimiento, vida, danio, habilidades...).
  Entre un nido y otro hay siempre 400 bloques por lo menos.
- **Probarlo ya:** huevo generador y huevo de verdad en la pestania del mod.
- **Modelo:** `herramientas/dragon_sombrio/*.bbmodel`, uno por edad, mas el huevo. Todo son cubos: se abren con Blockbench. `exportar.py` los genera
  enteros desde `forma.py` (medidas y piezas), `pintura.py` (textura) y `animaciones.py`, y `sonidos.py` crea las voces. Los huesos `_luz` brillan
  en la oscuridad y los `_det` no se dibujan de lejos.

GeckoLib 4.8.3 va dentro del jar: no hay que instalarlo.

**Ajustes:** `saves/tu_mundo/serverconfig/miejercito-terreno.toml` (escala, continentes, islas, oceanos, montanas,
cavernas...). Cambialos antes de explorar. Para que valgan en todos los mundos nuevos, copia el archivo a la
carpeta `defaultconfigs`. Para operadores: `/reino terreno` compara lo generado con lo calculado.

No necesita ninguna biblioteca. Los biomas son los del juego y los de otros mods, tambien los de TerraBlender.

### Quebrantacumbres
Depredador de tamaño mediano que solo vive en la Cordillera de los Titanes, casi siempre en laderas y repisas de roca, solo
o en grupos de dos o tres. Tiene cupo propio: aparece de dia y de noche y nunca hay muchos juntos.

- **Aviso:** a unos 20 bloques levanta la cabeza y gruñe. A menos de 11 ruge y te da unos segundos para irte. A menos de 6,
  o si le atacas, va a por ti. Agachado te detecta mas tarde, y dormido mucho mas.
- **Combate:** embestida (de lejos; si fallas esquivando, frena y se queda vendido), zarpazo y mordisco. Descansa entre golpes.
  64 de vida, 8 de armadura; 9 de daño el zarpazo, 10 el mordisco y 13 la embestida.
- **Se rinde** si te alejas mucho. Malherido huye y se recupera; acorralado, pelea.
- **Caza** animales cuando tiene hambre. **Nunca ataca a otras criaturas hostiles**, ni aunque le peguen.
- Sube repechos de dos bloques y salta grietas de hasta tres.
- Huevo generador en la pestaña del mod. Para otros mods: etiquetas `miejercito:criaturas/hostiles`, `no_hostiles` e `intocables`.
- El modelo, las texturas y los sonidos son propios y se generan con `herramientas/quebrantacumbres` (`crear.py` y `sonidos.py`).

## Geografia politica
**Necesita un mundo nuevo** (tipo *Por defecto*) creado con la 8.0. El terreno es el mismo de antes, bloque a bloque; los reinos se
trazan encima leyendo el relieve, los rios y las costas. Los mundos anteriores siguen con sus ciudades de siempre.

- **Continentes, reinos e imperios.** Cada continente tiene nombre, y se reparte en reinos de 1.000 a 8.000 bloques de lado, casi
  todos pequenos o medianos; los mayores (15.000, 25.000 y 40.000) solo existen como imperios que dominan varios continentes. Las
  fronteras siguen cordilleras, rios y costas. Un imperio puede tener reinos vasallos con su rey y su capital.
- **Nobleza.** Emperador, rey, duque, marques, conde, vizconde, baron y senor. Cada dominio tiene su casa, con apellido, lema, colores,
  antiguedad, sede y senor. Hay tierras de la corona y hay vasallos de vasallos.
- **Regiones y peligro.** Bosques, sierras, rios, lagos y mares tienen nombre propio y un peligro de 1 a 10 que cambia de verdad cuantos
  monstruos salen, cuantos a la vez y lo bien armados que van. Junto a las ciudades hay menos.
- **Ciudades y pueblos.** De aldeas de 100 bloques a capitales de miles, segun el reino: barrios (noble, mercado, gremios, puerto, templo,
  cuartel, popular, arrabales), plazas con fuente y puestos, murallas con puertas, palacio amueblado, catedral, puerto con faro y barcos,
  minas, fundiciones, molinos y granjas. Los valles se abancalan y las laderas se edifican en terrazas.
- **Economia y clases.** Cada poblacion y cada barrio tiene una riqueza de 1 a 10 que decide el tamano de las casas, el estado de las
  calles y los muebles. Los barrios de mala fama tienen nombre propio.
- **Razas.** Son las seis de siempre. Cada reino tiene una mayoritaria y minorias, con porcentajes que cambian con las migraciones. La
  raza no decide el rango. Las comunidades grandes tienen barrio y santuario propios, construidos a su manera.
- **Reinos celestiales.** Archipielagos de islas flotantes a unos 350 bloques de alto, con ciudades, palacio, puentes de cristal y
  cascadas. Se sube por el **arco celestial** de la ciudad de abajo con la que se hermana cada capital del cielo: basta con cruzarlo.
- **Diplomacia y guerras.** Los reinos pactan, comercian, se enemistan y se hacen la guerra entre ellos, dia a dia, aunque no estes. En
  la frontera en guerra hay campamentos, patrullas y escaramuzas de soldados de verdad. Las plazas se ocupan, se conquistan, cambian de
  dueno y quedan con danos; las guerras acaban en paz, tregua, rendicion o vasallaje.

**Para verlo:** la tecla **H** pasa de nada a resumen y a ficha entera del lugar. Con `/reino lugar`, `/reino ciudades`, `/reino reinos` y
`/reino noticias` se lee en el chat. Con **Xaero's World Map** se ven reinos, fronteras (gruesas las nacionales, finas las nobles, rojas
las de guerra, a rayas lo ocupado), nombres segun la ampliacion y la ficha al pasar el raton; con **Xaero's Minimap**, los colores y el
resumen debajo del mapa. Los dos son opcionales. Probado con World Map 1.47.0 y Minimap 26.6.0.

## Ciudades y carreteras
Las ciudades se adaptan al lugar: arenisca en el desierto, arenisca roja en las tierras rojas, ladrillo con musgo en la
selva, casas blancas en la costa, andesita en la montana. Donde hay desnivel se asientan en bancales de roca, y si
tienen agua cerca llevan embarcaderos.

En los mundos anteriores a la 8.0, cada territorio (unos 2500 x 2500 bloques) es un reino, de una raza o mixto. Tiene aldeas, villas, ciudades
amuralladas y una **capital** con castillo sobre un peñasco, rey, reina y principes. Cada ciudad tiene un
**cacique** y nobles. Las murallas son curvas, con torres redondas, y dentro hay catedral, casa del gremio con
reloj, mercado, casas de entramado y talleres. Fuera hay huertas y sembrados.
**Carreteras** que van pegadas al terreno (excavan en las cuestas en vez de levantar terraplenes) unen las
ciudades de un reino y las capitales vecinas. Todas las puertas tienen camino: a las que no llega una
carretera les sale un camino de ronda. Rodean aldeas, templos y demas construcciones, talan el arbol
entero si estorba, cruzan rios con puentes variados y a veces atraviesan una montana por un tunel
de piedra con arcos de madera, faroles y jardineras; los tuneles son rectos, llanos y solo en montanas
grandes. Los cambios se ven en zonas nuevas del mundo.
Dos puentes tienen forma propia: el **florido**, de piedra y jorobado entre dos arcos de madera cubiertos de hojas y
farolillos, en rios de hasta unos cuarenta bloques; y el **de madera cubierto**, sin pilares, solo en barrancos de mas de
veinticuatro bloques de hondo, que las carreteras cruzan de borde a borde en vez de rodearlos.

- **Guardias:** llevan armadura de hierro y patrullan libremente. **Arqueros** vigilan desde las murallas.
- Con trucos: `/locate structure miejercito:reino` y `/reino capital`.

### Profesiones
Las de los aldeanos vanilla, con su mesa de trabajo: granjero (compostera), pescador (barril), pastor (telar),
flechero (mesa de flechas), bibliotecario (atril), cartografo (mesa de cartografia), clerigo (soporte de
pociones), armero (alto horno), armero de armas (piedra de afilar), herrero (mesa de herreria), carnicero
(ahumador), peletero (caldero) y albañil (cortapiedras). Producen materiales vanilla y los guardan en los
cofres cercanos; si no hay sitio, avisan.

### Comercio
Se paga con **esmeraldas** y **oro**, y se truecan materiales comunes (hierro, carbon, lana, cuero...) y raros
(diamante, restos de netherita...). Boton "Comerciar" al hablar con un vecino.

### Diplomacia (`/reino`)
Los reinos aparecen cuando te acercas a sus ciudades. Puedes hacerlo tambien hablando con el rey o la reina.
- **Obsequio** (valor de 8 esmeraldas o mas): sube la relacion.
- **Comercio** (relacion 20): 3 esmeraldas al dia.
- **Alianza** (relacion 60): esmeraldas, oro y hierro cada dia, y soldados cuando entras en guerra.
- **Guerra:** en cuanto un guardia te ve, toda la guardia de la ciudad queda avisada, y ademas envian tropas
  contra ti. Solo saben de ti lo que ven: si te escondes, van a donde te vieron, baten los alrededores y
  vigilan las puertas; si en minuto y medio no apareces, lo dejan. Los arqueros buscan cada uno su puesto,
  en alto y lejos, y disparan en cuanto tienen tiro. Si te alejas unos 40 bloques de la ciudad, lo
  dejan y vuelven. La **paz** cuesta 32 esmeraldas.
- Atacar a su gente empeora la relacion y puede declarar la guerra.

## Muebles y decoracion (opcional)
Con estos mods instalados las ciudades se amueblan y decoran con ellos; sin ellos se usan bloques vanilla:
- MrCrayfish's Furniture Mod: **Refurbished** (necesita ademas **Framework**, tambien de MrCrayfish)
- **Macaw's Windows**, **Macaw's Fences and Walls** y **Macaw's Lights and Lamps**

Instalalos **antes** de explorar: las ciudades ya generadas no cambian. No se usan electrodomesticos
modernos (nevera, television, microondas) para mantener el aire medieval.

## Magia: Iron's Spells 'n Spellbooks
Opcional (instalalo con sus dependencias). Pon libros, pergaminos u objetos imbuidos en las manos, la mochila
o la ranura de libro de un soldado. Lanza hechizos un soldado del escuadron **Magos**, o cualquiera que
lleve el hechizo en la mano o la tenga vacia. Los pergaminos se gastan; no gastan mana. Van alternando
entre sus hechizos e invocan criaturas que luchan a su lado. No usan hechizos de utilidad ni de movimiento.
Probado en servidor con la version 3.16.5.

Las mejoras de edificios, murallas y torres solo se ven en ciudades nuevas (sin explorar).

**Curios** añade ranuras al soldado; **Artifacts** usa esas ranuras (los efectos solo para jugadores no haran nada).

## Personas
Cada soldado y vecino tiene nombre, pasado, familia, caracter, estado de animo, voz y genetica.
Clic derecho con la mano vacia sobre un vecino (o agachado sobre cualquier NPC) para hablar.

### Conversaciones
Todo lo que dicen lo compone el propio mod: no usa ninguna IA externa, ni internet, ni claves. (El archivo `config/miejercito-ia.properties`
de versiones anteriores ya no sirve; se puede borrar.)

- En la ventana eliges una de las frases que se te ofrecen o escribes lo que quieras; en *Acciones* estan los botones de siempre.
- Lo que dicen depende de quien habla y con quien: caracter, raza, edad, oficio, titulo, confianza, animo, hora, tiempo, lugar y lo que ha pasado.
  Al rey se le trata de majestad; a un amigo, de tu.
- **Se acuerdan.** Si cuentas que vas a hacer algo ("mañana voy a cruzar el mar"), otro dia te preguntan como fue. Recuerdan tu nombre, lo que te gusta
  y si les has ofendido.
- **Entre ellos** charlan de sus cosas, discuten, hacen las paces y se pasan las noticias: bodas, nacimientos, muertes, guerras y tus hazañas.
- Se enamoran, se casan y tienen hijos, tambien entre razas distintas.

**Añadir frases:** son archivos de texto en `data/miejercito/charla/*.json`. Un paquete de datos con `data/<tu_espacio>/charla/algo.json` suma las suyas, y
`/reload` las carga. Cada linea puede llevar condiciones y piezas que se combinan:

| Se escribe | Significa |
|---|---|
| `[alegre noche] Hola` | solo si es alegre y es de noche (`\|` es "o", `!` es "no", `x3` triplica la probabilidad) |
| `{pan\|vino}` | una de las dos |
| `<saludo>` / `<saludo?>` | otra regla / la mitad de las veces |
| `(tienes/tiene)` | de tu / de usted |
| `cansad@`, `cansad#`, `cansad%` | segun quien habla, quien escucha o de quien se habla |
| `$voc`, `$ciudad`, `$hijo`... | un dato |

### Voces
Hablan de verdad: dicen en voz alta lo mismo que pone el bocadillo. Hay cuatro grabaciones base en castellano (`assets/miejercito/sounds/voces`) y de ellas
sale una voz propia para cada persona segun su sexo, edad, raza, cuerpo y caracter. No cambia al recargar, los hijos se parecen a sus padres y se hace
mas grave al crecer. El animo se oye: alegria, tristeza, enfado, miedo, timidez, firmeza al dar una orden, susurro al contar un secreto.

Se ajustan en `config/miejercito-vista.toml`, apartado `voces` (volumen general, de tu conversacion y de las ajenas, distancia, frecuencia y que pasa si
hablan varios a la vez), y se quitan con el boton *Voces* de la ventana. Sin voces, los textos siguen igual.

**Añadir una voz:** `herramientas/voces/banco.py` graba otra a partir de un modelo de Piper; despues hay que sumarla a `Voice.BANKS` y a `sounds.json`.

### Razas
| Raza | Rasgos | Don |
|---|---|---|
| Humanos | pecas, barbas, cicatrices, lunares | - |
| Elfos | orejas largas de varias formas | a veces oyen venir la flecha |
| Enanos | barbas y trenzas | +3 de daño como soldados y mas produccion |
| Gente perro, gato y lobo | orejas y colas de muchos tipos, pelaje con dibujo | corren al pelear / caen de pie / pegan mas en manada |
| **Angeles** | alas de tres siluetas, plumas de muchos colores, plumas en las sienes | la luz los cura, curan a quien tienen cerca, no se hacen daño al caer; el fuego les daña mas |
| **Demonios** | cuernos de cinco formas, cola, orejas puntiagudas, piel y marcas propias | el fuego apenas les quema, de noche aguantan mas; el frio y ahogarse les daña mas |
| **Kitsune** | orejas de zorro y de una a ocho colas (ocho, cuatro de cada mil) | de noche son rapidos y los rodean fuegos fatuos |

- Orejas, colas y alas se mueven solas: giran hacia quien habla o hacia un ruido, siguen los giros del cuerpo y muestran el animo.
- Los hijos mezclan los rasgos de sus padres. Si son de razas distintas, salen a uno de los dos y conservan algo del otro (cuernos pequeños, orejas en
  punta, plumas en las sienes), que puede reaparecer en los nietos.
- El numero de colas solo es herencia: no hace a nadie mas fuerte ni mas sabio.
- **La Gran Guerra** entre angeles y demonios acabo hace tres mil años. Cada uno tiene su opinion del otro pueblo, desde el rencor heredado hasta la amistad,
  y cambia con el trato. Preguntales: no todos cuentan lo mismo, y unos pocos estuvieron alli.
- Proporcion de cada raza, colas, dones, nacimientos y charlas: `serverconfig/miejercito-sociedad.toml`, dentro de la carpeta del mundo.
- Las razas nuevas aparecen en ciudades que aun no se hayan generado, y sus reinos en territorios sin descubrir.

## Limitaciones
- La poblacion de la ficha es la del censo: por las calles se ve una parte, para no cargar el juego.
- Xaero no ofrece una via publica para colorear zonas: se entra por donde lo hace Open Parties and Claims. Si una version futura cambia
  por dentro, el mapa sale sin colores, se avisa en el registro y lo demas sigue igual.
- El equipo de los soldados no se gasta. Las ballestas disparan como arcos.
- No cruzan portales siguiendote. Si mueren, sueltan lo que llevan (los guardias de ciudad casi nunca su equipo).

Texturas de piel y ropa: Minecraft Comes Alive (ver CREDITOS.md).
