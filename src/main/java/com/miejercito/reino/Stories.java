package com.miejercito.reino;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;

public final class Stories {
    private Stories() {}

    private static final String[] MALE = {"Alonso", "Bernardo", "Diego", "Rodrigo", "Fernán", "Gonzalo", "Hernando", "Íñigo", "Jimeno", "Lope", "Martín", "Nuño", "Pelayo", "Ramiro", "Sancho", "Tello", "García", "Mateo", "Adrián", "Álvaro", "Andrés", "Antón", "Arnau", "Baltasar", "Bartolomé", "Beltrán", "Bruno", "Ciro", "Cristóbal", "Damián", "Dario", "Domingo", "Elías", "Enrique", "Esteban", "Fadrique", "Fausto", "Federico", "Félix", "Fermín", "Froilán", "Gaspar", "Gil", "Guillermo", "Gutierre", "Héctor", "Hugo", "Ignacio", "Isidro", "Ivo", "Jacobo", "Javier", "Jerónimo", "Joaquín", "Julián", "Lázaro", "Leandro", "Lisandro", "Lorenzo", "Lucas", "Manrique", "Marcos", "Mauro", "Melchor", "Mendo", "Miguel", "Nicolás", "Octavio", "Olmo", "Orlando", "Pascual", "Pedro", "Rafael", "Raimundo", "Ramón", "Rodolfo", "Román", "Rubén", "Salvador", "Santiago", "Saúl", "Sebastián", "Silvano", "Simón", "Teodoro", "Tomás", "Ulises", "Valentín", "Vasco", "Vicente"};
    private static final String[] FEMALE = {"Aldonza", "Beatriz", "Constanza", "Elvira", "Inés", "Jimena", "Leonor", "Mencía", "Sancha", "Teresa", "Urraca", "Violante", "Blanca", "Isabel", "Catalina", "Elena", "Irene", "Lucía", "Adela", "Águeda", "Alba", "Aldara", "Alicia", "Amalia", "Amparo", "Ana", "Andrea", "Ángela", "Antonia", "Araceli", "Aurora", "Bárbara", "Berenguela", "Brianda", "Brígida", "Candela", "Carmen", "Casilda", "Cecilia", "Clara", "Claudia", "Cristina", "Dalia", "Diana", "Dulce", "Edelmira", "Elisa", "Emilia", "Ermengarda", "Estefanía", "Estela", "Eulalia", "Eva", "Fátima", "Flora", "Francisca", "Gadea", "Gala", "Gracia", "Guiomar", "Iria", "Jacinta", "Juana", "Julia", "Laura", "Leire", "Lidia", "Liliana", "Lorena", "Luisa", "Magdalena", "Manuela", "Margarita", "Marina", "Marta", "Matilde", "Mayor", "Mercedes", "Micaela", "Miriam", "Nadia", "Natalia", "Nieves", "Noa", "Nuria", "Olalla", "Olivia", "Paloma", "Paula", "Petronila", "Pilar", "Rebeca", "Rosalía", "Sabina", "Sara", "Silvia", "Sofía", "Susana", "Tecla", "Valeria", "Verónica", "Victoria", "Ximena", "Yolanda", "Zaida"};
    private static final String[] SURNAMES = {"de Valdoro", "Herrero", "de la Vega", "Montenegro", "Robledo", "Castaño", "Villalba", "del Río", "Carrasco", "Peñafiel", "Aguilar", "Torrenegra", "Salcedo", "Olmedo", "de Lara", "Quintana", "Ferrer", "Ibarra", "Soler", "Cifuentes", "Abad", "Acevedo", "Alarcón", "Alcázar", "Almendros", "Arroyo", "Barrientos", "Becerra", "Bermejo", "Cabrera", "Calderón", "Campos", "Cano", "Cardona", "Carvajal", "Cervera", "Cisneros", "Cordero", "Corvera", "Cuesta", "de Alba", "de Castro", "de Haro", "de la Cruz", "de la Fuente", "de Luna", "de Mendoza", "de Ribera", "de Rojas", "del Bosque", "del Valle", "Escobar", "Espinosa", "Fajardo", "Figueroa", "Fonseca", "Galindo", "Gallardo", "Garrido", "Guerrero", "Guzmán", "Hidalgo", "Hurtado", "Infante", "Izquierdo", "Jaramillo", "Ledesma", "Linares", "Lozano", "Maldonado", "Manrique", "Marchena", "Medrano", "Miranda", "Montalvo", "Monroy", "Mora", "Moreda", "Navarrete", "Nieto", "Ocampo", "Olivares", "Ordóñez", "Orellana", "Pacheco", "Palacios", "Pardo", "Paredes", "Pimentel", "Ponce", "Portillo", "Quesada", "Quiroga", "Rincón", "Robles", "Roldán", "Saavedra", "Salazar", "Salinas", "Sandoval", "Santillán", "Sarmiento", "Serrano", "Solís", "Sotomayor", "Tapia", "Tejada", "Toledo", "Torres", "Trujillo", "Ulloa", "Urrutia", "Valcárcel", "Valencia", "Vargas", "Velasco", "Vergara", "Villegas", "Zamora", "Zúñiga"};
    private static final String[] PLACES = {"una aldea de la montaña", "un puerto del sur", "las marismas",
            "una granja junto al río", "una ciudad que ya no existe", "los bosques del norte", "un monasterio aislado",
            "las minas de sal", "una caravana de mercaderes", "la frontera"};
    private static final String[] EVENTS = {"Un incendio se llevó su casa.", "Sobrevivió a una plaga.",
            "Huyó de una deuda familiar.", "Perdió un torneo que creía ganado.", "Salvó a un niño de ahogarse.",
            "Pasó un invierno entero sin apenas comida.", "Aprendió a leer a escondidas.",
            "Fue testigo de la caída de un señor cruel.", "Recorrió medio mundo como grumete.",
            "Encontró un mapa que aún no sabe interpretar."};
    private static final String[] TRAITS = {"Es leal hasta la terquedad.", "Desconfía de los magos.",
            "Canta mientras trabaja.", "Guarda cada moneda.", "Teme a la oscuridad, aunque lo niegue.",
            "Sueña con tener tierras propias.", "No olvida una ofensa.", "Comparte lo poco que tiene."};

