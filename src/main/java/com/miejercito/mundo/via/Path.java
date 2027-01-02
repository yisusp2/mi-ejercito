package com.miejercito.mundo.via;

import java.util.List;

/** Un recorrido ya trazado, para andarlo por lo avanzado: cada punto con su altura. */
public final class Path {
    public final double[] x, y, z, along;
    /** Donde empieza cada tramo de la red, en bloques desde la salida. */
    public final double[] marks;

    private Path(double[] x, double[] y, double[] z, double[] marks) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.marks = marks;
        along = new double[x.length];
        for (int i = 1; i < x.length; i++) along[i] = along[i - 1] + Math.hypot(Math.hypot(x[i] - x[i - 1], z[i] - z[i - 1]), y[i] - y[i - 1]);
    }

    /** Cada punto es {x, y, z}; "starts" son los indices en los que empieza cada tramo. */
    public static Path of(List<double[]> points, int... starts) {
        int n = points.size();
        double[] x = new double[n], y = new double[n], z = new double[n];
        for (int i = 0; i < n; i++) {
            x[i] = points.get(i)[0];
            y[i] = points.get(i)[1];
            z[i] = points.get(i)[2];
        }
        Path p = new Path(x, y, z, new double[starts.length]);
        for (int i = 0; i < starts.length; i++) p.marks[i] = p.along[Math.min(n - 1, starts[i])];
        return p;
    }

    public double length() { return along[along.length - 1]; }

    private int find(double s) {
        int lo = 0, hi = along.length - 1;
        while (hi - lo > 1) {
            int mid = lo + hi >>> 1;
            if (along[mid] <= s) lo = mid;
            else hi = mid;
        }
        return lo;
    }

    /** El punto a esa distancia de la salida. */
    public double[] at(double s) {
        s = Math.max(0, Math.min(length(), s));
        if (along.length == 1) return new double[] {x[0], y[0], z[0]};
        int i = find(s);
        double d = along[i + 1] - along[i], t = d < 1e-9 ? 0 : (s - along[i]) / d;
        return new double[] {x[i] + (x[i + 1] - x[i]) * t, y[i] + (y[i + 1] - y[i]) * t, z[i] + (z[i + 1] - z[i]) * t};
    }

    /** Hacia donde se va en ese punto, en grados de los del juego, mirando un vehiculo de ese largo. */
    public float yaw(double s, double reach) {
        double[] a = at(s - reach), b = at(s + reach);
        return (float) Math.toDegrees(Math.atan2(-(b[0] - a[0]), b[2] - a[2]));
    }

    /** La cuesta, en grados; positiva al subir. */
    public float pitch(double s, double reach) {
        double[] a = at(s - reach), b = at(s + reach);
        return (float) Math.toDegrees(Math.atan2(b[1] - a[1], Math.max(0.1, Math.hypot(b[0] - a[0], b[2] - a[2]))));
    }

    /** Lo avanzado en el punto del recorrido mas cercano a ese, buscando solo alrededor de "near". */
    public double project(double px, double pz, double near, double window) {
        double best = near, least = 1e18;
        for (double s = Math.max(0, near - window); s <= Math.min(length(), near + window); s += 1) {
            double[] q = at(s);
            double d = (q[0] - px) * (q[0] - px) + (q[2] - pz) * (q[2] - pz);
            if (d < least) {
                least = d;
                best = s;
            }
        }
        return best;
    }

    /** El tramo de la red en el que se esta. */
    public int leg(double s) {
        int n = 0;
        for (int i = 0; i < marks.length; i++) if (s >= marks[i]) n = i;
        return n;
    }
}
