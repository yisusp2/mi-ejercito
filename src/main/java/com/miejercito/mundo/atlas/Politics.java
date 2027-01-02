package com.miejercito.mundo.atlas;

import java.util.*;

/**
 * Lo que pasa entre los reinos con el tiempo: tratos, rencillas, guerras, conquistas, vasallajes y migraciones. Parte de lo
 * que dice el atlas y solo guarda lo que ha cambiado. No sabe nada del juego: se le cuenta que ha pasado un dia y actua.
 */
public final class Politics {
    public enum State {
        PEACE("Paz"), ALLIANCE("Alianza"), TRADE("Pacto comercial"), NEUTRAL("Neutralidad"), TENSION("Tensión"), RIVALRY("Rivalidad"), WAR("Guerra"), TRUCE("Tregua"),
        SURRENDER("Rendición"), VASSALAGE("Vasallaje");

        public final String label;

        State(String label) { this.label = label; }

        public boolean friendly() { return this == ALLIANCE || this == TRADE || this == PEACE || this == VASSALAGE; }
    }

    /** La relacion entre dos reinos. */
    public static final class Bond {
        public State state = State.NEUTRAL;
        /** De -100 a 100. */
        public int score;
        public long since, until;
        public String cause = "";
        /** En un vasallaje, quien manda. */
        public String lord = "";
    }

    public static final class War {
        public int id;
        /** Quien la empezo y contra quien. */
        public String attacker = "", defender = "", cause = "";
        public long since;
        /** De -100 (pierde quien ataco) a 100. */
        public double score;
        public int battles;
        /** Dominio en el que se combate ahora. */
        public String front = "";

        public boolean has(String realm) { return attacker.equals(realm) || defender.equals(realm); }

        public String enemy(String realm) { return attacker.equals(realm) ? defender : attacker; }
    }

    public record News(long day, String text, String continent) {}

    public final Atlas atlas;
    public final Map<String, Bond> bonds = new TreeMap<>();
    public final List<War> wars = new ArrayList<>();
    /** Dominios que ya no son de quien eran, y los que esta ocupando un enemigo. */
    public final Map<String, String> owners = new TreeMap<>(), occupied = new TreeMap<>();
    /** Lo que le queda a cada reino de su fuerza, de 0 a 1; y como ha cambiado su poblacion, en tantos por uno. */
    public final Map<String, Double> vigour = new TreeMap<>(), growth = new TreeMap<>();
    /** Gente que se ha mudado: por dominio, puntos porcentuales ganados por cada raza. */
    public final Map<String, int[]> moved = new TreeMap<>();
    /** Continentes en los que ya corre la historia. */
    public final Set<String> active = new TreeSet<>();
    public final List<News> news = new ArrayList<>();
    /** Campamentos levantados, por dominio (x:y:z:guerra), y casas que ya ha castigado cada guerra. */
    public final Map<String, String> camps = new TreeMap<>();
    public final Set<String> ruins = new TreeSet<>();
    public long day = -1;
    public int next = 1;
    /** Sube cada vez que cambia una frontera o un estado: asi se sabe que mapas hay que repintar. */
    public int version;
    private volatile Set<Long> hostile = Set.of();
    private final Map<String, Map<Integer, Set<Integer>>> borders = new HashMap<>();

    public Politics(Atlas atlas) { this.atlas = atlas; }

    // ---------- Claves ----------

    public static String tag(Continent c) { return (c.heaven != null ? "c" : "t") + c.ci + ":" + c.cj; }

    public static String key(Continent c, int domain) { return tag(c) + "#" + domain; }

    public Continent continent(String tag) {
        String[] p = tag.substring(1).split("[:#]");
        int i = Integer.parseInt(p[0]), j = Integer.parseInt(p[1]);
        return tag.charAt(0) == 'c' ? atlas.heaven(i, j) : atlas.continent(i, j);
    }

    private static String pair(String a, String b) { return a.compareTo(b) < 0 ? a + "|" + b : b + "|" + a; }

    private double dice(long day, String who, int n) { return Dice.roll(atlas.land.seed() + 4242, (int) day, who.hashCode(), n); }

    // ---------- Consultas ----------

    /** El reino al que pertenece hoy un dominio. */
    public String owner(Continent c, int domain) {
        String o = owners.get(key(c, domain));
        return o != null ? o : c.realms.get(c.domains.get(domain).realm).key();
    }

