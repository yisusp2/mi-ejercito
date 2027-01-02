package com.miejercito.mundo.via;

import com.miejercito.mundo.CityPlan;
import com.miejercito.mundo.Palette;
import com.miejercito.mundo.RoadPlan;
import com.miejercito.mundo.RoadPlan.Arch;
import com.miejercito.mundo.RoadPlan.Node;
import com.miejercito.mundo.atlas.Continent;
import com.miejercito.mundo.atlas.Dice;
import com.miejercito.mundo.atlas.Realm;
import com.miejercito.mundo.atlas.Settlement;
import com.miejercito.mundo.urbe.House;
import com.miejercito.mundo.urbe.Town;
import com.miejercito.mundo.urbe.Works;

import java.util.ArrayList;
import java.util.List;

/** Lo que hay a los lados de una carretera: ventas con su cuadra, pozos, torres de guardia, santuarios, campamentos de mercaderes y aduanas. */
public final class Wayside {
    private Wayside() {}

    /** Un edificio de camino, con la poblacion de la que es su gente y por donde se llega desde la calzada. */
    public record Post(Town.Building house, Settlement home, int roadX, int roadZ) {
        public boolean near(int x0, int z0, int x1, int z1) {
            CityPlan.Lot l = house.lot();
            return l.x() - 4 <= x1 && l.z() - 4 <= z1 && l.x() + l.sizeX() + 4 > x0 && l.z() + l.sizeZ() + 4 > z0;
        }
    }

    public record Furniture(List<Post> posts, List<Arch> arches) {}

    /** Lo que hace falta saber del sitio. */
    public interface Site {
        int height(int x, int z);

        boolean wet(int x, int z);

        /** Hay otra carretera, una poblacion o una construccion ajena. */
        boolean busy(int x, int z);

        /** El reino al que pertenece ese punto en el atlas; -1 si es de nadie. */
        int realm(int x, int z);
    }

    public static Palette palette(Continent c, int realm, Settlement s) {
        Realm r = c.realms.get(realm);
        return Palette.ALL[r.people()].local(s.setting).regional(r.people(), r.style);
    }

