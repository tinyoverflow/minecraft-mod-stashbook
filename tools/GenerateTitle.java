import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.LinearGradientPaint;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.Area;
import java.awt.geom.Path2D;
import java.awt.geom.PathIterator;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Map;
import java.util.Random;
import javax.imageio.ImageIO;

/**
 * Zeichnet das Titelbild: ein Bild aus dem Spiel, das unten ausläuft, davor das Logo und der Name in räumlichen Pixelbuchstaben.
 * Aufruf im Projektordner: java tools/GenerateTitle.java <Hintergrund 2560x1440> gallery/title.png
 * Den Hintergrund nimmt GalleryGameTest als title-background auf.
 */
public class GenerateTitle {
    /** Die README zeigt das Bild etwa 838 Bildpunkte breit. Ecken und Abstand sind in dieser Größe gemeint. */
    static final double SHOWN = 1800 / 838.0, RADIUS = 8 * SHOWN, SPACE = 32 * SHOWN;
    static final int W = 1800, SCALE = 2;
    /** Breite einer Spalte, Höhe einer Zeile und Dicke der Buchstaben in Bildpunkten. */
    static final double COLUMN = 21, ROW = 8.2, DEPTH = 56, TOP = 440;
    static final int ROWS = 22;
    /** Wie stark Oberkante und Rückseite zur Bildmitte zusammenlaufen. */
    static final double TILT = .945, BACK = .952;
    static final int OUTLINE = 0x0d0704;
    static final float EDGE = 24, CLOSE = 12;
    /** Unter dem Schriftzug samt Umriss bleibt Platz bis zum Text der README. */
    static final int H = (int) Math.round(TOP + ROWS * ROW + DEPTH + EDGE / 2 + SPACE);

    /** Je Buchstabe Paare aus Zeilenzahl und Muster, zusammen 22 Zeilen zu 7 Spalten. */
    static final Map<Character, Object[]> GLYPHS = Map.of(
        'S', new Object[] {4, "#######", 5, "###....", 4, "#######", 5, "....###", 4, "#######"},
        'T', new Object[] {4, "#######", 18, "..###.."},
        'A', new Object[] {4, "#######", 5, "###.###", 4, "#######", 9, "###.###"},
        'H', new Object[] {9, "###.###", 4, "#######", 9, "###.###"},
        'B', new Object[] {4, "######.", 5, "###.##.", 4, "#######", 5, "###.###", 4, "#######"},
        'O', new Object[] {4, "#######", 14, "###.###", 4, "#######"},
        'K', new Object[] {6, "###.###", 3, "######.", 4, "#####..", 3, "######.", 6, "###.###"});

    public static void main(String[] args) throws Exception {
        var image = new BufferedImage(W * SCALE, H * SCALE, BufferedImage.TYPE_INT_ARGB);
        var g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.scale(SCALE, SCALE);
        background(g, ImageIO.read(new File(args[0])));
        icon(g, ImageIO.read(new File("src/main/resources/assets/stashbook/icon.png")));
        title(g, "STASHBOOK");
        g.dispose();

        var out = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
        var small = out.createGraphics();
        small.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        small.drawImage(image, 0, 0, W, H, null);
        small.dispose();
        ImageIO.write(out, "png", new File(args[1]));
    }

    static void background(Graphics2D g, BufferedImage shot) {
        int height = 610, fade = 420;
        // Ausschnitt ohne die hellen Fenster am Rand
        int x = 330, from = 420;
        var layer = new BufferedImage(W, height, BufferedImage.TYPE_INT_ARGB);
        var l = layer.createGraphics();
        l.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        double factor = W / (double) (shot.getWidth() - 2 * x);
        l.drawImage(shot, (int) (-x * factor), (int) (-from * factor), (int) (shot.getWidth() * factor), (int) (shot.getHeight() * factor), null);
        l.setComposite(AlphaComposite.DstIn);
        for (int y = fade; y < height; y++) {
            double t = 1 - (y - fade) / (double) (height - fade);
            l.setColor(new Color(0f, 0f, 0f, (float) (t * t * (3 - 2 * t))));
            l.fillRect(0, y, W, 1);
        }
        // Unten läuft das Bild aus, nur die oberen Ecken sind zu sehen.
        var corners = new BufferedImage(W, height, BufferedImage.TYPE_INT_ARGB);
        var c = corners.createGraphics();
        c.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        c.fill(new RoundRectangle2D.Double(0, 0, W, height, 2 * RADIUS, 2 * RADIUS));
        c.dispose();
        l.drawImage(corners, 0, 0, null);
        l.dispose();
        g.drawImage(layer, 0, 0, null);
    }

