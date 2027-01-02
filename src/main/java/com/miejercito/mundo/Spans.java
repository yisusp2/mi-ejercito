package com.miejercito.mundo;

import com.miejercito.mundo.RoadPlan.Node;
import com.miejercito.mundo.RoadPlan.World;

import java.util.ArrayList;
import java.util.List;

/**
 * Los puentes con forma propia, que no salen columna a columna de la calzada: el florido, de piedra y
 * jorobado entre dos arcos de madera cubiertos de hojas, y el de madera cubierto, que salva barrancos
 * sin un solo pilar.
 */
public final class Spans {
    private Spans() {}

    /** Los dos estilos, detras de los corrientes de RoadPlan. */
    static final int FLORID = 5, TIMBER = 6;

    /** Medidas del florido: el hueco entre ramas, lo mas corto y lo mas largo. */
    static final int SHORT = 15, LONG = 48;
    /** El de madera: cada cuanto hay un pie derecho, y cuanto tiene que bajar el terreno para merecerlo. */
    static final int BAY = 8, DEEP = 24;

    /** De (ax, az) a (bx, bz), con el tablero a la altura y en los extremos "y". */
    public record Span(int style, double ax, double az, double bx, double bz, double y) {
        public boolean timber() { return style == TIMBER; }

        public int length() { return (int) Math.round(Math.hypot(bx - ax, bz - az)); }

        /** Lo avanzado desde el primer extremo. */
        int along(int x, int z) {
            double n = Math.max(0.1D, Math.hypot(bx - ax, bz - az));
            return (int) Math.round(((x - ax) * (bx - ax) + (z - az) * (bz - az)) / n);
        }

        /** Lo que se aparta del eje, con signo. */
        int aside(int x, int z) {
            double n = Math.max(0.1D, Math.hypot(bx - ax, bz - az));
            return (int) Math.round(((z - az) * (bx - ax) - (x - ax) * (bz - az)) / n);
        }

        public boolean near(int x0, int z0, int x1, int z1) {
            return Math.min(ax, bx) - 9 <= x1 && Math.max(ax, bx) + 9 >= x0 && Math.min(az, bz) - 9 <= z1
                    && Math.max(az, bz) + 9 >= z0;
        }

        /** Las columnas que son suyas del todo: ahi la calzada no pinta nada. */
        boolean owns(int x, int z) {
            int t = along(x, z);
            return t >= 0 && t <= length() && Math.abs(aside(x, z)) <= 4;
        }

        /** Donde va su propia madera, para no confundirla con un arbol. */
        boolean wood(int x, int y, int z) {
            int t = along(x, z), l = Math.abs(aside(x, z));
            if (t < -2 || t > length() + 2) return false;
            return style == FLORID ? l == 4 : l == 3 || l < 3 && (y >= this.y + 6 || y < this.y);
        }
    }

    /** Lo que sube el puente florido en el centro, sin pasar de la cuesta de una carretera. */
    static double hump(double length) { return Math.min(6.0D, length * 0.115D); }

    /** Altura del tablero florido sobre sus extremos. */
    static double rise(double t, double length) {
        double s = Math.max(-1, Math.min(1, 2 * t / length - 1));
        return hump(length) * (1 - s * s);
    }

    /** Los puentes de este tipo que hay en un recorrido. */
    public static List<Span> of(Node[] route) {
        List<Span> found = new ArrayList<>();
        for (int i = 0; i < route.length; i++) {
            if (!route[i].bridge() || route[i].style() < FLORID) continue;
            int end = i;
            while (end + 1 < route.length && route[end + 1].bridge() && route[end + 1].style() == route[i].style()) end++;
            Node a = route[i], b = route[end];
            if (a.style() == TIMBER) {
                // A una linea de bloques y con un numero entero de vanos; lo que sobra se mete en las paredes
                boolean alongX = Math.abs(b.x() - a.x()) > Math.abs(b.z() - a.z());
                double low = alongX ? Math.min(a.x(), b.x()) : Math.min(a.z(), b.z()), high = alongX ? Math.max(a.x(), b.x()) : Math.max(a.z(), b.z());
                int length = Math.max(2, (int) Math.ceil((high - low) / BAY)) * BAY;
                double from = Math.round((low + high - length) / 2), side = Math.round(alongX ? route[(i + end) / 2].z() : route[(i + end) / 2].x());
                found.add(alongX ? new Span(TIMBER, from, side, from + length, side, Math.round(a.y()))
                        : new Span(TIMBER, side, from, side, from + length, Math.round(a.y())));
            } else if (end > i) {
                found.add(new Span(FLORID, a.x(), a.z(), b.x(), b.z(), a.y()));
            }
            i = end;
        }
        return found;
    }