    /** El enemigo que lo tiene ocupado, o null. */
    public String occupier(Continent c, int domain) { return occupied.get(key(c, domain)); }

    public Bond bond(String a, String b) { return bonds.get(pair(a, b)); }

    public State state(String a, String b) {
        Bond k = bond(a, b);
        return k == null ? State.NEUTRAL : k.state;
    }

    public boolean atWar(String a, String b) { return state(a, b) == State.WAR; }

    /** Lo mismo por identificador de nacion, rapido: se pregunta por cada soldado. */
    public boolean atWar(UUID a, UUID b) { return !hostile.isEmpty() && hostile.contains(mix(a, b)); }

    private static long mix(UUID a, UUID b) { return (a.getLeastSignificantBits() ^ b.getLeastSignificantBits()) * 31 + (a.getMostSignificantBits() ^ b.getMostSignificantBits()); }

    private void enemies() {
        Set<Long> found = new HashSet<>();
        for (War w : wars) found.add(mix(Realm.uuid(w.attacker), Realm.uuid(w.defender)));
        hostile = found;
    }

    public List<War> warsOf(String realm) { return wars.stream().filter(w -> w.has(realm)).toList(); }

    /** A quien rinde vasallaje, o null. */
    public String suzerain(String realm) {
        for (Map.Entry<String, Bond> e : bonds.entrySet()) {
            Bond b = e.getValue();
            if (b.state == State.VASSALAGE && !b.lord.equals(realm) && e.getKey().contains(realm) && Arrays.asList(e.getKey().split("\\|")).contains(realm)) return b.lord;
        }
        return null;
    }

    public List<String> vassals(String realm) {
        List<String> found = new ArrayList<>();
        for (Map.Entry<String, Bond> e : bonds.entrySet()) if (e.getValue().state == State.VASSALAGE && e.getValue().lord.equals(realm)) {
            String[] p = e.getKey().split("\\|");
            found.add(p[0].equals(realm) ? p[1] : p[0]);
        }
        return found;
    }

    public String name(String realm) {
        Realm r = atlas.realm(realm);
        return r == null ? "un reino perdido" : r.name;
    }

    /** La gente que vive en un dominio, con las mudanzas de estos anios. */
    public int[] percent(Continent c, Settlement s) {
        int[] move = moved.get(key(c, s.domain));
        if (move == null) return s.percent;
        int[] out = s.percent.clone();
        int main = s.people(), left = 0;
        for (int i = 0; i < out.length; i++) if (i != main) left += out[i] = Math.max(0, out[i] + move[i]);
        out[main] = Math.max(0, 100 - left);
        return out;
    }

    public int population(Continent c, Settlement s) { return (int) (s.population * (1 + growth.getOrDefault(owner(c, s.domain), 0.0))); }

    /** Cuanta guerra hay en un dominio: 0 nada, 1 reino en guerra, 2 frontera con el enemigo, 3 frente u ocupado. */
    public int strife(Continent c, int domain) {
        if (domain < 0) return 0;
        String key = key(c, domain);
        if (occupied.containsKey(key)) return 3;
        String mine = owner(c, domain);
        int level = 0;
        for (War w : wars) {
            if (!w.has(mine)) continue;
            if (w.front.equals(key)) return 3;
            level = Math.max(level, 1);
            for (int o : borders(c).getOrDefault(domain, Set.of())) if (owner(c, o).equals(w.enemy(mine))) level = 2;
        }
        return level;
    }

    /** Que dominios se tocan. */
    public Map<Integer, Set<Integer>> borders(Continent c) {
        synchronized (borders) {
            return borders.computeIfAbsent(tag(c), k -> {
                Map<Integer, Set<Integer>> out = new HashMap<>();
                for (int i = 0; i < c.domain.length; i++) {
                    if (c.domain[i] < 0) continue;
                    for (int o : new int[] {i + 1, i + c.w}) {
                        if (o >= c.domain.length || o == i + 1 && o % c.w == 0 || c.domain[o] < 0 || c.domain[o] == c.domain[i]) continue;
                        out.computeIfAbsent((int) c.domain[i], q -> new TreeSet<>()).add((int) c.domain[o]);
                        out.computeIfAbsent((int) c.domain[o], q -> new TreeSet<>()).add((int) c.domain[i]);
                    }
                }
                // En el cielo no hay tierra que se toque: los unen los puentes
                if (c.heaven != null) for (Domain a : c.domains) for (Domain b : c.domains) if (a.index != b.index) out.computeIfAbsent(a.index, q -> new TreeSet<>()).add(b.index);
                return out;
            });
        }
    }