    public static Furniture plan(Link l, Node[] route, Continent c, Site site, long seed) {
        Furniture out = new Furniture(new ArrayList<>(), new ArrayList<>());
        if (route.length < 30) return out;
        double length = route[route.length - 1].along();
        long own = Dice.mix(seed, l.key.hashCode(), 900);
        // La aduana, donde se pasa de un reino a otro
        int border = -1;
        if (l.a.realm != l.b.realm && l.grade != Grade.RURAL) {
            for (int i = 20; i < route.length - 20 && border < 0; i++) {
                if (site.realm((int) route[i].x(), (int) route[i].z()) == l.b.realm) border = i;
            }
            if (border < 0) border = route.length / 2;
            for (int k = 0; k < 40; k++) {
                int i = border + (k % 2 == 0 ? k : -k) * 2;
                if (i < 12 || i > route.length - 12 || !plain(route, i, 6)) continue;
                border = i;
                out.arches.add(arch(l, route, i, palette(c, l.b.realm, l.b)));
                put(out, l, route, i + 9, 1, "aduana", c, site, own + 1, l.b);
                put(out, l, route, i - 9, -1, "torre", c, site, own + 2, l.b);
                break;
            }
        }
        // Las cabeceras de los grandes puentes
        if (l.grade == Grade.IMPERIAL) {
            for (int i = 1; i < route.length; i++) {
                if (!route[i].bridge() || route[i - 1].bridge() || route[i].style() > 4) continue;
                int end = i;
                while (end + 1 < route.length && route[end + 1].bridge()) end++;
                if (route[end].along() - route[i].along() > 26 && i > 6 && end < route.length - 7) {
                    out.arches.add(arch(l, route, i - 2, palette(c, l.a.realm, l.a)));
                    out.arches.add(arch(l, route, end + 2, palette(c, l.b.realm, l.b)));
                }
                i = end;
            }
        }
        // Ventas y paradas, a intervalos que no son exactos
        if (l.grade.inns > 0) {
            int n = (int) Math.round(length / l.grade.inns);
            for (int k = 1; k <= n; k++) {
                double at = length * (k - 0.5 + 0.3 * (Dice.roll(own, k, 1, 901) - 0.5)) / n;
                String[] kinds = l.grade == Grade.SECONDARY ? new String[] {"venta", "acampada", "santuario", "venta"} : new String[] {"venta", "venta", "acampada", "posta"};
                place(out, l, route, at, Dice.roll(own, k, 2, 902) < 0.5 ? 1 : -1, k == 1 && n < 3 ? "venta" : kinds[(int) (Dice.roll(own, k, 3, 903) * kinds.length)], c, site, own + k * 31L);
            }
        }
        // Vigilancia: mas en lo militar y en las grandes rutas
        double watch = l.military ? 620 : l.grade == Grade.IMPERIAL ? 900 : l.grade == Grade.MAIN ? 1500 : 0;
        if (watch > 0) for (double at = watch * (0.35 + 0.3 * Dice.roll(own, 0, 4, 904)); at < length - 120; at += watch) place(out, l, route, at, Dice.roll(own, (int) at, 5, 905) < 0.5 ? 1 : -1, "torre", c, site, own + (long) at * 7);
        // Y pozos y bancos para descansar
        if (l.grade != Grade.RURAL) for (double at = 260; at < length - 120; at += 430) place(out, l, route, at, Dice.roll(own, (int) at, 6, 906) < 0.5 ? 1 : -1, Dice.roll(own, (int) at, 7, 907) < 0.55 ? "well" : "bench", c, site, own + (long) at * 11);
        return out;
    }

    private static Arch arch(Link l, Node[] route, int i, Palette p) {
        Node a = route[i - 2], b = route[i + 2];
        double d = Math.max(0.1, Math.hypot(b.x() - a.x(), b.z() - a.z()));
        return new Arch(route[i].x(), route[i].z(), (int) Math.floor(route[i].y()), (b.x() - a.x()) / d, (b.z() - a.z()) / d, l.grade.half, p);
    }

    private static boolean plain(Node[] route, int i, int around) {
        for (int k = Math.max(0, i - around); k <= Math.min(route.length - 1, i + around); k++) if (route[k].bridge() || route[k].tunnel()) return false;
        return true;
    }

    public static int index(Node[] route, double along) {
        int lo = 0, hi = route.length - 1;
        while (hi - lo > 1) {
            int mid = lo + hi >>> 1;
            if (route[mid].along() <= along) lo = mid;
            else hi = mid;
        }
        return lo;
    }

    /** Busca sitio alrededor de ese punto, a un lado y al otro. */
    private static void place(Furniture out, Link l, Node[] route, double along, int side, String type, Continent c, Site site, long seed) {
        for (int k = 0; k < 14; k++) {
            int i = index(route, along + (k / 2) * 14 * (k % 4 < 2 ? 1 : -1));
            if (i < 14 || i > route.length - 14 || !plain(route, i, 8)) continue;
            Settlement home = route[i].along() < route[route.length - 1].along() / 2 ? l.a : l.b;
            if (type.equals("venta")) {
                // La cuadra va al lado de la casa
                if (!put(out, l, route, i, k % 2 == 0 ? side : -side, "posada", c, site, seed, home)) continue;
                put(out, l, route, i + 10, k % 2 == 0 ? side : -side, "cuadra", c, site, seed + 5, home);
                put(out, l, route, i - 9, k % 2 == 0 ? side : -side, "well", c, site, seed + 6, home);
                return;
            }
            if (type.equals("posta")) {
                if (!put(out, l, route, i, k % 2 == 0 ? side : -side, "cuadra", c, site, seed, home)) continue;
                put(out, l, route, i + 9, k % 2 == 0 ? side : -side, "almacen", c, site, seed + 5, home);
                return;
            }
            if (put(out, l, route, i, k % 2 == 0 ? side : -side, type, c, site, seed, home)) return;
        }
    }

