package com.miejercito.mundo.atlas;

/**
 * Que pueblos viven en un reino y como. Los numeros de raza son los de {@code Race}: 0 humanos, 1 elfos, 2 enanos,
 * 3 a 5 gente bestia (perro, gato y lobo), 6 angeles, 7 demonios y 8 kitsune.
 */
public final class Peoples {
    private Peoples() {}

    public static final int HUMAN = 0, ELF = 1, DWARF = 2, DOG = 3, CAT = 4, WOLF = 5, ANGEL = 6, DEMON = 7, KITSUNE = 8, COUNT = 9;
    public static final String[] NAMES = {"Humanos", "Elfos", "Enanos", "Gente perro", "Gente gato", "Gente lobo", "Ángeles", "Demonios", "Kitsune"};

    /** Lo a gusto que esta cada raza en cada paisaje (orden de {@link Land.Kind}). */
    private static final int[][] LIKES = {
            //PLAIN MEAD FOR DEN JUN SWA DES BAD SAV TUN TAI MOU TIT VOL CHE
            {10, 9, 6, 2, 2, 2, 4, 2, 5, 2, 3, 2, 1, 1, 4},
            {1, 4, 9, 12, 7, 3, 0, 0, 1, 0, 4, 1, 0, 0, 8},
            {0, 1, 1, 1, 0, 0, 1, 4, 0, 4, 4, 14, 12, 6, 0},
            {7, 7, 4, 1, 1, 2, 1, 1, 4, 1, 1, 1, 0, 0, 1},
            {1, 2, 1, 1, 7, 2, 8, 4, 8, 0, 0, 1, 0, 0, 2},
            {1, 1, 4, 5, 0, 2, 0, 0, 0, 9, 10, 4, 2, 0, 0},
            {1, 1, 1, 0, 0, 0, 1, 0, 1, 2, 1, 3, 3, 0, 2},
            {1, 0, 0, 2, 0, 6, 4, 11, 1, 1, 1, 2, 3, 14, 0},
            {1, 2, 5, 5, 2, 0, 0, 0, 0, 0, 2, 2, 0, 0, 14}};

    /** Los pueblos de un reino segun sus paisajes: de cada cien habitantes, cuantos son de cada raza. */
    public static int[] of(long seed, int id, int n, int[] kinds, boolean sky) {
        double[] weight = new double[COUNT];
        int total = 0;
        for (int k : kinds) total += k;
        for (int r = 0; r < COUNT; r++) {
            double w = 0.15;
            for (int k = 0; k < kinds.length; k++) w += LIKES[r][k] * (double) kinds[k] / Math.max(1, total);
            weight[r] = Math.pow(w, 1.25);
        }
        if (sky) {
            java.util.Arrays.fill(weight, 0.4);
            weight[ANGEL] = 400;
        }
        int main = draw(weight, Dice.roll(seed, id, n, 1));
        double kind = Dice.roll(seed, id, n, 2);
        // Uno de cada seis es un crisol; en los demas hay una raza que manda en numero
        boolean blend = !sky && kind < 0.17;
        double major = blend ? 24 + 14 * Dice.roll(seed, id, n, 3) : 48 + 44 * Dice.roll(seed, id, n, 3);
        double[] share = new double[COUNT];
        weight[main] = 0;
        int guests = blend ? 5 + Dice.pick(seed, id, n, 4, 3) : 2 + Dice.pick(seed, id, n, 4, 4);
        double sum = 0;
        for (int g = 0; g < guests; g++) {
            double[] open = new double[COUNT];
            // Las razas vecinas pesan mas, pero cualquiera puede haber emigrado
            for (int r = 0; r < COUNT; r++) open[r] = r == main || share[r] > 0 ? 0 : weight[r] + 1.2;
            int r = draw(open, Dice.roll(seed, id, n, 10 + g));
            share[r] = 0.25 + Dice.roll(seed, id, n, 20 + g);
            sum += share[r];
        }
        int[] out = new int[COUNT];
        int left = 100;
        for (int r = 0; r < COUNT; r++) {
            if (r == main) continue;
            out[r] = (int) Math.round(share[r] / sum * (100 - major));
            left -= out[r];
        }
        out[main] = left;
        return out;
    }

    private static int draw(double[] weight, double roll) {
        double total = 0;
        for (double w : weight) total += w;
        roll *= total;
        for (int i = 0; i < weight.length; i++) {
            roll -= weight[i];
            if (roll < 0) return i;
        }
        return 0;
    }

    /** Una raza al azar segun esos porcentajes. */
    public static int draw(int[] percent, double roll) {
        double[] w = new double[percent.length];
        for (int i = 0; i < w.length; i++) w[i] = percent[i];
        return draw(w, roll);
    }

