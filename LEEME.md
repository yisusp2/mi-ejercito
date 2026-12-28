# Mi Ejercito y Reino (Forge 1.20.1)

## Conseguir el .jar

**En tu PC** (necesitas Java 17 JDK e internet):
- Windows: abre una terminal en esta carpeta y ejecuta `gradlew.bat build`
- Linux/Mac: `sh gradlew build`

La primera vez tarda bastante. El mod queda en `build/libs/`.
Copialo a `.minecraft/mods` (con Forge 1.20.1, version 47.x).

**Sin instalar Java (con GitHub):** crea un repositorio, sube el contenido de esta carpeta
(incluida la carpeta oculta `.github`), abre la pestana *Actions* y descarga `miejercito-jar`.

## Como se juega
- Todo lo del mod esta en su **pestaña del creativo** ("Mi Ejército y Reino") y tiene receta propia
  (aparecen en el libro de recetas).
- **Contrato de recluta** (pergamino + moneda). Clic en el suelo para reclutar un soldado.
- **Equipar:** clic derecho sobre tu soldado. Los huecos de equipo aceptan cualquier objeto.
- **Mochila:** la comida le cura; las flechas sirven para arco o ballesta.
- **Baston de mando** (diagonal: lingote del reino, palo, moneda):

| Accion | Orden |
|---|---|
| Clic en una criatura (hasta 64 bloques) | Atacar |
| Clic en un bloque | Ir en formacion y vigilar |
| Agachado + clic al aire | Seguir / Quieto / Vigilar |
| Agachado + clic en un bloque | Defensivo / Agresivo / Pasivo |

Las ordenes llegan a tus soldados cargados en un radio de 96 bloques.

## Escudos, tridentes y pociones
- **Escudo** (mano secundaria): lo levantan cuando tienen un enemigo cerca.
- **Tridente** (mano principal): lo lanzan de lejos y golpean de cerca. Nunca lo pierden.
- **Pociones** (mochila o mano secundaria): beben las buenas cuando las necesitan; las arrojadizas
  dañinas van al enemigo si no hay aliados cerca, y las beneficiosas a quien las necesite. Se gastan.

## Escuadrones
Se elige con el boton del inventario del soldado.

| Escuadron | Que hace |
|---|---|
| Infanteria | +4 de armadura y menos retroceso |
| Caballeria | Se sube a caballos ensillados que hayas domado (a menos de 16 bloques) |
| Arqueros | Con arco: mas alcance, disparo mas fuerte y rapido |
| Artilleros | Unicos que usan canion de mano y mortero |
| Magos | Unicos que lanzan hechizos de Iron's Spells |

### Artilleria (la municion va en la mochila; no rompe bloques)
| Objeto | Alcance | Receta |
|---|---|---|
| Canion de mano | 5-28 | 3 lingotes del reino arriba; fardo y pedernal debajo |
| Mortero | 10-48, por encima de muros | 5 lingotes, polvora y fardo de madera (ver libro de recetas) |
| Bala de canion (x4) | - | lingote del reino + polvora |

Tu tambien puedes disparar la artilleria con clic derecho.

### Magos
Pon libros, pergaminos u objetos imbuidos en las manos, la mochila o la ranura de libro.
Los pergaminos se gastan. No gastan mana. No usan hechizos de utilidad, movimiento ni invocacion.

## Mods opcionales
- **Curios**: anade ranuras al soldado (panel derecho).
- **Artifacts**: sus objetos van en esas ranuras. Los efectos pensados solo para jugadores no haran nada.
- **Iron's Spells 'n Spellbooks** (con sus dependencias): necesario para los magos.

## Silbato, rangos y mando
- **Silbato de mando** (lingote del reino + moneda): clic para elegir a que
  escuadron obedece el baston; agachado + clic muestra el recuento del ejercito.
- **Rangos** por bajas: Recluta 0, Soldado 3, Cabo 10, Sargento 25, Capitan 50.
  Cada ascenso da +4 de vida y +1 de ataque.
