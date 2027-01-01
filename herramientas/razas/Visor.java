import com.miejercito.cuerpo.*;
import com.miejercito.reino.*;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import javax.imageio.ImageIO;

/**
 * Dibuja vecinos fuera del juego con el mismo codigo de piezas, colores y movimiento, para ver las razas sin abrir Minecraft.
 *   java Visor <recursos> <salida.png> <ancho> <alto> <columnas> caso caso...      caso = RAZA:semilla:ANIMO:giro[:andar[:colas]]
 */
public class Visor {
    static String res;
    static final Random R = new Random();

    static int[] read(String f) throws Exception {
        BufferedImage i = ImageIO.read(new File(res + "/textures/" + f));
        int[] p = new int[i.getWidth() * i.getHeight()];
        i.getRGB(0, 0, i.getWidth(), i.getHeight(), p, 0, i.getWidth());
        return p;
    }

    static String pick(String dir, int n) {
        String[] l = new File(res + "/textures/npc/" + dir).list();
        Arrays.sort(l);
        return "npc/" + dir + "/" + l[Math.floorMod(n, l.length)];
    }

    static int palette(String f, float down, float across) throws Exception {
        int[] p = read("npc/" + f);
        return p[(int) (down * 31) * 32 + (int) (across * 31)] & 0xFFFFFF;
    }

    static class Lienzo implements Stage {
        final Deque<double[]> stack = new ArrayDeque<>();
        double[] m = {1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0};
        final int w, h;
        final int[] rgb;
        final double[] depth;
        final int[] sheet;
        double zoom = 1;

        Lienzo(int w, int h, int[] sheet) {
            this.w = w;
            this.h = h;
            this.sheet = sheet;
            rgb = new int[w * h];
            depth = new double[w * h];
            Arrays.fill(depth, 1e9);
        }

        static double[] mul(double[] a, double[] b) {
            double[] o = new double[12];
            for (int i = 0; i < 3; i++) for (int j = 0; j < 4; j++) o[i * 4 + j] = a[i * 4] * b[j] + a[i * 4 + 1] * b[4 + j] + a[i * 4 + 2] * b[8 + j] + (j == 3 ? a[i * 4 + 3] : 0);
            return o;
        }

        public void push() { stack.push(m); }

        public void pop() { m = stack.pop(); }

        public void move(float x, float y, float z) { m = mul(m, new double[] {1, 0, 0, x, 0, 1, 0, y, 0, 0, 1, z}); }

        public void turn(float x, float y, float z) {
            double c = Math.cos(z), s = Math.sin(z);
            if (z != 0) m = mul(m, new double[] {c, -s, 0, 0, s, c, 0, 0, 0, 0, 1, 0});
            c = Math.cos(y);
            s = Math.sin(y);
            if (y != 0) m = mul(m, new double[] {c, 0, s, 0, 0, 1, 0, 0, -s, 0, c, 0});
            c = Math.cos(x);
            s = Math.sin(x);
            if (x != 0) m = mul(m, new double[] {1, 0, 0, 0, 0, c, -s, 0, 0, s, c, 0});
        }

        public void scale(float x, float y, float z) { m = mul(m, new double[] {x, 0, 0, 0, 0, y, 0, 0, 0, 0, z, 0}); }

        double[] at(double x, double y, double z) {
            return new double[] {m[0] * x + m[1] * y + m[2] * z + m[3], m[4] * x + m[5] * y + m[6] * z + m[7], m[8] * x + m[9] * y + m[10] * z + m[11]};
        }

        public void box(float x, float y, float z, float w, float h, float d, Skin skin, int color) {
            int u = skin.ordinal() % 4 * 16, v = skin.ordinal() / 4 * 16;
            float a = Math.min(15.9F, w), b = Math.min(15.9F, h), c = Math.min(15.9F, d);
            cube(x, y, z, w, h, d, new float[][] {{u, v, a, b}, {u, v, a, b}, {u, v, c, b}, {u, v, c, b}, {u, v, a, c}, {u, v, a, c}}, sheet, 64, color);
        }