    public static int main(int[] percent) {
        int best = 0;
        for (int i = 1; i < percent.length; i++) if (percent[i] > percent[best]) best = i;
        return best;
    }

    /** El mismo reparto con matices propios: cada ciudad y cada barrio tienen su mezcla. */
    public static int[] vary(int[] base, long seed, int a, int b, double spread, int favoured) {
        double[] w = new double[COUNT];
        double sum = 0;
        for (int r = 0; r < COUNT; r++) {
            w[r] = base[r] * Math.exp((Dice.roll(seed, a, b, 40 + r) - 0.5) * 2 * spread);
            if (r == favoured) w[r] = Math.max(w[r], 3) * 3 + 90;
            sum += w[r];
        }
        int[] out = new int[COUNT];
        int left = 100;
        for (int r = 0; r < COUNT; r++) left -= out[r] = (int) (w[r] / sum * 100);
        out[favoured >= 0 ? favoured : main(base)] += left;
        return out;
    }

    /** "Humanos 64 %, Elfos 20 %, Enanos 16 %". */
    public static String describe(int[] percent, int most) {
        StringBuilder out = new StringBuilder();
        int[] left = percent.clone();
        for (int i = 0; i < most; i++) {
            int r = main(left);
            if (left[r] <= 0) break;
            out.append(i == 0 ? "" : ", ").append(NAMES[r]).append(' ').append(left[r]).append(" %");
            left[r] = 0;
        }
        return out.toString();
    }

    private static final String[][] GOVERNMENTS = {
            {"monarquía hereditaria", "monarquía con cortes de estamentos", "corona electiva entre casas nobles", "regencia de un consejo mercantil"},
            {"consejo de ancianos presidido por la corona", "monarquía sagrada del bosque", "corona electiva entre casas antiguas"},
            {"reino de clanes bajo el martillo real", "consejo de gremios y clanes", "monarquía de las salas profundas"},
            {"asamblea de manadas y corona", "liga de burgos leales a la corona"},
            {"corte de casas rivales", "sultanato de caravanas"},
            {"jefatura de manadas", "corona ganada en duelo ante los clanes"},
            {"coros y jerarquías bajo un trono", "teocracia de los santuarios"},
            {"trono conquistado y pactos de sangre", "señorío de fortalezas", "consejo de archiduques"},
            {"corte de las colas ancianas", "monarquía de los santuarios"}};
    private static final String[][] CUSTOMS = {
            {"ferias de la cosecha", "justas de primavera", "cofradías de oficio", "romerías a la catedral", "juras de banderas", "noche de hogueras"},
            {"noches de cantos bajo los grandes árboles", "siembra ritual de un árbol por cada nacimiento", "duelos de poesía", "fiesta de la primera luna", "archivos familiares de siglos"},
            {"brindis por los antepasados", "concurso de forja anual", "banquetes de las salas profundas", "juramentos sobre el yunque", "día sin luz en las minas"},
            {"carreras de relevos entre burgos", "pan compartido con el forastero", "rondas nocturnas con canciones", "hermandades de guardia"},
            {"mercados nocturnos", "siestas sagradas", "danzas en las azoteas", "tatuajes de mercader", "regateo como cortesía"},
            {"cacerías de invierno", "aullido del solsticio", "pruebas de nieve para los jóvenes", "consejos junto al fuego"},
            {"vuelo del alba", "vigilias de silencio", "ofrendas de luz", "coros al cambiar la estación"},
            {"pactos escritos en obsidiana", "festival de las brasas", "duelos de honor en la plaza", "máscaras de ceniza"},
            {"desfile de farolillos", "ofrendas de arroz en los santuarios", "cuentos a medianoche", "baile de las máscaras"}};

    public static String government(long seed, int id, int n, int race) {
        return GOVERNMENTS[race][Dice.pick(seed, id, n, 61, GOVERNMENTS[race].length)];
    }

    /** Dos costumbres de la raza mayoritaria y una de la primera minoria. */
    public static String customs(long seed, int id, int n, int[] percent) {
        int main = main(percent);
        int[] rest = percent.clone();
        rest[main] = 0;
        int second = main(rest), a = Dice.pick(seed, id, n, 62, CUSTOMS[main].length), b = (a + 1 + Dice.pick(seed, id, n, 63, CUSTOMS[main].length - 1)) % CUSTOMS[main].length;
        return CUSTOMS[main][a] + ", " + CUSTOMS[main][b] + (rest[second] > 5 ? " y " + CUSTOMS[second][Dice.pick(seed, id, n, 64, CUSTOMS[second].length)] : "");
    }
}
