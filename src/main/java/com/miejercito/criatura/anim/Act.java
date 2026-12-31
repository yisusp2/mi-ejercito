package com.miejercito.criatura.anim;

/**
 * Gestos del Quebrantacumbres. El servidor decide cual toca y cuando empieza; el cliente lo dibuja, y los golpes caen en
 * el tick {@link #hit} del propio gesto, asi que lo que se ve y lo que pasa van siempre a la vez.
 */
public enum Act {
    NONE(0, Clip.of(1)),
    /** Levanta la cabeza y mira a lo lejos. */
    WATCH(0, Clip.of(90, "NECK 0:0 14:-17 70:-15 90:0", "HEAD 0:0 14:7 70:5 90:0", "HEAD_YAW 0:0 22:24 40:26 60:-28 76:-26 90:0",
            "NECK_YAW 0:0 24:14 42:14 62:-16 76:-14 90:0", "CHEST 0:0 14:-3 72:-3 90:0", "EARS 0:0 10:-14 78:-14 90:0", "TAIL_YAW 0:0 30:14 60:-14 90:0")),
    /** Huele el suelo, avanzando la nariz a tirones. */
    SNIFF(0, Clip.of(64, "NECK 0:0 14:44 50:43 64:0", "HEAD 0:0 14:20 20:14 25:22 30:14 35:22 40:15 50:20 64:0", "HEAD_YAW 0:0 18:-12 34:14 50:-4 64:0",
            "CHEST 0:0 14:9 50:9 64:0", "Y 0:0 14:-5 50:-5 64:0", "JAW 0:0 18:0 21:4 24:0 27:4 30:0 33:4 36:0 39:4 42:0 64:0", "RFZ 0:0 10:5 52:5 64:0", "RFY 0:0 5:4 10:0 64:0", "EARS 0:0 14:10 50:10 64:0")),
    /** Se sacude de la cabeza a la grupa. */
    SHAKE(0, Clip.of(30, "HEAD_ROLL 0:0 4:26 7:-28 10:26 13:-24 16:18 20:-9 30:0", "HEAD_YAW 0:0 5:-14 8:14 11:-14 14:12 18:-6 30:0", "NECK 0:0 4:10 20:8 30:0",
            "NECK_ROLL 0:0 5:12 8:-13 11:12 14:-11 18:7 30:0", "ROLL 0:0 7:3 10:-4 13:4 16:-4 19:3 22:-2 30:0", "EARS 0:0 4:26 22:20 30:0", "LIDS 0:0 3:100 22:100 26:0 30:0",
            "TAIL_YAW 0:0 9:22 13:-24 17:22 21:-14 30:0", "JAW 0:0 5:7 20:5 30:0")),
    /** Mueve los cuernos de un lado a otro, midiendo a quien tiene delante. */
    HORNS(0, Clip.of(44, "NECK 0:0 8:20 32:20 44:0", "HEAD 0:0 8:26 32:26 44:0", "HEAD_ROLL 0:0 13:20 21:-22 30:16 44:0", "HEAD_YAW 0:0 13:16 21:-18 30:12 44:0", "NECK_YAW 0:0 13:9 21:-10 30:7 44:0",
            "CHEST 0:0 8:6 32:6 44:0", "JAW 0:0 8:6 32:6 44:0", "EARS 0:0 8:18 34:18 44:0")),
    /** Escarba la roca con una mano. */
    SCRATCH(0, Clip.of(58, "NECK 0:0 10:26 48:26 58:0", "HEAD 0:0 10:12 48:12 58:0", "CHEST 0:0 10:6 48:6 58:0", "ROLL 0:0 8:-4 48:-4 58:0", "X 0:0 8:-5 48:-5 58:0", "Y 0:0 8:-3 48:-3 58:0",
            "LFZ 0:0 8:26 15:-16 20:26 27:-16 32:26 39:-16 44:14 52:0 58:0", "LFY 0:0 5:16 8:5 9:0 15:0 18:15 20:5 21:0 27:0 30:15 32:5 33:0 39:0 42:12 48:0 58:0",
            "LFP 0:0 6:-22 9:12 15:26 18:0 21:12 27:26 30:0 33:12 39:26 44:0 58:0", "TAIL_YAW 0:0 12:12 24:-12 36:12 48:-10 58:0")),
    /** Ha visto algo: cabeza alta, cuernos al frente y grunido. */
    ALERT(0, Clip.of(40, "NECK 0:0 6:-22 28:-19 40:0", "HEAD 0:0 6:10 14:16 28:15 40:0", "CHEST 0:0 6:-4 28:-3 40:0", "Y 0:0 6:3 28:2 40:0", "JAW 0:0 9:0 13:13 26:11 34:0 40:0",
            "EARS 0:0 5:-18 14:16 30:16 40:0", "TAIL 0:0 7:-20 30:-14 40:0", "HEAD_ROLL 0:0 16:4 24:-3 40:0")),
    /** Rugido de aviso: se planta, baja los cuernos y abre las fauces. */
    ROAR(0, Clip.of(56, "Y 0:0 8:-3 14:-9 42:-8 56:0", "Z 0:0 8:-7 15:6 42:5 56:0", "CHEST 0:0 8:-8 15:9 42:8 56:0", "NECK 0:0 8:-26 15:12 40:10 56:0", "HEAD 0:0 8:4 15:-38 22:-43 40:-38 56:0",
            "HEAD_ROLL 0:0 18:5 24:-6 30:6 36:-4 44:0 56:0", "JAW 0:0 9:4 15:40 38:36 47:6 56:0", "EARS 0:0 8:20 44:20 56:0", "TAIL 0:0 10:-26 42:-22 56:0", "HIPS 0:0 15:-4 42:-4 56:0",
            "LFX 0:0 12:6 44:6 56:0", "LFY 0:0 6:8 11:0 46:0 50:4 56:0", "LFZ 0:0 12:9 44:9 56:0", "RFX 0:0 17:-6 44:-6 56:0", "RFY 0:0 12:7 16:0 48:0 52:4 56:0", "RFZ 0:0 17:8 44:8 56:0")),
    /** Baja la cabeza, carga el peso atras y escarba: viene la embestida. */
    BRACE(0, Clip.of(22, "Y 0:0 10:-8 22:-10", "Z 0:0 14:-14 22:-17", "PITCH 0:0 10:4 22:5", "CHEST 0:0 10:7 22:9", "NECK 0:0 9:9 22:11", "HEAD 0:0 9:3 22:4", "JAW 0:0 8:8 22:5", "EARS 0:0 6:24 22:24",
            "TAIL 0:0 10:-28 22:-32", "RFZ 0:0 6:16 11:-16 14:12 19:-12 22:0", "RFY 0:0 3:12 6:3 7:0 11:0 13:9 14:2 15:0 19:0 21:4 22:0", "RFP 0:0 4:-16 7:8 11:24 14:4 19:22 22:0")),
    /** Embestida: el paso lo pone la carrera; el gesto mantiene los cuernos por delante. */
    CHARGE(0, Clip.loop(20, "Y 0:-7 20:-7", "CHEST 0:7 20:7", "NECK 0:9 10:11 20:9", "HEAD 0:5 10:3 20:5", "JAW 0:7 20:7", "EARS 0:26 20:26", "TAIL 0:-34 20:-34")),
    /** Remata la embestida con un cabezazo hacia arriba y frena clavando las patas. */
    GORE(3, Clip.of(26, "NECK 0:18 3:12 7:-24 13:-14 26:0", "HEAD 0:15 3:10 7:-22 13:-4 26:0", "CHEST 0:7 3:9 8:-9 15:2 26:0", "Y 0:-7 3:-9 8:2 14:-9 26:0", "Z 0:0 5:12 12:-9 26:0", "PITCH 0:0 6:-3 12:-7 26:0",
            "HEAD_ROLL 0:0 7:12 14:-3 26:0", "JAW 0:7 5:16 14:4 26:0", "LFZ 0:0 9:15 18:13 26:0", "RFZ 0:0 11:17 18:15 26:0", "EARS 0:26 14:16 26:0", "TAIL 0:-34 10:-6 26:0", "HIPS 0:0 11:8 26:0")),
    /** Frena sin haber alcanzado a nadie. */
    SKID(0, Clip.of(24, "NECK 0:18 7:-10 24:0", "HEAD 0:15 7:10 24:0", "PITCH 0:0 5:-8 12:-7 24:0", "Y 0:-7 6:-12 14:-7 24:0", "Z 0:0 6:-10 24:0", "LFZ 0:0 5:20 14:18 24:0", "RFZ 0:0 6:16 14:15 24:0",
            "LFP 0:0 5:-14 14:-10 24:0", "RFP 0:0 6:-14 14:-10 24:0", "LHZ 0:0 6:12 24:0", "RHZ 0:0 6:16 24:0", "JAW 0:7 8:12 24:0", "TAIL 0:-34 8:12 24:0", "EARS 0:26 24:0")),
    /** Zarpazo con la izquierda: se alza, abre el hombro y barre. */
    SWIPE_LEFT(9, swipe(true)),
    SWIPE_RIGHT(9, swipe(false)),
    /** Mordisco: recoge el cuello y lanza la cabeza. */
    BITE(7, Clip.of(20, "NECK 0:0 4:-20 7:10 10:8 20:0", "HEAD 0:0 4:-14 7:-26 9:-10 20:0", "CHEST 0:0 4:-6 7:9 20:0", "Z 0:0 4:-8 7:15 11:11 20:0", "Y 0:0 4:1 7:-6 20:0", "JAW 0:0 4:36 6:42 8:2 9:0 20:0",
            "HEAD_ROLL 0:0 8:0 10:13 12:-13 14:7 20:0", "EARS 0:0 3:24 15:20 20:0", "LFZ 0:0 6:13 13:12 20:0", "LFY 0:0 4:8 7:0 14:0 17:4 20:0", "TAIL 0:0 7:-20 20:0")),
    /** Salta hacia atras sin perder la cara. */
    BACKSTEP(0, Clip.of(16, "Y 0:0 3:-9 7:5 11:-6 16:0", "PITCH 0:0 3:4 7:-7 16:0", "NECK 0:0 4:14 16:0", "HEAD 0:0 4:10 16:0", "JAW 0:0 4:14 12:9 16:0", "LOOSE 0:0 3:0 5:55 8:50 10:0 16:0", "LFZ 0:0 4:12 9:14 16:0", "RFZ 0:0 4:10 9:14 16:0",
            "EARS 0:0 3:24 16:0", "TAIL 0:0 6:-16 16:0")),
    /** Encaja un golpe. */
    FLINCH(0, Clip.of(12, "HEAD_YAW 0:0 2:17 6:-5 12:0", "NECK 0:0 2:-11 6:4 12:0", "NECK_YAW 0:0 2:11 12:0", "ROLL 0:0 2:-5 6:2 12:0", "X 0:0 2:-5 12:0", "Y 0:0 3:-5 12:0", "JAW 0:0 2:20 7:5 12:0", "LIDS 0:0 1:90 6:0 12:0", "EARS 0:0 2:28 12:0")),
    /** Jadea y recupera el aliento. */
    PANT(0, Clip.of(48, "NECK 0:0 8:19 40:18 48:0", "HEAD 0:0 8:-6 40:-6 48:0", "JAW 0:0 6:15 11:7 16:16 21:7 26:15 31:7 36:13 48:0", "Y 0:0 6:-3 11:-6 16:-3 21:-6 26:-3 31:-6 36:-3 48:0", "CHEST 0:0 6:1 11:4 16:1 21:4 26:1 31:4 36:1 48:0",
            "LIDS 0:0 10:35 38:30 48:0", "EARS 0:0 8:12 48:0", "TAIL 0:0 8:8 48:0")),
    /** Se despereza al despertar: cabeza, estiron y bostezo. */
    WAKE(0, Clip.of(60, "NECK 0:0 12:-9 26:-20 40:-14 60:0", "HEAD 0:0 12:0 28:-22 40:-6 60:0", "JAW 0:0 18:0 28:40 37:36 44:2 60:0", "LIDS 0:60 10:20 20:0 26:90 38:80 44:0 60:0", "EARS 0:0 10:-10 28:22 44:0 60:0", "HEAD_ROLL 0:0 30:7 44:-4 60:0")),
    /** Se desploma de lado. */
    DEATH(0, Clip.of(44, "NECK 0:0 5:-22 14:18 26:24 44:22", "HEAD 0:0 5:-14 16:12 28:4 44:2", "HEAD_ROLL 0:0 16:14 30:20 44:20", "JAW 0:0 5:34 16:20 34:13 44:12", "Y 0:0 7:-9 15:-30 24:-60 28:-57 32:-61 44:-61", "ROLL 0:0 7:5 15:16 24:74 28:80 32:78 44:78",
            "X 0:0 14:-6 26:-30 44:-32", "PITCH 0:0 7:7 15:9 26:0 44:0", "LOOSE 0:0 11:0 24:100 44:100", "LFX 0:0 16:0 28:-26 44:-30", "LHX 0:0 16:0 28:-22 44:-26", "LFZ 0:0 10:10 24:20 44:18", "RFZ 0:0 10:-6 24:12 44:12", "RFP 0:0 24:30 44:34", "LFP 0:0 24:24 44:28",
            "LHZ 0:0 24:-10 44:-12", "RHZ 0:0 24:8 44:6", "LHP 0:0 24:26 44:30", "RHP 0:0 24:30 44:34", "LIDS 0:0 5:50 9:0 22:60 34:100 44:100", "TAIL 0:0 8:-20 26:18 44:18", "EARS 0:0 5:24 30:10 44:8"));

