package com.miejercito.mundo.atlas;

/** Nombres de continentes, reinos, casas, regiones, ciudades y barrios. Cada raza suena a lo suyo. */
public final class Lexicon {
    private Lexicon() {}

    private static final String[][] STARTS = {
            {"Val", "Mont", "Ald", "Castel", "Bren", "Ro", "Lor", "Est", "Aran", "Tar", "Cor", "Mar", "Ser", "Bel", "Dal", "Gal", "Her", "Ost", "Pen", "Ver"},
            {"Ael", "Lúth", "Sil", "Ithil", "Cel", "Nim", "El", "Fael", "Aer", "Cal", "Lor", "Quen", "Thal", "Yav", "Mel", "Eär", "Sin", "Vel", "Il", "Ny"},
            {"Khaz", "Dur", "Thor", "Bal", "Grim", "Kar", "Mor", "Dwal", "Brok", "Gund", "Hald", "Krag", "Nor", "Stor", "Thrain", "Ugr", "Zir", "Bar", "Dor", "Kaz"},
            {"Cob", "Lad", "Bra", "Husk", "Ter", "Mast", "Pod", "Gald", "Ror", "Tob", "Barn", "Fid", "Han", "Jor", "Kel", "Lob", "Mol", "Nab", "Ric", "Ulm"},
            {"Mia", "Fel", "Sha", "Nek", "Bas", "Lyn", "Saf", "Min", "Zah", "Ank", "Cair", "Dja", "Ish", "Kes", "Mar", "Nef", "Ras", "Sek", "Tau", "Yas"},
            {"Fen", "Ulf", "Lup", "Var", "Hro", "Rag", "Skar", "Vol", "Asg", "Bjor", "Drak", "Eir", "Garm", "Hel", "Isk", "Jar", "Nif", "Sig", "Tor", "Vin"},
            {"Ser", "Cel", "Aur", "Lum", "Ser", "Aeth", "Em", "Gab", "Ur", "Raf", "Sol", "Ard", "Vir", "Hal", "Or", "Tron", "Alb", "Cael", "Emp", "Glor"},
            {"Az", "Bel", "Mal", "Ash", "Drak", "Vor", "Zar", "Kor", "Neg", "Mor", "Bal", "Gor", "Hex", "Infr", "Kal", "Lil", "Og", "Rav", "Sab", "Tar"},
            {"Ina", "Kitsu", "Hoshi", "Tama", "Yama", "Saku", "Kaze", "Mizu", "Aka", "Shiro", "Kuro", "Hana", "Tsuki", "Mori", "Nobu", "Haru", "Aki", "Fuyu", "Suzu", "Miya"}};
    private static final String[][] ENDS = {
            {"doria", "mira", "verde", "mar", "gard", "aria", "encia", "fort", "therion", "crest", "anor", "emburgo", "ona", "bria", "stead", "lanza", "ero", "ís", "avilla", "tier"},
            {"ondë", "dorei", "lian", "wen", "rion", "thas", "miriel", "lórien", "andil", "enor", "aethel", "iath", "óne", "dalië", "assar", "indor", "anórë", "évë", "uial", "asta"},
            {"dûm", "gard", "bur", "heim", "grund", "dal", "forja", "karak", "drim", "hold", "gorm", "din", "ak", "burin", "vald", "stein", "mok", "rûn", "zad", "krag"},
            {"nia", "donia", "via", "land", "ria", "mont", "enco", "burgo", "wick", "ley", "field", "haven", "stad", "ton", "marca", "ery", "ulia", "dorf", "ham", "ove"},
            {"mar", "ira", "set", "ubis", "tet", "ari", "mún", "zahra", "opet", "ris", "adún", "esh", "ofar", "iset", "amón", "akir", "uria", "eb", "inat", "asir"},
            {"rir", "gar", "mark", "holm", "vik", "dal", "heim", "fang", "skog", "fell", "gard", "nir", "ur", "stad", "fjord", "borg", "ulv", "rok", "sund", "hjem"},
            {"afia", "estia", "iel", "inar", "aris", "erea", "ion", "antis", "émpyr", "onia", "éum", "iris", "alis", "oriel", "yum", "atea", "isth", "imar", "óra", "uriel"},
            {"aroth", "gath", "zar", "moth", "krul", "thar", "ezzar", "gor", "idia", "xes", "aghar", "ûl", "onth", "reth", "ifer", "oroth", "azur", "nak", "uun", "dra"},
            {"ri", "yama", "zawa", "mori", "kawa", "hara", "shima", "mura", "no", "gawa", "jima", "tani", "ne", "saki", "oka", "zaki", "ko", "bashi", "ta", "mine"}};