    /** Lo fuerte que es un reino hoy. */
    public double power(String realm) {
        Realm r = atlas.realm(realm);
        if (r == null) return 1;
        Continent c = continent(realm);
        double sum = 0;
        for (Domain d : c.domains) {
            if (!owner(c, d.index).equals(realm) || occupied.containsKey(key(c, d.index))) continue;
            Settlement s = c.settlements.get(d.settlement);
            sum += Math.pow(s.population, 0.6) * (0.6 + s.wealth * 0.09) + d.sectors * 0.15;
        }
        for (String v : vassals(realm)) {
            Realm o = atlas.realm(v);
            if (o != null) sum += o.sectors * 0.08;
        }
        return Math.max(4, sum * (0.35 + 0.65 * vigour.getOrDefault(realm, 1.0)));
    }

    // ---------- Comienzo ----------

    /** Empieza la historia de un continente la primera vez que alguien lo pisa. */
    public boolean activate(Continent c) {
        if (c.realms.isEmpty() || !active.add(tag(c))) return false;
        int most = 1 + c.realms.size() / 5, begun = 0;
        for (Realm r : c.realms) {
            Set<String> others = new TreeSet<>();
            for (int n : r.neighbours.keySet()) others.add(c.realms.get(n).key());
            // Tambien con alguno que no linda: por mar se comercia y se rine
            Realm far = c.realms.get(Dice.pick(atlas.land.seed(), r.index, c.ci * 31 + c.cj, 400, c.realms.size()));
            if (far != r) others.add(far.key());
            Realm lord = atlas.realm(r.suzerain);
            if (lord != null) others.add(lord.key());
            // Cielo y tierra se conocen por los pasos
            Settlement gate = c.settlements.get(r.capital).gate;
            if (gate != null) {
                Continent o = gate.sky ? atlas.sky(gate.x, gate.z) : atlas.continentAt(gate.x, gate.z);
                if (o != null && gate.realm >= 0) others.add(o.realms.get(gate.realm).key());
            }
            for (String o : others) {
                String key = pair(r.key(), o);
                if (bonds.containsKey(key)) continue;
                Bond b = new Bond();
                bonds.put(key, b);
                b.since = Math.max(0, day);
                double roll = dice(0, key, 401);
                if (lord != null && lord.key().equals(o)) {
                    b.state = State.VASSALAGE;
                    b.lord = o;
                    b.score = 20 + (int) (40 * roll);
                    continue;
                }
                Realm other = atlas.realm(o);
                if (other != null && r.key().equals(other.suzerain)) {
                    b.state = State.VASSALAGE;
                    b.lord = r.key();
                    b.score = 20 + (int) (40 * roll);
                    continue;
                }
                b.score = (int) (-62 + 132 * dice(0, key, 402));
                boolean touch = other != null && other.ci == r.ci && other.cj == r.cj && other.sky == r.sky && r.neighbours.containsKey(other.index);
                if (touch && b.score < -22 && begun < most && dice(0, key, 403) < 0.5) {
                    begun++;
                    b.score = Math.min(b.score, -60);
                    declare(r.key(), o, cause(key, 0), c);
                } else settle(b, r.key(), o);
            }
        }
        enemies();
        version++;
        return true;
    }

    private String cause(String key, long day) {
        String[] causes = {"una disputa por las tierras de la frontera", "una vieja rivalidad entre sus casas reinantes", "el peaje de una ruta comercial", "la sucesión de un trono que ambos reclaman",
                "el control de unas minas", "el asesinato de un embajador", "unas leyes que el vecino no quiso acatar", "los derechos de un río", "una boda real cancelada", "la acogida de unos nobles rebeldes"};
        return causes[(int) (dice(day, key, 404) * causes.length)];
    }