    /** Das Mod-Logo steht leicht gekippt hinter dem Schriftzug. */
    static void icon(Graphics2D g, BufferedImage icon) {
        double size = 288, edge = 8;
        var black = new BufferedImage(icon.getWidth(), icon.getHeight(), BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < icon.getHeight(); y++) for (int x = 0; x < icon.getWidth(); x++) {
            if (icon.getRGB(x, y) >>> 24 != 0) black.setRGB(x, y, 0xff000000 | OUTLINE);
        }
        var before = g.getTransform();
        g.translate(W / 2.0, 318);
        g.rotate(Math.toRadians(-8));
        g.scale(size / icon.getWidth(), size / icon.getHeight());
        g.translate(-icon.getWidth() / 2.0, -icon.getHeight() / 2.0);
        double step = edge * icon.getWidth() / size;
        for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) {
            g.drawImage(black, AffineTransform.getTranslateInstance(dx * step, dy * step), null);
        }
        g.drawImage(icon, 0, 0, null);
        g.setTransform(before);
    }

    static void title(Graphics2D g, String text) {
        int columns = text.length() * 8 - 1;
        var grid = new boolean[ROWS][columns];
        for (int i = 0; i < text.length(); i++) {
            Object[] glyph = GLYPHS.get(text.charAt(i));
            int row = 0;
            for (int part = 0; part < glyph.length; part += 2) {
                for (int n = 0; n < (int) glyph[part]; n++, row++) {
                    for (int x = 0; x < 7; x++) grid[row][i * 8 + x] = ((String) glyph[part + 1]).charAt(x) == '#';
                }
            }
        }
        double middle = columns / 2.0;

        // Umriss und Seiten sind eine schwarze Fläche. Die Silhouette entsteht als eine Form,
        // nur so bekommt die Linie darum überall saubere Ecken.
        var silhouette = new Area();
        for (int y = 0; y < ROWS; ) {
            int top = y;
            while (y < ROWS && Arrays.equals(grid[y], grid[top])) y++;
            int bottom = y;
            runs(grid, top, (from, to) -> silhouette.add(new Area(hull(
                at(from - middle, top, 0), at(to - middle, top, 0), at(from - middle, bottom, 0), at(to - middle, bottom, 0),
                at(from - middle, top, 1), at(to - middle, top, 1), at(from - middle, bottom, 1), at(to - middle, bottom, 1)))));
        }
        // Etwas zu weit und wieder zurück: Das schließt Kerben und Spalte zwischen den Buchstaben.
        var outline = clean(grow(clean(grow(clean(silhouette), EDGE / 2 + CLOSE)), -CLOSE));
        g.setColor(new Color(OUTLINE));
        g.fill(outline);

        // Unterseite der Buchstaben
        double base = TOP + ROWS * ROW;
        g.setPaint(new GradientPaint(0, (float) base, new Color(0x7a4517), 0, (float) (base + DEPTH), new Color(0x4d280c)));
        runs(grid, ROWS - 1, (from, to) ->
            g.fill(quad(at(from - middle, ROWS, 0), at(to - middle, ROWS, 0), at(to - middle, ROWS, 1), at(from - middle, ROWS, 1))));

        // Front
        g.setPaint(new LinearGradientPaint(0, (float) TOP, 0, (float) base, new float[] {0, .55f, 1},
            new Color[] {new Color(0xb06a1e), new Color(0xd9962f), new Color(0xf0c665)}));
        var front = new Path2D.Double(Path2D.WIND_NON_ZERO);
        for (int y = 0; y < ROWS; y++) {
            int row = y;
            // Etwas Überlappung, damit zwischen den Zeilen keine Fugen bleiben
            double below = y + 1 < ROWS ? .1 : 0;
            runs(grid, y, (from, to) -> {
                for (int x = from; x < to; x++) {
                    double end = row + 1 + (filled(grid, row + 1, x) ? below : 0);
                    front.append(quad(at(x - middle, row, 0), at(Math.min(to, x + 1.05) - middle, row, 0),
                        at(Math.min(to, x + 1.05) - middle, end, 0), at(x - middle, end, 0)), false);
                }
            });
        }
        g.fill(front);

        // Noppen: hellere Quadrate mit Glanzkante
        var random = new Random(5);
        for (int i = 0; i < text.length(); i++) {
            var taken = new ArrayList<double[]>();
            for (int attempt = 0; attempt < 400 && taken.size() < 5; attempt++) {
                boolean big = taken.size() < 2;
                double w = big ? .85 : .5, h = w * COLUMN / ROW;
                double x = i * 8 + random.nextInt(14) / 2.0 + .25, y = 1.5 + random.nextInt(18);
                boolean free = taken.stream().noneMatch(t -> Math.abs(t[0] - x) < 1.6 && Math.abs(t[1] - y) < 5);
                for (double cx : new double[] {x - .3, x + w / 2, x + w + .3}) for (double cy : new double[] {y - .8, y + h / 2, y + h + .8}) {
                    free &= filled(grid, (int) Math.floor(cy), (int) Math.floor(cx));
                }
                if (!free) continue;
                taken.add(new double[] {x, y});
                double l = x - middle, r = l + w;
                g.setColor(new Color(0xf6d88e));
                g.fill(quad(at(l, y, 0), at(r, y, 0), at(r, y + h, 0), at(l, y + h, 0)));
                g.setColor(new Color(0xfff4d0));
                g.fill(quad(at(l, y + h - .3, 0), at(r, y + h - .3, 0), at(r, y + h, 0), at(l, y + h, 0)));
            }
        }

        // Glanzkanten
        for (int y = 0; y < ROWS; y++) for (int x = 0; x < columns; x++) {
            if (!grid[y][x]) continue;
            double l = x - middle, r = l + 1, line = .38;
            g.setColor(new Color(255, 236, 180, 130));
            if (!filled(grid, y, x - 1)) g.fill(quad(at(l, y, 0), at(l + .1, y, 0), at(l + .1, y + 1, 0), at(l, y + 1, 0)));
            if (!filled(grid, y, x + 1)) g.fill(quad(at(r - .1, y, 0), at(r, y, 0), at(r, y + 1, 0), at(r - .1, y + 1, 0)));
            g.setColor(new Color(0xfff0c2));
            if (!filled(grid, y - 1, x)) g.fill(quad(at(l, y, 0), at(r, y, 0), at(r, y + line, 0), at(l, y + line, 0)));
            if (!filled(grid, y + 1, x)) g.fill(quad(at(l, y + 1 - line, 0), at(r, y + 1 - line, 0), at(r, y + 1, 0), at(l, y + 1, 0)));
        }
    }

    /** Rechnet Spalte und Zeile auf den Bildpunkt um, back = 1 liegt auf der Rückseite. */
    static double[] at(double column, double row, int back) {
        double narrowing = (TILT + (1 - TILT) * row / ROWS) * (back == 1 ? BACK : 1);
        return new double[] {W / 2.0 + column * COLUMN * narrowing, TOP + row * ROW + back * DEPTH};
    }

    static Path2D quad(double[]... corners) {
        var path = new Path2D.Double();
        path.moveTo(corners[0][0], corners[0][1]);
        for (int i = 1; i < corners.length; i++) path.lineTo(corners[i][0], corners[i][1]);
        path.closePath();
        return path;
    }

    /** Konvexe Hülle: ein Balken samt seiner Tiefe von vorn bis hinten. */
    static Path2D hull(double[]... points) {
        Arrays.sort(points, (p, q) -> p[0] != q[0] ? Double.compare(p[0], q[0]) : Double.compare(p[1], q[1]));
        var hull = new ArrayList<double[]>();
        for (int pass = 0; pass < 2; pass++) {
            int start = hull.size();
            for (int i = 0; i < points.length; i++) {
                double[] p = points[pass == 0 ? i : points.length - 1 - i];
                while (hull.size() >= start + 2 && turn(hull.get(hull.size() - 2), hull.get(hull.size() - 1), p) <= 0) hull.removeLast();
                hull.add(p);
            }
            hull.removeLast();
        }
        return quad(hull.toArray(double[][]::new));
    }

    static double turn(double[] a, double[] b, double[] c) {
        return (b[0] - a[0]) * (c[1] - a[1]) - (b[1] - a[1]) * (c[0] - a[0]);
    }

    /** Vergrößert oder verkleinert eine Form ringsum, Ecken bleiben eckig. */
    static Area grow(Path2D shape, float by) {
        var result = new Area(shape);
        var border = new Area(new BasicStroke(2 * Math.abs(by), BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 4).createStrokedShape(shape));
        if (by > 0) result.add(border); else result.subtract(border);
        return result;
    }

    /** Entfernt überzählige Punkte, an denen die Umrisslinie sonst Zacken bekäme. */
    static Path2D clean(Area area) {
        var result = new Path2D.Double(Path2D.WIND_EVEN_ODD);
        var ring = new ArrayList<double[]>();
        for (var it = area.getPathIterator(null); !it.isDone(); it.next()) {
            var c = new double[6];
            if (it.currentSegment(c) != PathIterator.SEG_CLOSE) {
                ring.add(new double[] {c[0], c[1]});
                continue;
            }
            for (boolean changed = true; changed && ring.size() > 2; ) {
                changed = false;
                for (int i = 0; i < ring.size() && ring.size() > 2; i++) {
                    double[] a = ring.get((i + ring.size() - 1) % ring.size()), b = ring.get(i), d = ring.get((i + 1) % ring.size());
                    double length = Math.hypot(d[0] - a[0], d[1] - a[1]);
                    boolean straight = Math.abs(turn(a, b, d)) < .4 * length;
                    if (Math.hypot(b[0] - a[0], b[1] - a[1]) < .8 || straight) {
                        ring.remove(i--);
                        changed = true;
                    }
                }
            }
            if (ring.size() > 2) result.append(quad(ring.toArray(double[][]::new)), false);
            ring.clear();
        }
        return result;
    }

    interface Run { void use(int from, int to); }

    static void runs(boolean[][] grid, int y, Run action) {
        for (int x = 0; x < grid[y].length; x++) {
            if (!grid[y][x]) continue;
            int from = x;
            while (filled(grid, y, x)) x++;
            action.use(from, x);
        }
    }

    static boolean filled(boolean[][] grid, int y, int x) {
        return y >= 0 && y < grid.length && x >= 0 && x < grid[y].length && grid[y][x];
    }
}