    private static boolean put(Furniture out, Link l, Node[] route, int i, int side, String type, Continent c, Site site, long seed, Settlement home) {
        if (i < 4 || i > route.length - 5) return false;
        Post post = fit(l.grade.half, route, i, side, type, palette(c, home.realm, home), c.realms.get(home.realm), site, seed, home, 3);
        if (post == null) return false;
        for (Post o : out.posts) {
            CityPlan.Lot p = o.house.lot(), q = post.house.lot();
            if (p.x() - 2 <= q.x() + q.sizeX() && q.x() - 2 <= p.x() + p.sizeX() && p.z() - 2 <= q.z() + q.sizeZ() && q.z() - 2 <= p.z() + p.sizeZ()) return false;
        }
        out.posts.add(post);
        return true;
    }

    /** El edificio junto al punto "i" de la carretera, mirando a ella; null si ahi no cabe. */
    public static Post fit(double half, Node[] route, int i, int side, String type, Palette palette, Realm realm, Site site, long seed, Settlement home, int steep) {
        Node n = route[i], a = route[Math.max(0, i - 3)], b = route[Math.min(route.length - 1, i + 3)];
        double d = Math.max(0.1, Math.hypot(b.x() - a.x(), b.z() - a.z())), ox = -(b.z() - a.z()) / d * side, oz = (b.x() - a.x()) / d * side;
        boolean home2 = switch (type) {
            case "posada", "cuadra", "almacen", "aduana" -> true;
            default -> false;
        };
        int[] size = switch (type) {
            case "posada" -> new int[] {17, 14};
            case "cuadra" -> new int[] {13, 10};
            case "almacen", "aduana" -> new int[] {13, 11};
            default -> Works.size(type, seed);
        };
        int facing = Math.abs(ox) > Math.abs(oz) ? ox > 0 ? 3 : 1 : oz > 0 ? 0 : 2;
        int w = facing % 2 == 0 ? size[0] : size[1], t = facing % 2 == 0 ? size[1] : size[0];
        // En diagonal la esquina se acercaria a la calzada
        double off = half + 2.5 + Math.abs(ox) * w / 2 + Math.abs(oz) * t / 2;
        int x = (int) Math.round(n.x() + ox * off - w / 2.0), z = (int) Math.round(n.z() + oz * off - t / 2.0), y = (int) Math.floor(n.y());
        for (int px = x - 1; px <= x + w; px += Math.max(1, (w + 1) / 4)) for (int pz = z - 1; pz <= z + t; pz += Math.max(1, (t + 1) / 4)) {
            if (site.wet(px, pz) || Math.abs(site.height(px, pz) - y) > steep || site.busy(px, pz)) return null;
        }
        // Que tampoco se meta en otra curva de la misma
        for (int k = Math.max(0, i - 40); k < Math.min(route.length, i + 40); k++) {
            double qx = Math.max(x - 1, Math.min(x + w, route[k].x())), qz = Math.max(z - 1, Math.min(z + t, route[k].z()));
            if (Math.hypot(qx - route[k].x(), qz - route[k].z()) < half + 0.6) return null;
        }
        House.Spec spec = home2 ? new House.Spec(type, type.equals("posada") ? 2 : 1, type.equals("posada") ? 2 : 1, realm.people(), realm.style, realm.wealth < 4) : null;
        CityPlan.Lot lot = new CityPlan.Lot(home2 ? "casa" : type, x, z, facing, seed & 0xffffffffL, size[0], size[1]);
        return new Post(new Town.Building(lot, y, spec, null, palette, realm.people()), home, (int) Math.round(n.x()), (int) Math.round(n.z()));
    }
}
