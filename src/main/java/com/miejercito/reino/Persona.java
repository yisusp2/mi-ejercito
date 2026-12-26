package com.miejercito.reino;

import java.util.List;
import java.util.Random;

/** Personalidad y biografia. Salen de la identidad, asi que no cambian nunca. */
public record Persona(Trait trait, String village, String parentsTrade, String childhood, String turningPoint,
                      String reason, String dream, String fear, String likes, String secret) {

    public enum Trait {
        BRAVE("valiente", "¡A tus órdenes!", "Que vengan, no les tengo miedo."),
        SHY("tímido", "Eh... hola.", "Perdona, me cuesta hablar."),
        CHEERFUL("alegre", "¡Qué alegría verte!", "Hoy es un buen día, ¿no crees?"),
        GRUMPY("gruñón", "¿Y ahora qué quieres?", "Siempre hay algo que molesta."),
        WISE("sabio", "Saludos. Te escucho.", "Quien espera, ve pasar las tormentas."),
        AMBITIOUS("ambicioso", "Un placer. ¿Hay algún ascenso a la vista?", "Algún día mandaré yo en algo."),
        LOYAL("leal", "Siempre a tu lado.", "Mi palabra vale más que el oro."),
        CURIOUS("curioso", "¡Hola! ¿De dónde vienes?", "¿Has visto qué hay más allá de las colinas?");

        public final String label, greeting, remark;

        Trait(String label, String greeting, String remark) {
            this.label = label;
            this.greeting = greeting;
            this.remark = remark;
        }
    }

    private static final String[] VILLAGES = {"Fuenclara", "Robleda", "Puerto Sal", "Valdehierro", "Las Brumas",
            "Peñalta", "Vado Viejo", "Torre Ceniza", "Aldea del Cuervo", "Mirasierra", "Juncal", "Cañada Honda"};
    private static final String[] TRADES = {"pastores", "pescadores", "herreros", "mercaderes ambulantes",
            "molineros", "guardabosques", "escribanos", "mineros", "curanderos", "soldados retirados"};
    private static final String[] CHILDHOODS = {"pasó la niñez correteando entre las ovejas",
            "aprendió a nadar antes que a andar", "se crió oyendo historias de dragones junto al fuego",
            "trabajó desde muy pronto para ayudar en casa", "se escapaba a explorar ruinas",
            "era quien cuidaba de sus hermanos", "vivía metiéndose en líos con los vecinos",
            "soñaba mirando las caravanas pasar"};
    private static final String[] TURNS = {"una riada arrasó el pueblo", "una guerra entre señores lo cambió todo",
            "un viajero le enseñó que había un mundo enorme", "una mala cosecha dejó la casa sin pan",
            "salvó a un vecino de un incendio y se ganó un nombre", "perdió una apuesta que le costó sus tierras",
            "un sabio le enseñó a leer las estrellas", "se perdió tres semanas en el bosque"};
    private static final String[] REASONS = {"buscando un lugar donde empezar de cero", "siguiendo a una caravana",
            "porque oyó que aquí pagan puntualmente", "huyendo de un antiguo señor", "en busca de aventuras",
            "para mandar dinero a los suyos", "por una corazonada", "porque se le rompió el carro cerca"};
    private static final String[] DREAMS = {"tener una casa con huerto", "ver el mar del norte",
            "que canten canciones sobre sus hazañas", "abrir una posada", "forjar una espada legendaria",
            "formar una familia grande", "escribir un libro", "llegar a la nobleza"};
    private static final String[] FEARS = {"las arañas", "morir sin que nadie lo recuerde", "el agua profunda",
            "los creepers", "quedarse sin nadie", "la oscuridad de las cuevas", "volver a pasar hambre", "las tormentas"};
    private static final String[] LIKES = {"el pan recién hecho", "cantar", "pescar al amanecer", "los chismes",
            "los caballos", "tallar madera", "las tartas de calabaza", "contar chistes malos"};
    private static final String[] SECRETS = {"tiene un mapa que nunca ha enseñado a nadie",
            "no sabe nadar, aunque dice que sí", "escribe poemas a escondidas", "una vez robó una gallina",
            "le asusta la sangre", "guarda monedas bajo una tabla suelta", "finge entender de caballos",
            "habla dormido"};

    public static Persona of(Person person) {
        Random r = new Random(person.id.getMostSignificantBits() ^ person.id.getLeastSignificantBits());
        return new Persona(Trait.values()[r.nextInt(Trait.values().length)], one(VILLAGES, r), one(TRADES, r),
                one(CHILDHOODS, r), one(TURNS, r), one(REASONS, r), one(DREAMS, r), one(FEARS, r), one(LIKES, r),
                one(SECRETS, r));
    }

    private static String one(String[] options, Random r) { return options[r.nextInt(options.length)]; }

    public List<String> story() {
        return List.of("Carácter: " + trait.label + ". Le gusta " + likes + ".",
                "Origen: " + village + ", en una familia de " + parentsTrade + ".",
                "De pequeño " + childhood + ", hasta que " + turningPoint + ".",
                "Llegó " + reason + ". Sueña con " + dream + " y teme " + fear + ".");
    }

    /** Lo bien que congenian dos caracteres. */
    public static int compatibility(Trait a, Trait b) {
        if (a == b) return a == Trait.GRUMPY || a == Trait.AMBITIOUS ? -3 : 5;
        if (a == Trait.GRUMPY || b == Trait.GRUMPY) return -2;
        if (a == Trait.CHEERFUL || b == Trait.CHEERFUL) return 4;
        return 2;
    }
}