    public final Clip clip;
    /** Tick del gesto en el que cae el golpe. */
    public final int hit;

    Act(int hit, Clip clip) {
        this.clip = clip;
        this.hit = hit;
    }

    public int length() { return clip.length; }

    private static Clip swipe(boolean left) {
        int s = left ? 1 : -1;
        String f = left ? "LF" : "RF", o = left ? "RF" : "LF";
        return Clip.of(24, "Y 0:0 5:5 10:-6 24:0", "PITCH 0:0 5:-15 10:4 24:0", "Z 0:0 5:-5 10:9 24:0", "YAW 0:0 5:" + 9 * s + " 10:" + -13 * s + " 24:0", "ROLL 0:0 5:" + 7 * s + " 10:" + -6 * s + " 24:0",
                "CHEST_YAW 0:0 5:" + 9 * s + " 10:" + -12 * s + " 24:0", "NECK 0:0 5:4 10:10 24:0", "NECK_YAW 0:0 5:" + -8 * s + " 10:" + 12 * s + " 24:0", "HEAD_YAW 0:0 5:" + -9 * s + " 10:" + 12 * s + " 24:0",
                "HEAD 0:0 5:8 10:0 24:0", "JAW 0:0 5:18 10:26 17:6 24:0", "EARS 0:0 4:22 18:18 24:0", "TAIL_YAW 0:0 6:" + -16 * s + " 12:" + 20 * s + " 24:0",
                f + "X 0:0 6:" + 30 * s + " 9:" + 4 * s + " 12:" + -30 * s + " 17:" + -12 * s + " 24:0", f + "Y 0:0 6:66 9:52 12:20 16:0 24:0", f + "Z 0:0 6:30 9:52 12:36 17:14 24:0", f + "P 0:0 6:-52 9:-24 12:26 17:0 24:0",
                o + "Z 0:0 7:8 16:8 24:0", o + "X 0:0 7:" + -4 * s + " 24:0");
    }
}