    private static final String[] LEAVES = {"oak_leaves[persistent=true]", "azalea_leaves[persistent=true]",
            "flowering_azalea_leaves[persistent=true]"};
    private static final String[] POTS = {"potted_allium", "potted_cornflower", "potted_oxeye_daisy", "potted_azure_bluet", "potted_pink_tulip"};
    private static final String[] FLOWERS = {"poppy", "dandelion", "cornflower", "oxeye_daisy", "allium", "blue_orchid", "fern", "grass"};

    private static String leaf(int x, int y, int z, boolean bloom) {
        int mix = RoadPlan.mix(x, y, z, 11);
        return LEAVES[mix < (bloom ? 2 : 6) ? 0 : mix < (bloom ? 5 : 10) ? 1 : 2];
    }

    private static String stone(int x, int y, int z) {
        int mix = RoadPlan.mix(x, y, z, 17);
        return mix < 3 ? "mossy_stone_bricks" : mix < 5 ? "cracked_stone_bricks" : mix == 5 ? "andesite" : "stone_bricks";
    }

    /** Solo donde no haya terreno: el puente se apoya en la roca, no la talla. */
    private static void hang(World world, int x, int y, int z, String block) {
        if (!block.equals("air") && (world.air(x, y, z) || world.water(x, y, z) || world.loose(x, y, z) || world.leaves(x, y, z))) world.set(x, y, z, block);
    }

    private static void leaves(World world, int x, int y, int z, boolean bloom) {
        if (world.air(x, y, z) || world.loose(x, y, z)) world.set(x, y, z, leaf(x, y, z, bloom));
    }

    static void column(World world, Span span, int x, int z) {
        int t = span.along(x, z), l = span.aside(x, z);
        if (span.style == FLORID) florid(world, span, t, l, x, z);
        else timber(world, span, t, l, x, z);
    }

    // ---------- El florido ----------

    /** Hasta donde sube la madera del arco lateral a esa distancia del centro, sobre los extremos del tablero. */
    private static double bough(double off, double half, double top) {
        double s = Math.min(1, Math.abs(off) / (half + 1.2D));
        return top * Math.pow(Math.max(0, 1 - Math.pow(s, 1.75D)), 0.72D) - (s >= 1 ? 2 : 0);
    }

    private static void florid(World world, Span span, int t, int l, int x, int z) {
        int length = span.length(), side = Math.abs(l);
        double half = length / 2.0D, off = t - half, top = hump(length) + 7.5D;
        if (t < -7 || t > length + 7 || side > 7) return;
        if (t < -1 || t > length + 1) {
            garden(world, x, z, side, Math.min(t < 0 ? -t : t - length, 9));
            if (t < -2 || t > length + 2) return;
        }
        int base = (int) Math.floor(span.y);
        double level = Math.round((span.y + rise(Math.max(0, Math.min(length, t)), length)) * 2 + 0.001D) / 2.0D;
        int deck = (int) Math.floor(level);
        boolean slab = level - deck >= 0.5D, body = t >= 0 && t <= length;
        if (body && side <= 3) {
            // El ojo: media elipse de orilla a orilla que arranca bajo el agua
            double eye = half - 3.5D, crown = span.y + hump(length) - 2.2D, spring = span.y - 4.5D;
            int under = Math.abs(off) >= eye ? Integer.MIN_VALUE
                    : (int) Math.round(spring + (crown - spring) * Math.pow(1 - off * off / (eye * eye), 0.62D));
            for (int y = deck; y > deck - 40 && y > under; y--) {
                if (y < deck - 1 && under == Integer.MIN_VALUE && !open(world, x, y, z)) break;
                world.set(x, y, z, side == 3 || y < deck ? stone(x, y, z) : RoadPlan.mix(x, 1, z, 9) < 2 ? "packed_mud"
                        : RoadPlan.mix(x, 1, z, 9) < 4 ? "cobblestone" : stone(x, y, z));
            }
            boolean pier = t == 1 || t == length - 1;
            if (side < 3) {
                if (slab) world.set(x, deck + 1, z, "stone_brick_slab");
            } else {
                int high = pier ? 4 : slab ? 2 : 1;
                for (int up = 1; up <= high; up++) world.set(x, deck + up, z, stone(x, deck + up, z));
                if (pier) world.set(x, deck + 5, z, "lantern");
                else if (!slab) world.set(x, deck + 2, z, "stone_brick_slab");
            }
        }
        if (side == 4 || side == 5) {
            // Lo que ocupa la madera en esta columna: llega hasta donde empieza la siguiente, para que no queden huecos
            int high = base + (int) Math.round(bough(off, half, top));
            int low = base + (int) Math.round(bough(Math.abs(off) + 1, half, top)) - 2;
            low = Math.min(low, high - 2);
            boolean foot = Math.abs(off) >= half - 1;
            if (foot) for (low = Math.min(low, base); low > base - 14 && open(world, x, low - 1, z) && !world.water(x, low - 1, z); low--) ;
            if (side == 4) {
                for (int y = low; y <= high; y++) {
                    int check = Math.floorMod(y + (t >> 1), 3);
                    world.set(x, y, z, check == 0 ? "spruce_log[axis=y]" : check == 1 ? "spruce_planks" : "dark_oak_log[axis=y]");
                }
                for (int y = high + 1; y <= high + (RoadPlan.mix(x, 3, z, 3) == 0 ? 2 : 1); y++) leaves(world, x, y, z, false);
                // Farolillos colgados de la madera, cada uno a su altura
                int n = Math.floorMod((int) Math.round(Math.abs(off)), 4);
                if (!foot && n == (l > 0 ? 1 : 3)) {
                    int chain = RoadPlan.mix(x, 5, z, 3);
                    boolean room = true;
                    for (int y = low - 1; y >= low - 2 - chain; y--) room &= world.air(x, y, z);
                    if (room) {
                        for (int y = low - 1; y >= low - chain; y--) world.set(x, y, z, "chain");
                        world.set(x, low - 1 - chain, z, "lantern[hanging=true]");
                    }
                }
            } else {
                // La enredadera por fuera: una cortina en los pies, y arriba solo el borde, que se vea la madera
                for (int y = low; y <= high + 1; y++) {
                    if (foot || y > high || y == high && RoadPlan.mix(x, y, z, 3) > 0 || RoadPlan.mix(x, y, z, 7) == 0) leaves(world, x, y, z, false);
                }
            }
        }
    }