        /** Caras: delante, detras, derecha (-x), izquierda (+x), arriba, abajo. */
        void cube(double x, double y, double z, double w, double h, double d, float[][] uv, int[] tex, int size, int color) {
            double X = x + w, Y = y + h, Z = z + d;
            double[][][] f = {{{x, y, z}, {X, y, z}, {X, Y, z}, {x, Y, z}}, {{X, y, Z}, {x, y, Z}, {x, Y, Z}, {X, Y, Z}}, {{x, y, Z}, {x, y, z}, {x, Y, z}, {x, Y, Z}}, {{X, y, z}, {X, y, Z}, {X, Y, Z}, {X, Y, z}},
                    {{x, y, Z}, {X, y, Z}, {X, y, z}, {x, y, z}}, {{x, Y, z}, {X, Y, z}, {X, Y, Z}, {x, Y, Z}}};
            for (int i = 0; i < 6; i++) quad(f[i], uv[i], tex, size, color);
        }

        void quad(double[][] q, float[] uv, int[] tex, int size, int color) {
            double[][] p = new double[4][];
            for (int i = 0; i < 4; i++) p[i] = at(q[i][0], q[i][1], q[i][2]);
            double ax = p[1][0] - p[0][0], ay = p[1][1] - p[0][1], az = p[1][2] - p[0][2], bx = p[3][0] - p[0][0], by = p[3][1] - p[0][1], bz = p[3][2] - p[0][2];
            double nx = ay * bz - az * by, ny = az * bx - ax * bz, nz = ax * by - ay * bx, n = Math.sqrt(nx * nx + ny * ny + nz * nz) + 1e-9;
            if (nz > 0) {
                nx = -nx;
                ny = -ny;
                nz = -nz;
            }
            double light = Math.min(1, 0.55 + 0.45 * Math.max(0, (-nx * 0.35 - ny * 0.75 - nz * 0.65) / n));
            double det = ax * by - ay * bx;
            if (Math.abs(det) < 1e-9) return;
            int x0 = (int) Math.floor(min(p, 0)), x1 = (int) Math.ceil(max(p, 0)), y0 = (int) Math.floor(min(p, 1)), y1 = (int) Math.ceil(max(p, 1));
            for (int y = Math.max(0, y0); y < Math.min(h, y1 + 1); y++) for (int x = Math.max(0, x0); x < Math.min(w, x1 + 1); x++) {
                double dx = x + 0.5 - p[0][0], dy = y + 0.5 - p[0][1], s = (dx * by - dy * bx) / det, t = (ax * dy - ay * dx) / det;
                if (s < 0 || t < 0 || s > 1 || t > 1) continue;
                double z = p[0][2] + s * az + t * bz;
                if (z >= depth[y * w + x]) continue;
                int c = tex[Math.min(size - 1, (int) (uv[1] + t * uv[3] * 0.9999)) * size + Math.min(size - 1, (int) (uv[0] + s * uv[2] * 0.9999))];
                if (c >>> 24 < 30) continue;
                depth[y * w + x] = z;
                int r = (int) ((c >> 16 & 255) * (color >> 16 & 255) / 255 * light), g = (int) ((c >> 8 & 255) * (color >> 8 & 255) / 255 * light), b = (int) ((c & 255) * (color & 255) / 255 * light);
                rgb[y * w + x] = 0xFF000000 | r << 16 | g << 8 | b;
            }
        }

        static double min(double[][] p, int k) { return Math.min(Math.min(p[0][k], p[1][k]), Math.min(p[2][k], p[3][k])); }

        static double max(double[][] p, int k) { return Math.max(Math.max(p[0][k], p[1][k]), Math.max(p[2][k], p[3][k])); }

        /** Una pieza del muneco con el reparto de siempre de las pieles. */
        void part(double x, double y, double z, double w, double h, double d, float u, float v, int[] tex, double grow) {
            float W = (float) w, H = (float) h, D = (float) d;
            cube(x - grow, y - grow, z - grow, w + 2 * grow, h + 2 * grow, d + 2 * grow, new float[][] {{u + D, v + D, W, H}, {u + 2 * D + W, v + D, W, H}, {u, v + D, D, H}, {u + D + W, v + D, D, H}, {u + D, v, W, D}, {u + D + W, v, W, D}}, tex, 64, 0xFFFFFF);
        }
    }