    /** El estado que corresponde a lo bien o mal que se llevan. */
    private void settle(Bond b, String one, String two) {
        State to = b.score > 52 && allies(one) < 3 && allies(two) < 3 || b.state == State.ALLIANCE && b.score > 38 ? State.ALLIANCE : b.score > 26 ? State.TRADE : b.score > 6 ? State.PEACE
                : b.score > -18 ? State.NEUTRAL : b.score > -42 ? State.TENSION : State.RIVALRY;
        if (to == b.state) return;
        b.state = to;
        b.since = Math.max(0, day);
        b.cause = "";
    }

    private int allies(String realm) {
        int n = 0;
        for (Map.Entry<String, Bond> e : bonds.entrySet()) if (e.getValue().state == State.ALLIANCE && Arrays.asList(e.getKey().split("\\|")).contains(realm)) n++;
        return n;
    }

    private String the(String realm) { return "el " + name(realm); }

    private void tell(Continent c, String text) {
        text = Character.toUpperCase(text.charAt(0)) + text.substring(1).replace(" a el ", " al ").replace(" de el ", " del ");
        news.add(new News(day, text, tag(c)));
        while (news.size() > 60) news.remove(0);
    }

    // ---------- Guerra ----------

    private War declare(String attacker, String defender, String cause, Continent c) {
        War w = new War();
        w.id = next++;
        w.attacker = attacker;
        w.defender = defender;
        w.cause = cause;
        w.since = Math.max(0, day);
        wars.add(w);
        Bond b = bonds.computeIfAbsent(pair(attacker, defender), k -> new Bond());
        b.state = State.WAR;
        b.since = w.since;
        b.cause = cause;
        b.lord = "";
        b.score = Math.min(b.score, -55);
        front(w, c);
        tell(c, the(attacker) + " declara la guerra a " + the(defender) + " por " + cause + ".");
        enemies();
        version++;
        return w;
    }

    /** Una guerra buscada a proposito, con el frente en ese dominio. */
    public War provoke(String attacker, String defender, String cause, Continent c, int domain) {
        for (War w : List.copyOf(wars)) if (w.has(attacker) && w.has(defender)) wars.remove(w);
        War w = declare(attacker, defender, cause, c);
        w.front = key(c, domain);
        return w;
    }

    /** Escoge donde se combate: tierra de quien va perdiendo que toque la del otro. */
    private void front(War w, Continent c) {
        boolean push = w.score >= 0;
        String strong = push ? w.attacker : w.defender, weak = w.enemy(strong);
        String best = "";
        double most = -1;
        for (Map.Entry<Integer, Set<Integer>> e : borders(c).entrySet()) {
            int d = e.getKey();
            String key = key(c, d);
            if (!owner(c, d).equals(weak) || strong.equals(occupied.get(key))) continue;
            boolean touch = false;
            for (int o : e.getValue()) touch |= owner(c, o).equals(strong) && !weak.equals(occupied.get(key(c, o))) || strong.equals(occupied.get(key(c, o)));
            if (!touch) continue;
            // La capital, lo ultimo
            double v = dice(day, key, 410) + (c.domains.get(d).title.ordinal() <= 1 ? 0 : 0.5);
            if (v > most) {
                most = v;
                best = key;
            }
        }
        w.front = best;
    }

    /** El resultado de una batalla, decidida por los numeros o por lo que pasa en el campo: "won" es quien la gano. */
    public void battle(War w, String won, boolean seen) {
        Continent c = continent(w.attacker);
        String lost = w.enemy(won);
        w.battles++;
        w.score = Math.max(-100, Math.min(100, w.score + (won.equals(w.attacker) ? 1 : -1) * (7 + 9 * dice(day, w.front + w.battles, 411))));
        vigour.merge(lost, -0.07, (a, b) -> Math.max(0.1, a + b));
        vigour.merge(won, -0.035, (a, b) -> Math.max(0.1, a + b));
        growth.merge(lost, -0.006, Double::sum);
        growth.merge(won, -0.003, Double::sum);
        if (!w.front.isEmpty()) {
            int d = Integer.parseInt(w.front.substring(w.front.indexOf('#') + 1));
            String place = c.settlements.get(c.domains.get(d).settlement).name;
            String owner = owner(c, d);
            if (!owner.equals(won)) {
                if (!won.equals(occupied.get(w.front)) && (seen || dice(day, w.front, 412) < 0.55)) {
                    occupied.put(w.front, won);
                    tell(c, the(won) + " ocupa las tierras de " + place + ".");
                    version++;
                } else tell(c, the(won) + " vence a " + the(lost) + " cerca de " + place + ".");
            } else if (occupied.remove(w.front) != null) {
                tell(c, the(won) + " libera las tierras de " + place + ".");
                version++;
            } else tell(c, the(won) + " rechaza a " + the(lost) + " a las puertas de " + place + ".");
        }
        front(w, c);
    }