    public static String word(int race, long seed, int a, int b, int n) {
        String s = STARTS[race][Dice.pick(seed, a, b, n, 20)], e = ENDS[race][Dice.pick(seed, a, b, n + 1, 20)];
        // Sin letras repetidas en la juntura
        if (s.charAt(s.length() - 1) == e.charAt(0) || vowel(s.charAt(s.length() - 1)) && vowel(e.charAt(0))) s = s.length() > 2 ? s.substring(0, s.length() - 1) : s + "r";
        return s + e;
    }

    private static boolean vowel(char c) { return "aeiouáéíóúäëïöü".indexOf(Character.toLowerCase(c)) >= 0; }

    private static final String[] FAMILY = {"án", "ez", "or", "ath", "son", "eri", "ard", "is", "ane", "ult", "emar", "ostro"};

    public static String surname(int race, long seed, int a, int b, int n) {
        // Muchas casas llevan el nombre de su tierra; otras, uno de familia
        return Dice.roll(seed, a, b, n + 7) < 0.55 ? word(race, seed, a, b, n) : STARTS[race][Dice.pick(seed, a, b, n, 20)] + FAMILY[Dice.pick(seed, a, b, n + 1, 12)];
    }

    private static final String[][] GIVEN = {
            {"Aldric", "Rodrigo", "Berenguer", "Gonzalo", "Leonor", "Isabela", "Beatriz", "Aldonza", "Tristán", "Hugo", "Jimena", "Constanza"},
            {"Elandir", "Faelar", "Thandril", "Caladrel", "Lúthien", "Nimrodel", "Arwenna", "Silmarë", "Galadhor", "Iorveth", "Aerin", "Celebrien"},
            {"Thorgrim", "Balin", "Durgan", "Brokk", "Helga", "Dagna", "Sigrun", "Hilda", "Gundar", "Kragnir", "Brunna", "Torunn"},
            {"Bruno", "Rolf", "Tobías", "Argos", "Luna", "Nala", "Kira", "Dora", "Hektor", "Milo", "Vera", "Greta"},
            {"Nefer", "Zahir", "Rashid", "Karim", "Bastet", "Yasmina", "Safiya", "Layla", "Anuk", "Osmar", "Ishara", "Meret"},
            {"Fenrik", "Ulfgar", "Ragnar", "Sigurd", "Freya", "Astrid", "Skadi", "Ylva", "Hrolf", "Bjorn", "Eira", "Signe"},
            {"Serafiel", "Auriel", "Cassiel", "Uriel", "Celestia", "Ariel", "Evangelina", "Lumiela", "Zadkiel", "Remiel", "Haniel", "Gloriel"},
            {"Azrakhar", "Belzath", "Malgor", "Vorath", "Lilith", "Nerezza", "Ravena", "Morwen", "Zariel", "Korvax", "Ashara", "Sabneth"},
            {"Hikaru", "Renjiro", "Kenshin", "Takeshi", "Tamamo", "Sakura", "Inari", "Yuki", "Haruto", "Kaede", "Ayame", "Mizuki"}};

    /** Nombre de pila; los ocho primeros alternan cuatro de hombre y cuatro de mujer, y los ultimos dos y dos. */
    public static String given(int race, boolean female, long seed, int a, int b, int n) {
        int i = Dice.pick(seed, a, b, n, 6);
        return GIVEN[race][i < 4 ? i + (female ? 4 : 0) : i + 4 + (female ? 2 : 0)];
    }

    private static final String[] CONTINENT = {"Eldoria", "Arvandor", "Thalmyra", "Osterra", "Kalindor", "Meridia", "Vastharn", "Erynthia", "Lythoria", "Cymeria",
            "Dramoria", "Zephandor", "Halvard", "Nymeris", "Orvantia", "Solandis", "Tarvenia", "Umbrellon", "Xandria", "Ysmaria", "Aldergard", "Bramantia", "Corvantia", "Felmoria"};

    public static String continent(long seed, int i, int j, boolean sky) {
        if (sky) return Dice.roll(seed, i, j, 70) < 0.5 ? "Cielos de " + word(Peoples.ANGEL, seed, i, j, 71) : "Archipiélago Celeste de " + word(Peoples.ANGEL, seed, i, j, 71);
        // Repartidos en una cuadricula de 24: los vecinos nunca se repiten
        int k = Math.floorMod(i * 7 + j * 5 + Dice.pick(seed, 0, 0, 70, 24), 24);
        int lap = Math.floorDiv(i, 24) + Math.floorDiv(j, 24) * 3;
        return CONTINENT[k] + (Math.abs(i) > 11 || Math.abs(j) > 11 || lap != 0 && lap != -1 ? " " + roman(2 + Math.floorMod(i * 13 + j * 7, 8)) : Math.floorMod(i + 3 * j, 4) == 3 ? " Mayor" : "");
    }