    private static String pick(String[] options, Random random) {
        return options[random.nextInt(options.length)];
    }

    /** Elige entre los menos usados, para que los nombres no se repitan. */
    private static String fresh(String[] options, Map<String, Integer> used, Random random) {
        int fewest = Integer.MAX_VALUE;
        List<String> best = new ArrayList<>();
        for (String option : options) {
            int count = used.getOrDefault(option, 0);
            if (count < fewest) {
                fewest = count;
                best.clear();
            }
            if (count == fewest) best.add(option);
        }
        return best.get(random.nextInt(best.size()));
    }

    private static final String[] ANGEL_MALE = {"Ariel", "Cael", "Uriel", "Azael", "Elian", "Haniel", "Jofiel", "Levian", "Micah", "Nathiel", "Oriel", "Rafiel", "Sariel", "Tadiel", "Zadiel", "Zuriel", "Amiel", "Baraquiel", "Dariel", "Evandiel"};
    private static final String[] ANGEL_FEMALE = {"Ariadel", "Aurelia", "Celeste", "Eliane", "Evangelina", "Gabriela", "Isaura", "Lucela", "Mariel", "Noemí", "Orela", "Serafina", "Thaliel", "Umbriel", "Yaliel", "Zafira", "Alais", "Betsabé", "Dariela", "Liriel"};
    private static final String[] ANGEL_SURNAMES = {"de Aurelis", "Alaclara", "del Alba", "Plumablanca", "Cantoclaro", "de las Cumbres", "Vientoalto", "Lumbreclara", "Alagrís", "del Concilio", "Manoabierta", "Altocielo"};
    private static final String[] DEMON_MALE = {"Azkar", "Belem", "Draven", "Ezran", "Gorvan", "Ikaro", "Kazim", "Malkor", "Naharo", "Orias", "Razan", "Sorek", "Tarek", "Ulvar", "Velkar", "Xarel", "Zagan", "Amduk", "Brasko", "Kaím"};
    private static final String[] DEMON_FEMALE = {"Ishtara", "Naama", "Azura", "Brasa", "Dalila", "Ember", "Ishara", "Kalia", "Lilit", "Morana", "Nyx", "Rahaba", "Sabra", "Tamar", "Vashti", "Xenia", "Zahra", "Zulema", "Ravenna", "Kira"};
    private static final String[] DEMON_SURNAMES = {"de Brasamar", "Cuernonegro", "Ascuaviva", "del Noveno Hogar", "Cenizal", "Tejedor", "Colaparda", "de los Callados", "Humoalto", "Rescoldo", "Fraguahonda", "Cuernorroto"};
    private static final String[] KITSUNE_MALE = {"Akio", "Daichi", "Haru", "Hayato", "Hiro", "Isamu", "Kaito", "Kenta", "Kohaku", "Makoto", "Nao", "Ren", "Riku", "Ryo", "Shiro", "Sora", "Takeo", "Toma", "Yuki", "Yuto"};
    private static final String[] KITSUNE_FEMALE = {"Aiko", "Akari", "Aoi", "Chiyo", "Emi", "Hana", "Hikari", "Himari", "Kaede", "Kiku", "Kiyomi", "Mei", "Michiko", "Mio", "Natsuki", "Rin", "Sakura", "Suzu", "Tamami", "Yume"};
    private static final String[] KITSUNE_SURNAMES = {"Inari", "Kazehaya", "Kitamura", "Kuzunoha", "Mizuhara", "Morikawa", "Shirayuki", "Tachibana", "Tsukino", "Yamabuki", "Hoshizora", "Akatsuki"};

    public static String firstName(Race race, boolean female, Map<String, Integer> used, Random random) {
        return fresh(switch (race) {
            case ANGEL -> female ? ANGEL_FEMALE : ANGEL_MALE;
            case DEMON -> female ? DEMON_FEMALE : DEMON_MALE;
            case KITSUNE -> female ? KITSUNE_FEMALE : KITSUNE_MALE;
            default -> female ? FEMALE : MALE;
        }, used, random);
    }

    public static String surname(Race race, Map<String, Integer> used, Random random) {
        return fresh(switch (race) {
            case ANGEL -> ANGEL_SURNAMES;
            case DEMON -> DEMON_SURNAMES;
            case KITSUNE -> KITSUNE_SURNAMES;
            default -> SURNAMES;
        }, used, random);
    }

    public static String surname(Random random) { return pick(SURNAMES, random); }

    public static String past(Random random) {
        return "Creció en " + pick(PLACES, random) + ". " + pick(EVENTS, random) + " " + pick(TRAITS, random);
    }
}
