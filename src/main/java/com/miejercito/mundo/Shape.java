package com.miejercito.mundo;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * El contorno de una ciudad: un poligono irregular y redondeado, con un tramo recto en cada
 * punto cardinal para la puerta. Sale de la semilla, asi que plano y muralla coinciden siempre.
 */
public final class Shape {
    /** Medio ancho del tramo recto de cada puerta. */
    static final int GATE = 20;

    /** Vertices en orden; "tower" marca los que llevan torre. */
    public record Vertex(double x, double z, boolean tower) {}

    public final List<Vertex> vertices = new ArrayList<>();

    public Shape(CityPlan.Size size, long seed) {
        Random random = new Random(seed ^ 0x57A11L);
        int r = size.radius;
        int inner = switch (size) {
            case VILLAGE -> 1;
            case TOWN, CITY -> 2;
            case CAPITAL -> 4;
        };
        // Cuatro cuadrantes en sentido horario empezando por la puerta norte
        for (int side = 0; side < 4; side++) {
            add(side, -GATE, r, false);
            add(side, GATE, r, false);
            // Esquina entre esta puerta y la siguiente
            double first = Math.atan2(GATE, r), last = Math.PI / 2 - first;
            for (int i = 1; i <= inner; i++) {
                double angle = first + (last - first) * i / (inner + 1);
                double s = Math.pow(Math.sin(2 * angle), 2);
                // La capital se abre algo mas en las esquinas para que quepa el palacio
                double bulge = size == CityPlan.Size.CAPITAL ? 0.11 : 0.04;
                double radius = r * (1 + s * (bulge + (random.nextDouble() - 0.5) * 0.12));
                add(side, radius * Math.sin(angle), radius * Math.cos(angle), true);
            }
        }
    }

    /** a a lo largo del lado, d alejandose del centro. */
    private void add(int side, double a, double d, boolean tower) {
        double[] p = switch (side) {
            case 0 -> new double[] {a, -d};
            case 1 -> new double[] {d, a};
            case 2 -> new double[] {-a, d};
            default -> new double[] {-d, -a};
        };
        vertices.add(new Vertex(p[0], p[1], tower));
    }

    /** Distancia al contorno: negativa dentro de la ciudad, positiva fuera. */
    public double distance(double x, double z) {
        double best = Double.MAX_VALUE;
        boolean inside = false;
        for (int i = 0, j = vertices.size() - 1; i < vertices.size(); j = i++) {
            Vertex a = vertices.get(j), b = vertices.get(i);
            double dx = b.x() - a.x(), dz = b.z() - a.z();
            double t = Math.max(0, Math.min(1, ((x - a.x()) * dx + (z - a.z()) * dz) / (dx * dx + dz * dz)));
            double ex = x - a.x() - t * dx, ez = z - a.z() - t * dz;
            best = Math.min(best, ex * ex + ez * ez);
            if ((a.z() > z) != (b.z() > z) && x < a.x() + (z - a.z()) / dz * dx) inside = !inside;
        }
        return inside ? -Math.sqrt(best) : Math.sqrt(best);
    }
}