- **Lider de escuadron** (cabo o superior, boton "Dar mando"): su escuadron cercano recibe
  Resistencia I y ataca a su objetivo.

## Personas, sangre y genetica
Cada soldado, ciudadano, aldeano y mercader tiene nombre, pasado, edad y familia.
Con el **libro del censo** (libro + pergamino) haz clic derecho sobre uno para leer su ficha.
La piel, el pelo y los ojos de soldados y ciudadanos se heredan de los padres.
Los aldeanos conservan su aspecto normal.

## El reino
1. Fabrica la **corona** (arriba: moneda, diamante, moneda; abajo: 3 monedas) y usala sobre un bloque: esa es tu capital.
   Se abre un panel en el chat con botones. Tambien con `/reino`.
2. Trae colonos con la **carta de ciudadania** (pergamino + tela).
3. Pon **mesas de oficio** cerca de ellos y **cofres** para que guarden lo que producen.

La produccion y el censo solo avanzan en zonas cargadas.

### Economia (una vez por dia de juego, con el rey conectado)
Los adultos pagan impuestos. Los titulos y los soldados cuestan 1 o mas monedas al dia. Cada subdito come 1 de comida.
Con hambre o impuestos altos baja la felicidad; por debajo de 50 no nacen hijos.
Los subditos solteros se casan y las parejas de ciudadanos tienen hijos, que crecen en 2 dias.

### Nobleza
Mira de cerca a un soldado o ciudadano y pulsa Caballero (100), Baron (250), Conde (500) o Duque (1000).
Los nobles aumentan los impuestos. Al morir, el titulo pasa a su hijo mayor, hermano o conyuge.

### Diplomacia
Ver "Reinos del mundo".

## Reinos del mundo

- `/reino capital` (con trucos) dice dónde está la capital, el palacio y los reyes, del territorio en el que estás.
El mundo genera ciudades amuralladas, villas y aldeas. Cada territorio (unos 2500 x 2500 bloques) es un reino,
de una sola raza o mixto, con su casa real. La **capital** tiene el palacio con el rey, la reina y los principes;
cada ciudad tiene un **cacique** que la manda, ademas de nobles, guardias y vecinos con sus oficios.

- Solo aparecen en **zonas del mundo sin explorar** (crea un mundo nuevo o aléjate).
- Con trucos activados: `/locate structure miejercito:reino`.
- Un reino aparece en `/reino diplomacia` cuando te acercas a una de sus ciudades.
- Habla (agachado + clic) con el **rey o la reina**: obsequio, pacto comercial, alianza, guerra o paz.
  El cacique admite obsequios y pactos comerciales.
- Obsequios (50 monedas) suben la relacion. Comercio desde 20: +15 al dia y mejores precios. Alianza desde 60:
  +25 al dia y sus soldados te refuerzan cuando entras en guerra con otro.
- En guerra sus soldados te atacan, envian tropas cada dia a tu capital y no comercian contigo. La paz cuesta 200.
- Atacar a su gente empeora la relacion y puede declarar la guerra.

## Vida propia (2.1)
Los soldados empiezan **libres**: pasean cerca de su casa, charlan y vuelven de noche.
Clic con el baston sobre tu soldado: te sigue o queda libre. Agachado + clic al aire cambia a todos.

## Genetica
Altura, anchura, pecho, tono de piel, pelo, ojos y rasgos de la cara se heredan de ambos padres
con pequenias mutaciones. La altura y la anchura cambian tambien la velocidad.

## Aspecto (2.2)
Piel, caras, 80 peinados y ropa por oficio de Minecraft Comes Alive (ver CREDITOS.md).

## Hablar e interactuar
Clic derecho con la mano vacia sobre un ciudadano, o agachado sobre cualquier NPC (tambien soldados y aldeanos).
Se abre una ventana con botones y una caja para escribir; no usa el chat del juego.
- Halagar, contar chistes y regalar (lo que lleves en la mano secundaria) sube la confianza.
- Con confianza 40 o mas los vecinos rebajan precios.