    private void end(War w, Continent c, String how) {
        wars.remove(w);
        String winner = w.score >= 0 ? w.attacker : w.defender, loser = w.enemy(winner);
        Bond b = bonds.get(pair(winner, loser));
        b.since = day;
        b.cause = "";
        List<String> taken = new ArrayList<>();
        for (Map.Entry<String, String> e : occupied.entrySet()) {
            Continent o = continent(e.getKey());
            int d = Integer.parseInt(e.getKey().substring(e.getKey().indexOf('#') + 1));
            String owner = owner(o, d);
            if (e.getValue().equals(winner) && owner.equals(loser) || e.getValue().equals(loser) && owner.equals(winner)) taken.add(e.getKey());
        }
        switch (how) {
            case "conquista" -> {
                int n = 0;
                for (String k : taken) {
                    int d = Integer.parseInt(k.substring(k.indexOf('#') + 1));
                    if (!occupied.get(k).equals(winner) || c.domains.get(d).title.ordinal() <= 1) continue;
                    owners.put(k, winner);
                    n++;
                }
                b.state = State.TRUCE;
                b.until = day + 20 + (int) (20 * dice(day, winner, 413));
                tell(c, the(loser) + " firma la paz y cede " + (n == 1 ? "un dominio" : n + " dominios") + " a " + the(winner) + ".");
            }
            case "rendicion" -> {
                b.state = State.SURRENDER;
                b.until = day + 12;
                b.score = -30;
                tell(c, the(loser) + " se rinde ante " + the(winner) + " y pagará tributo.");
            }
            case "vasallaje" -> {
                // Quien cae arrastra a su propio senor: nadie sirve a dos
                for (Map.Entry<String, Bond> e : bonds.entrySet()) if (e.getValue().state == State.VASSALAGE && !e.getValue().lord.equals(loser) && Arrays.asList(e.getKey().split("\\|")).contains(loser)) {
                    e.getValue().state = State.TENSION;
                    e.getValue().lord = "";
                }
                b.state = State.VASSALAGE;
                b.lord = winner;
                b.score = 5;
                tell(c, the(loser) + " jura vasallaje a " + the(winner) + ".");
            }
            case "tratado" -> {
                b.state = State.PEACE;
                b.score = 8;
                tell(c, the(winner) + " y " + the(loser) + " firman un tratado de paz.");
            }
            default -> {
                b.state = State.TRUCE;
                b.until = day + 10 + (int) (14 * dice(day, winner, 414));
                tell(c, the(winner) + " y " + the(loser) + " acuerdan una tregua.");
            }
        }
        taken.forEach(occupied::remove);
        enemies();
        version++;
    }

    // ---------- El paso de los dias ----------

    /** Pasa un dia en todos los continentes con historia. */
    public void newDay(long today) {
        if (today <= day) return;
        // Tras una ausencia larga no se simula todo de golpe
        long from = day < 0 ? today : Math.max(day + 1, today - 12);
        for (day = from; ; day++) {
            for (String tag : List.copyOf(active)) {
                Continent c = continent(tag);
                if (c != null) live(c);
            }
            if (day >= today) break;
        }
    }