    static String roman(int n) { return new String[] {"", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"}[Math.min(10, n)]; }

    private static final String[][] PLACE = {
            {"Llanuras", "Llanos", "Campos", "Campiña"}, {"Praderas", "Prados", "Vegas", "Pastos"}, {"Bosque", "Arboleda", "Floresta", "Soto"},
            {"Bosque Viejo", "Espesura", "Selva Negra", "Umbría"}, {"Jungla", "Selva", "Maraña"}, {"Pantano", "Ciénaga", "Marismas", "Turbera"},
            {"Desierto", "Arenal", "Dunas", "Erg"}, {"Cañones", "Páramo Rojo", "Mesas", "Tierras Rojas"}, {"Sabana", "Dehesa", "Herbazal"},
            {"Tundra", "Páramo Helado", "Yermo Blanco"}, {"Taiga", "Pinar Nevado", "Bosque Boreal"}, {"Montañas", "Cordillera", "Sierra", "Picos", "Macizo"},
            {"Cordillera de los Titanes", "Techo del Mundo", "Espinazo"}, {"Tierras de Ceniza", "Volcanes", "Caldera"}, {"Cerezal", "Valle Rosado", "Laderas en Flor"}};
    private static final String[] OF = {"las Sombras", "los Reyes", "los Susurros", "la Niebla", "los Ancestros", "el Cuervo", "los Lobos", "la Luna", "el Ocaso", "los Caídos",
            "la Serpiente", "los Peregrinos", "el Alba", "las Ánimas", "la Doncella", "los Gigantes", "el Ermitaño", "las Brujas", "la Paz", "los Ciervos", "el Silencio",
            "las Lágrimas", "los Juramentos", "el Viento", "la Espina", "los Olvidados", "la Ceniza", "el Jabalí", "las Espadas", "los Tres Hermanos"};

    private static String of(String what, int race, long seed, int a, int b, int n) {
        if (Dice.roll(seed, a, b, n + 2) < 0.5) return what + " de " + word(race, seed, a, b, n + 3);
        String o = OF[Dice.pick(seed, a, b, n + 4, OF.length)];
        return what + (o.startsWith("el ") ? " del " + o.substring(3) : " de " + o);
    }

    public static String region(Land.Kind kind, int race, long seed, int a, int b) {
        String[] p = PLACE[kind.ordinal()];
        return of(p[Dice.pick(seed, a, b, 80, p.length)], race, seed, a, b, 81);
    }

    public static String named(String what, int race, long seed, int a, int b, int n) { return of(what, race, seed, a, b, n); }

    private static final String[][] QUARTERS = {
            {"Barrio Noble", "Altos", "Colina de los Palacios", "Jardines"}, {"Barrio del Mercado", "Calle Mayor", "Las Lonjas", "Puerta del Comercio"},
            {"Barrio del Consejo", "Las Cortes", "Plaza de la Corona"}, {"Barrio", "Arrabal", "Parroquia", "Vecindad"}, {"Barrio de los Artesanos", "Las Forjas", "Los Telares", "Calle de los Gremios"},
            {"Las Fundiciones", "Barrio de los Hornos", "Las Curtidurías"}, {"Barrio del Puerto", "Los Muelles", "La Marina"}, {"Barrio de Armas", "La Ciudadela", "Los Cuarteles"},
            {"Barrio del Templo", "El Claustro", "Las Campanas"}, {"Barrio de las Escuelas", "La Universidad", "Los Escribanos"}, {"Arrabal", "Las Afueras", "Las Eras", "Camino Viejo"},
            {"Los Callejones", "El Barro", "Las Ratas", "Barrio Hundido", "La Sombra", "Los Desdichados", "El Muladar", "Las Cenizas"}};

    public static String quarter(int kind, int race, long seed, int a, int b) {
        String[] q = QUARTERS[kind];
        String base = q[Dice.pick(seed, a, b, 90, q.length)];
        if (kind == 11) return base;
        return of(base, race, seed, a, b, 91);
    }

    private static final String[] DIVES = {"Taberna del Tuerto", "Mercado de la Medianoche", "Callejón del Degollado", "Posada sin Nombre", "Patio de los Milagros", "Lonja Negra",
            "Casa de las Siete Llaves", "Callejón de los Suspiros", "La Rata Coja", "Mesón del Ahorcado", "Pasaje de las Dagas", "Bodega del Contrabandista"};

    public static String dive(long seed, int a, int b) { return DIVES[Dice.pick(seed, a, b, 95, DIVES.length)]; }

    private static final String[] MOTTO = {"Antes roto que doblado", "La tierra recuerda", "Por la corona y el pan", "Nunca dos veces", "Luz en la noche", "Firmes como la roca",
            "El acero responde", "Siempre en vela", "Sembrar y guardar", "Lo nuestro, nuestro", "Ni un paso atrás", "La palabra basta", "Del mar venimos", "Sangre y juramento", "Alto vuela quien espera", "Nadie sin deuda"};

    public static String motto(long seed, int a, int b) { return MOTTO[Dice.pick(seed, a, b, 97, MOTTO.length)]; }
}
