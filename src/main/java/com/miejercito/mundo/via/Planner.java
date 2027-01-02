package com.miejercito.mundo.via;

import com.miejercito.mundo.atlas.Settlement;

import java.util.*;
import java.util.function.Function;

/** Busca por donde ir de una poblacion a otra combinando carretera, mar y aire, y dice lo que se tarda, lo que cuesta y lo seguro que es. */
public final class Planner {
    private Planner() {}

    /** Lo que se sabe hoy de cada tramo. */
    public interface Rules {
        double length(Link l);

        /** De 0 (segura) a 1. */
        double risk(Link l);

        /** De 0 (como nueva) a 1 (perdida). */
        double wear(Link l);

        /** Lo que se paga por pasar, en esmeraldas. */
        int toll(Link l);

        /** Por que no se puede pasar, o null si se puede. */
        String closed(Link l);
    }

    public enum Wish {
        FAST("Más rápido"), CHEAP("Más barato"), SAFE("Más seguro");

        public final String label;

        Wish(String label) { this.label = label; }
    }

    /** La categoria del servicio: lo que se paga por bloque y lo deprisa que va. */
    public enum Service {
        ECONOMY("Económico", 1 / 480.0, 1.0), STANDARD("Estándar", 1 / 300.0, 1.12), PRIVATE("Privado", 1 / 140.0, 1.25), NOBLE("Noble", 1 / 70.0, 1.35);

        public final String label;
        public final double rate, haste;

        Service(String label, double rate, double haste) {
            this.label = label;
            this.rate = rate;
            this.haste = haste;
        }
    }

    /** Segundos que se pierden al cambiar de transporte. */
    public static final double CHANGE = 60;

    /** Bloques por segundo en ese tramo con un servicio corriente. */
    public static double pace(Link l, double wear) {
        return switch (l.mode) {
            case ROAD -> 9.6 * l.grade.pace * (1 - 0.35 * wear);
            case SEA -> 11.5;
            case SKY -> 14;
        };
    }

    public static double seconds(Link l, Rules r, Service s) { return r.length(l) / pace(l, r.wear(l)) / s.haste; }

    /** Lo que se cobra por un tramo, sin peajes ni redondeos. */
    public static double fare(Link l, Rules r, Service s) {
        double mode = switch (l.mode) {
            case ROAD -> 1 + 0.25 * r.wear(l) - (l.grade == Grade.IMPERIAL ? 0.08 : 0);
            case SEA -> 0.75;
            case SKY -> 2.1;
        };
        return r.length(l) * s.rate * mode * (1 + 0.6 * r.risk(l));
    }

    private static double weight(Link l, Rules r, Wish wish) {
        return switch (wish) {
            case FAST -> seconds(l, r, Service.ECONOMY) * (1 + 0.15 * r.risk(l));
            case CHEAP -> (fare(l, r, Service.ECONOMY) + r.toll(l)) * 60 + seconds(l, r, Service.ECONOMY) * 0.15;
            case SAFE -> seconds(l, r, Service.ECONOMY) * (1 + 6 * r.risk(l) * r.risk(l));
        };
    }

    /** Lo que sale de un paseo por toda la red desde un sitio. */
    public static final class Reach {
        public final Settlement from;
        private final Map<Settlement, Link> by = new IdentityHashMap<>();
        private final Map<Settlement, Settlement> prior = new IdentityHashMap<>();
        private final Map<Settlement, Double> cost = new IdentityHashMap<>();
        /** Tramos cerrados con los que se ha topado, y por que. */
        public final Map<Link, String> barred = new LinkedHashMap<>();

        Reach(Settlement from) { this.from = from; }

        public Set<Settlement> places() { return cost.keySet(); }

        /** Los tramos en orden, o null si no se llega. */
        public List<Link> way(Settlement to) {
            if (!cost.containsKey(to)) return null;
            LinkedList<Link> out = new LinkedList<>();
            for (Settlement s = to; s != from; s = prior.get(s)) out.addFirst(by.get(s));
            return out;
        }
    }

    public static Reach explore(Function<Settlement, List<Link>> net, Settlement from, Settlement to, Rules rules, Wish wish) {
        Reach out = new Reach(from);
        record Step(Settlement s, double cost) {}
        PriorityQueue<Step> queue = new PriorityQueue<>(Comparator.comparingDouble(Step::cost).thenComparingInt(q -> q.s.index));
        out.cost.put(from, 0.0);
        queue.add(new Step(from, 0));
        Set<Settlement> done = Collections.newSetFromMap(new IdentityHashMap<>());
        while (!queue.isEmpty()) {
            Step step = queue.poll();
            if (!done.add(step.s)) continue;
            if (step.s == to) break;
            Link last = out.by.get(step.s);
            for (Link l : net.apply(step.s)) {
                Settlement o = l.other(step.s);
                if (done.contains(o)) continue;
                String why = rules.closed(l);
                if (why != null) {
                    out.barred.put(l, why);
                    continue;
                }
                double c = step.cost + weight(l, rules, wish) + (last != null && last.mode != l.mode ? wish == Wish.CHEAP ? 15 : CHANGE : 0);
                if (c >= out.cost.getOrDefault(o, Double.POSITIVE_INFINITY)) continue;
                out.cost.put(o, c);
                out.by.put(o, l);
                out.prior.put(o, step.s);
                queue.add(new Step(o, c));
            }
        }
        // Lo que se ha visto de lejos sin llegar a cerrarse no vale
        if (to == null) out.cost.keySet().retainAll(done);
        return out;
    }
}