    private void live(Continent c) {
        String tag = tag(c);
        for (War w : List.copyOf(wars)) if (w.attacker.startsWith(tag + ":")) fight(w, c);
        int fighting = (int) wars.stream().filter(w -> w.attacker.startsWith(tag + ":")).count();
        for (Map.Entry<String, Bond> e : List.copyOf(bonds.entrySet())) {
            String[] p = e.getKey().split("\\|");
            if (!p[0].startsWith(tag + ":")) continue;
            Bond b = e.getValue();
            if (b.state == State.WAR) continue;
            double roll = dice(day, e.getKey(), 420), luck = dice(day, e.getKey(), 421);
            // Con los anios las cosas vuelven a su cauce
            b.score += (int) Math.round(-b.score * 0.022 + (roll - 0.5) * 5 + (b.state == State.ALLIANCE || b.state == State.TRADE ? 0.4 : b.state == State.RIVALRY ? -0.5 : 0));
            if (luck < 0.035) b.score -= 9 + (int) (16 * roll);
            else if (luck > 0.968) b.score += 9 + (int) (16 * roll);
            b.score = Math.max(-100, Math.min(100, b.score));
            if ((b.state == State.TRUCE || b.state == State.SURRENDER) && day < b.until) continue;
            if (b.state == State.VASSALAGE) {
                String vassal = b.lord.equals(p[0]) ? p[1] : p[0];
                if (b.score < -60 && roll < 0.08 && warsOf(vassal).isEmpty() && vassal.startsWith(tag + ":") && b.lord.startsWith(tag + ":")) {
                    declare(vassal, b.lord, "su independencia", c);
                    fighting++;
                }
                continue;
            }
            State before = b.state;
            settle(b, p[0], p[1]);
            if (b.state != before) {
                version++;
                if (b.state == State.ALLIANCE) tell(c, the(p[0]) + " y " + the(p[1]) + " sellan una alianza.");
                else if (b.state == State.TRADE && before != State.ALLIANCE) tell(c, the(p[0]) + " y " + the(p[1]) + " abren una ruta comercial.");
                else if (b.state == State.RIVALRY) tell(c, "Crece la enemistad entre " + the(p[0]) + " y " + the(p[1]) + ".");
            }
            boolean close = p[1].startsWith(tag + ":") && touch(c, p[0], p[1]);
            if (close && b.state == State.RIVALRY && b.score < -52 && fighting < 1 + c.realms.size() / 4 && warsOf(p[0]).isEmpty() && warsOf(p[1]).isEmpty() && roll < 0.06) {
                boolean first = power(p[0]) * (0.7 + luck) > power(p[1]);
                declare(first ? p[0] : p[1], first ? p[1] : p[0], cause(e.getKey(), day), c);
                fighting++;
            }
        }
        for (Realm r : c.realms) {
            boolean war = !warsOf(r.key()).isEmpty();
            vigour.merge(r.key(), 1.0, (a, b) -> Math.min(1, a + (war ? 0.008 : 0.025)));
            growth.merge(r.key(), 0.0, (a, b) -> Math.max(-0.45, Math.min(0.6, a + (war ? -0.0006 : 0.0009))));
        }
        if (day % 7 == 0) migrate(c);
    }

    private boolean touch(Continent c, String a, String b) {
        for (Map.Entry<Integer, Set<Integer>> e : borders(c).entrySet()) {
            if (!owner(c, e.getKey()).equals(a)) continue;
            for (int o : e.getValue()) if (owner(c, o).equals(b)) return true;
        }
        return false;
    }

    /** Dominios ocupados que se pueden quedar: las capitales no se anexionan. */
    private int seized(Continent c, String winner) {
        int n = 0;
        for (Map.Entry<String, String> e : occupied.entrySet()) {
            if (!e.getValue().equals(winner) || !e.getKey().startsWith(tag(c) + "#")) continue;
            if (c.domains.get(Integer.parseInt(e.getKey().substring(e.getKey().indexOf('#') + 1))).title.ordinal() > 1) n++;
        }
        return n;
    }

    private void fight(War w, Continent c) {
        double a = power(w.attacker), d = power(w.defender) * 1.12;
        if (w.front.isEmpty()) front(w, c);
        if (dice(day, "b" + w.id, 430) < 0.42) battle(w, dice(day, "w" + w.id, 431) < a / (a + d) ? w.attacker : w.defender, false);
        long age = day - w.since;
        String winner = w.score >= 0 ? w.attacker : w.defender, loser = w.enemy(winner);
        double roll = dice(day, "e" + w.id, 432);
        if (Math.abs(w.score) > 62) {
            boolean crushed = power(winner) > power(loser) * 1.7;
            end(w, c, crushed && roll < 0.4 ? "vasallaje" : seized(c, winner) > 0 ? "conquista" : "rendicion");
        } else if (age > 12 && roll < 0.02 + age * 0.0016 || vigour.getOrDefault(w.attacker, 1.0) < 0.3 && vigour.getOrDefault(w.defender, 1.0) < 0.3) {
            end(w, c, seized(c, winner) > 0 && Math.abs(w.score) > 30 ? "conquista" : roll < 0.012 ? "tratado" : "tregua");
        }
    }