    /** Hueco: aire, agua o hierbas. */
    private static boolean open(World world, int x, int y, int z) {
        return world.air(x, y, z) || world.water(x, y, z) || world.loose(x, y, z) || world.leaves(x, y, z);
    }

    /** Flores a los lados de las entradas, cada vez mas sueltas. */
    private static void garden(World world, int x, int z, int side, int far) {
        if (side < 4 || RoadPlan.mix(x, 7, z, 9) > 6 - far / 2) return;
        int y = world.surface(x, z);
        if (world.soil(x, y, z) && (world.air(x, y + 1, z) || world.loose(x, y + 1, z)) && !world.leaves(x, y + 2, z)) {
            world.set(x, y + 1, z, FLOWERS[RoadPlan.mix(x, 8, z, FLOWERS.length)]);
        }
    }

    // ---------- El de madera ----------

    private static void timber(World world, Span span, int t, int l, int x, int z) {
        int length = span.length(), side = Math.abs(l), y = (int) Math.round(span.y);
        if (t < 0 || t > length || side > 4) return;
        boolean alongX = Math.abs(span.bx - span.ax) > Math.abs(span.bz - span.az);
        String run = alongX ? "[axis=x]" : "[axis=z]", cross = alongX ? "[axis=z]" : "[axis=x]";
        String ahead = alongX ? "east" : "south", back = alongX ? "west" : "north";
        // 'l' crece hacia el sur si va hacia el este, y hacia el oeste si va hacia el sur
        String out = alongX ? l > 0 ? "south" : "north" : l > 0 ? "west" : "east";
        String in = alongX ? l > 0 ? "north" : "south" : l > 0 ? "east" : "west";
        int place = Math.floorMod(t, BAY), post = Math.min(place, BAY - place);
        // Hacia el pie derecho mas cercano
        String toPost = place * 2 < BAY ? back : ahead, toMiddle = place * 2 < BAY ? ahead : back;
        boolean upright = place == 0, end = t == 0 || t == length;

        if (side <= 2) {
            for (int up = 1; up <= 5; up++) if (!world.air(x, y + up, z)) world.set(x, y + up, z, "air");
            int mix = RoadPlan.mix(x, 0, z, 10);
            world.set(x, y, z, side == 2 ? "spruce_planks" : mix < 4 ? "andesite" : mix < 7 ? "cobblestone" : mix < 9 ? "stone" : "mossy_cobblestone");
            hang(world, x, y - 1, z, upright ? "oak_log" + cross : "spruce_slab[type=top]");
            if (side == 2 && upright) hang(world, x, y - 2, z, "spruce_stairs[half=top,facing=" + out + "]");
            // El piso bajo de la celosia
            hang(world, x, y - 7, z, upright ? "oak_log" + cross : side == 2 ? "spruce_planks" : side == 1 && post < 3 ? "spruce_slab" : "air");
            // La pergola: una viga por vano, travesanios y algo de verde
            if (upright) {
                world.set(x, y + 6, z, "stripped_spruce_log" + cross);
                if (side == 2) world.set(x, y + 5, z, "spruce_stairs[half=top,facing=" + out + "]");
                if (side == 0 && t % (2 * BAY) == 0) world.set(x, y + 5, z, "lantern[hanging=true]");
            } else if (post % 2 == 0) {
                world.set(x, y + 6, z, "spruce_trapdoor[half=top,facing=" + ahead + "]");
            } else if (side == 2 && RoadPlan.mix(x, 2, z, 3) == 0) {
                world.set(x, y + 6, z, leaf(x, y, z, true));
            }
        } else if (side == 3) {
            for (int up = 2; up <= 5; up++) if (!world.air(x, y + up, z)) world.set(x, y + up, z, "air");
            world.set(x, y, z, "oak_log" + run);
            hang(world, x, y - 1, z, "spruce_planks");
            hang(world, x, y - 7, z, upright ? "oak_log[axis=y]" : "spruce_planks");
            hang(world, x, y - 8, z, upright ? "spruce_planks" : post == 1 ? "spruce_stairs[half=top,facing=" + toPost + "]" : "spruce_slab[type=top]");
            if (upright) {
                for (int up = 1; up <= 5; up++) world.set(x, y + up, z, "oak_log[axis=y]");
                for (int down = 2; down <= 6; down++) hang(world, x, y - down, z, "oak_log[axis=y]");
            } else {
                world.set(x, y + 1, z, post >= 3 ? "oak_log" + run : "spruce_planks");
                world.set(x, y + 2, z, post == 1 ? "spruce_stairs[facing=" + toPost + "]" : "spruce_slab");
                // Las tornapuntas: de cada pie derecho sube una escalera hacia el centro del vano, y dibujan un arco
                int step = y - 7 + post;
                hang(world, x, step, z, "spruce_planks");
                hang(world, x, step + 1, z, post == BAY / 2 ? "spruce_planks" : "spruce_stairs[facing=" + toMiddle + "]");
                if (step - 1 > y - 7) hang(world, x, step - 1, z, post == BAY / 2 ? "spruce_slab[type=top]" : "spruce_stairs[half=top,facing=" + toPost + "]");
                if (post == 1) world.set(x, y + 5, z, "spruce_stairs[half=top,facing=" + toPost + "]");
                else if (post == 2 && RoadPlan.mix(x, 4, z, 3) > 0) world.set(x, y + 5, z, leaf(x, y + 5, z, true));
            }
            // La solera de arriba, con un remate sobre cada pie
            world.set(x, y + 6, z, "spruce_planks");
            world.set(x, y + 7, z, upright ? "spruce_planks" : post == 1 ? "spruce_stairs[facing=" + toPost + "]"
                    : RoadPlan.mix(x, 6, z, 4) == 0 ? leaf(x, y + 7, z, true) : "spruce_slab");
            if (upright) world.set(x, y + 8, z, "spruce_slab");
        } else {
            // Por fuera: mensula con maceta y farol, y matas de azalea colgando de la solera
            hang(world, x, y + 6, z, "spruce_slab[type=top]");
            if (upright) {
                hang(world, x, y + 1, z, "spruce_trapdoor[half=top,facing=" + out + "]");
                hang(world, x, y, z, "chain");
                if (world.air(x, y - 1, z)) world.set(x, y - 1, z, "lantern[hanging=true]");
                hang(world, x, y + 2, z, POTS[RoadPlan.mix(x, 9, z, POTS.length)]);
                hang(world, x, y + 5, z, "spruce_stairs[half=top,facing=" + in + "]");
            } else {
                int bunch = RoadPlan.mix(span.aside(x, z) * 3 + t / BAY, 2, t / BAY, 4), hangs = post == 1 ? bunch : post == 2 ? bunch - 1 : 0;
                if (place > BAY / 2) hangs--;
                for (int down = 0; down < hangs; down++) hang(world, x, y + 5 - down, z, leaf(x, y + 5 - down, z, true));
                hang(world, x, y, z, post == 1 ? "spruce_stairs[half=top,facing=" + in + "]" : "spruce_slab[type=top]");
            }
        }
        // Estribos de piedra en las dos paredes
        if (end && side <= 3) {
            for (int down = 1; down <= 24 && open(world, x, y - down, z) || down <= 8 && !world.firm(x, y - down, z); down++) {
                world.set(x, y - down, z, RoadPlan.mix(x, down, z, 3) == 0 ? "mossy_cobblestone" : "cobblestone");
            }
        }
    }
}