    public static void main(String[] a) throws Exception {
        res = a[0];
        int w = Integer.parseInt(a[2]), h = Integer.parseInt(a[3]), cols = Integer.parseInt(a[4]), n = a.length - 5;
        BufferedImage out = new BufferedImage(w * cols, h * ((n + cols - 1) / cols), BufferedImage.TYPE_INT_RGB);
        int[] sheet = read("entity/razas.png");
        for (int i = 0; i < n; i++) {
            String[] c = a[5 + i].split(":");
            Race race = Race.valueOf(c[0]);
            long seed = Long.parseLong(c[1]);
            Mood mood = Mood.valueOf(c[2]);
            float yaw = Float.parseFloat(c[3]), speed = c.length > 4 ? Float.parseFloat(c[4]) : 0;
            Genome g = Genome.random(new Random(seed * 7919)).withRace(race);
            if (c.length > 5) {
                Traits t = g.traits();
                g = new Genome(g.female(), g.size(), g.width(), g.breast(), g.melanin(), g.hemoglobin(), g.eumelanin(), g.pheomelanin(), g.eyes(), g.face(), g.style(), race,
                        new Traits(t.ears(), t.tail(), t.horns(), t.wings(), t.plume(), t.pattern(), t.glow(), Integer.parseInt(c[5]), t.marks(), c.length > 6 ? Race.valueOf(c[6]) : t.blood()));
            }
            long genes = g.pack();
            g = Genome.unpack(genes, g.packTraits());
            String sex = g.female() ? "female" : "male";
            Looks l = Looks.of(g, palette("color_skin.png", SkinPainter.skinTone(g), SkinPainter.skinRedness(g)), palette("color_hair.png", g.eumelanin(), g.pheomelanin()));
            String[] fits = {"campesino", "noble", "mercader", "herrero", "bibliotecario", "ciudadano"};
            int[] skin = SkinPainter.paint(read("npc/skin/" + sex + "/0.png"), read(pick("face", SkinPainter.pick(genes, 2, 11))), read(pick("clothing/" + sex + "/" + fits[(int) Math.floorMod(seed, 6L)], (int) seed)),
                    read(pick("hair/" + sex, Math.round(g.style() * 63))), new int[4096], g, l, true);
            Motion m = new Motion((int) seed * 13);
            for (int k = 0; k < 400; k++) m.update(new Motion.Sense(mood, c.length > 7, false, Float.NaN, speed, k * 0.5F, 0, 0, false, false, false), g, 0.5F);
            Lienzo s = new Lienzo(w, h, sheet);
            float unit = h / 46F;
            s.move(w / 2F, h * 0.35F, 0);
            s.scale(unit, unit, unit);
            s.turn(0.12F, 0, 0);
            s.turn(0, (float) Math.toRadians(yaw), 0);
            s.scale(g.widthScale(), g.heightScale(), g.widthScale());
            s.part(-4, -8, -4, 8, 8, 8, 0, 0, skin, 0);
            s.part(-4, -8, -4, 8, 8, 8, 32, 0, skin, 0.5);
            s.part(-4, 0, -2, 8, 12, 4, 16, 16, skin, 0);
            s.part(-4, 0, -2, 8, 12, 4, 16, 32, skin, 0.25);
            s.part(-8, 0, -2, 4, 12, 4, 40, 16, skin, 0);
            s.part(-8, 0, -2, 4, 12, 4, 40, 32, skin, 0.25);
            s.part(4, 0, -2, 4, 12, 4, 32, 48, skin, 0);
            s.part(4, 0, -2, 4, 12, 4, 48, 48, skin, 0.25);
            s.part(-3.9, 12, -2, 4, 12, 4, 0, 16, skin, 0);
            s.part(-3.9, 12, -2, 4, 12, 4, 0, 32, skin, 0.25);
            s.part(-0.1, 12, -2, 4, 12, 4, 16, 48, skin, 0);
            s.part(-0.1, 12, -2, 4, 12, 4, 0, 48, skin, 0.25);
            s.push();
            Anatomy.head(s, g, l, m, false, false);
            s.pop();
            s.push();
            Anatomy.body(s, g, l, m, false, false);
            s.pop();
            Graphics2D d = out.createGraphics();
            d.setColor(new Color(0x8FA6B4));
            d.fillRect(i % cols * w, i / cols * h, w, h);
            BufferedImage one = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            one.setRGB(0, 0, w, h, s.rgb, 0, w);
            d.drawImage(one, i % cols * w, i / cols * h, null);
            d.setColor(Color.BLACK);
            d.drawString(a[5 + i], i % cols * w + 6, i / cols * h + 14);
        }
        ImageIO.write(out, "png", new File(a[1]));
    }
}