    /** La gente se mueve: huye de la guerra y busca trabajo en las ciudades prosperas. */
    private void migrate(Continent c) {
        for (int n = 0; n < 1 + c.domains.size() / 12; n++) {
            Domain d = c.domains.get((int) (dice(day, "m" + n, 440) * c.domains.size()));
            Settlement s = c.settlements.get(d.settlement);
            Realm from = c.realms.get((int) (dice(day, "f" + n, 441) * c.realms.size()));
            int race = Peoples.draw(from.percent, dice(day, "r" + n, 442));
            if (race == s.people() || strife(c, d.index) > 1 || s.wealth < 4) continue;
            int[] move = moved.computeIfAbsent(key(c, d.index), k -> new int[Peoples.COUNT]);
            if (s.percent[race] + move[race] < 34) move[race]++;
        }
    }

    // ---------- Guardado ----------

    /** Todo lo que ha cambiado, en lineas de texto. */
    public List<String> dump() {
        List<String> out = new ArrayList<>();
        out.add("D;" + day + ";" + next);
        for (String a : active) out.add("A;" + a);
        bonds.forEach((k, b) -> out.add("B;" + k + ";" + b.state.name() + ";" + b.score + ";" + b.since + ";" + b.until + ";" + b.lord + ";" + b.cause));
        for (War w : wars) out.add("W;" + w.id + ";" + w.attacker + ";" + w.defender + ";" + w.since + ";" + w.score + ";" + w.battles + ";" + w.front + ";" + w.cause);
        owners.forEach((k, v) -> out.add("O;" + k + ";" + v));
        occupied.forEach((k, v) -> out.add("X;" + k + ";" + v));
        vigour.forEach((k, v) -> out.add("V;" + k + ";" + v + ";" + growth.getOrDefault(k, 0.0)));
        moved.forEach((k, v) -> {
            StringBuilder s = new StringBuilder("M;" + k);
            for (int i : v) s.append(';').append(i);
            out.add(s.toString());
        });
        camps.forEach((k, v) -> out.add("C;" + k + ";" + v));
        for (String r : ruins) out.add("R;" + r);
        for (News n : news) out.add("N;" + n.day + ";" + n.continent + ";" + n.text);
        return out;
    }

    public void restore(List<String> lines) {
        for (String line : lines) {
            String[] p = line.split(";", -1);
            switch (p[0]) {
                case "D" -> {
                    day = Long.parseLong(p[1]);
                    next = Integer.parseInt(p[2]);
                }
                case "A" -> active.add(p[1]);
                case "B" -> {
                    Bond b = new Bond();
                    b.state = State.valueOf(p[2]);
                    b.score = Integer.parseInt(p[3]);
                    b.since = Long.parseLong(p[4]);
                    b.until = Long.parseLong(p[5]);
                    b.lord = p[6];
                    b.cause = p[7];
                    bonds.put(p[1], b);
                }
                case "W" -> {
                    War w = new War();
                    w.id = Integer.parseInt(p[1]);
                    w.attacker = p[2];
                    w.defender = p[3];
                    w.since = Long.parseLong(p[4]);
                    w.score = Double.parseDouble(p[5]);
                    w.battles = Integer.parseInt(p[6]);
                    w.front = p[7];
                    w.cause = p[8];
                    wars.add(w);
                }
                case "O" -> owners.put(p[1], p[2]);
                case "X" -> occupied.put(p[1], p[2]);
                case "V" -> {
                    vigour.put(p[1], Double.parseDouble(p[2]));
                    growth.put(p[1], Double.parseDouble(p[3]));
                }
                case "M" -> {
                    int[] v = new int[Peoples.COUNT];
                    for (int i = 0; i < v.length; i++) v[i] = Integer.parseInt(p[2 + i]);
                    moved.put(p[1], v);
                }
                case "C" -> camps.put(p[1], p[2]);
                case "R" -> ruins.add(p[1]);
                case "N" -> news.add(new News(Long.parseLong(p[1]), p[3], p[2]));
                default -> {}
            }
        }
        enemies();
    }
}