## Oficios, mesas y cofres
Funciona como con los aldeanos: un vecino adulto sin oficio que tenga una mesa libre a menos de 16 bloques la
reclama y toma ese oficio. Si rompes la mesa, lo pierde. Solo trabaja de dia y **delante de su mesa**.
"Deja tu oficio" (en la ventana de hablar) libera la mesa para que coja otra.

Todas las mesas se fabrican igual: un ingrediente arriba en el centro, 3 tablones en medio y 2 tablones en las esquinas de abajo.

| Mesa | Ingrediente | Produce |
|---|---|---|
| Campesino | semillas de trigo | saco de grano |
| Leñador | hacha de piedra | fardo de madera |
| Minero | pico de piedra | sillar |
| Fundidor | horno | lingote del reino |
| Armero | lingote de hierro | espada del reino (gasta 2 lingotes y 1 fardo de los cofres) |
| Mercader | lingote de oro | monedas (van al tesoro) |
| Pescador | caña | pescado salado |
| Pastor | tijeras | queso |
| Carnicero | chuleta cruda | embutido |
| Panadero | trigo | pan del reino |
| Constructor | roca | fardos y sillares; levanta las obras |
| Curandero | manzana | vendas; cura a los heridos cercanos |
| Bibliotecario | libro | pergamino |
| Sastre | hilo | tela |
| Alquimista | frasco | elixir |
| Cazador | pluma | pieles |

Lo que producen se lo queda cada uno en su inventario y despues lo lleva a los cofres o barriles de su edificio
(o, si la mesa va suelta, a los que tenga a unos 6 bloques). Si no hay cofres o estan llenos, te avisa.
El almacen del reino (`/reino`) es lo que hay dentro de esos cofres.

Se comercia con la **moneda del reino** (lingote de oro + pedernal = 8) desde el boton "Comerciar".

## Construir el pueblo
1. Funda el reino con la corona y trae vecinos (hace falta al menos un Constructor).
2. Usa el **Plano urbano** (pergamino + fardo + sillar): abre el catalogo con una maqueta de cada edificio.
3. Pulsa "Elegir sitio": veras el holograma donde mires. **R** gira, clic derecho construye, izquierdo sale.
4. Los constructores trabajan de dia, en orden de encargo (hasta 12 en cola).

Usan los fardos y sillares de tus cofres; lo que falte se compra con el tesoro (1 moneda por unidad).
No sustituyen bloques tuyos; para allanar solo quitan tierra, arena y hojas dentro del edificio.
"Auto: SI" deja que levanten el pueblo por su cuenta. Cada edificio indica en el catalogo para que sirve.
Los efectos de cercania (enfermeria, cuartel, torre) necesitan que estes conectado y la zona cargada.

## Razas
Humanos, elfos (orejas puntiagudas), enanos (bajos, +3 de daño como soldados y +1 de produccion) y gente bestia
perro, gato o lobo (orejas y cola). Se hereda de uno de los padres. Los vecinos que ya existian siguen siendo humanos.

## Peligros
Los zombis atacan a civiles y soldados. Los soldados no pasivos atacan a cualquier monstruo que vean,
tambien creepers (cuidado con las explosiones cerca de casa).

Para hablar **de cualquier cosa**, edita `config/miejercito-ia.properties` (se crea al hablar por primera vez):
- **Gratis, en tu PC:** instala [Ollama](https://ollama.com), ejecuta `ollama pull llama3.1` y pon `proveedor=ollama`.
- **Con API de pago:** `proveedor=anthropic`, `modelo=claude-haiku-5-5`, `clave=TU_CLAVE`.
Con una API, lo que escribas y la ficha del personaje se envian a ese proveedor.

## Entre ellos
Los NPC libres se juntan a charlar, hacen amistades o enemistades, y eso influye en quién se casa con quién.
El libro del censo muestra su carácter, origen y amistades.

## Limitaciones
- Se puede equipar cualquier objeto y se ve, pero no todos tienen un uso especial.
- El equipo no se gasta. Las ballestas disparan como arcos.
- No cruzan portales siguiendote.
- Si mueren, sueltan todo lo que llevan.
