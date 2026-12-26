package com.miejercito.reino;

import java.util.Random;

public final class Stories {
    private Stories() {}

    private static final String[] MALE = {"Alonso", "Bernardo", "Diego", "Rodrigo", "Fernán", "Gonzalo", "Hernando",
            "Íñigo", "Jimeno", "Lope", "Martín", "Nuño", "Pelayo", "Ramiro", "Sancho", "Tello", "García", "Mateo"};
    private static final String[] FEMALE = {"Aldonza", "Beatriz", "Constanza", "Elvira", "Inés", "Jimena", "Leonor",
            "Mencía", "Sancha", "Teresa", "Urraca", "Violante", "Blanca", "Isabel", "Catalina", "Elena", "Irene", "Lucía"};
    private static final String[] SURNAMES = {"de Valdoro", "Herrero", "de la Vega", "Montenegro", "Robledo",
            "Castaño", "Villalba", "del Río", "Carrasco", "Peñafiel", "Aguilar", "Torrenegra", "Salcedo", "Olmedo",
            "de Lara", "Quintana", "Ferrer", "Ibarra", "Soler", "Cifuentes"};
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

    public static String firstName(boolean female, Random random) {
        return pick(female ? FEMALE : MALE, random);
    }

    public static String surname(Random random) { return pick(SURNAMES, random); }

    public static String past(Random random) {
        return "Creció en " + pick(PLACES, random) + ". " + pick(EVENTS, random) + " " + pick(TRAITS, random);
    }
}
