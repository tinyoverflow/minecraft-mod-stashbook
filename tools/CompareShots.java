import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;

/**
 * Vergleicht das Buch auf den Bildern aus CompareGameTest Bildpunkt für Bildpunkt.
 * Aufruf: java tools/CompareShots.java referenzA referenzB neu
 * Was sich schon zwischen den beiden Referenzen unterscheidet, etwa der Glanz auf Items, zählt nicht.
 */
public class CompareShots {
    static final Pattern NAME = Pattern.compile("(?:\\d+_)?(compare-.+\\.png)");
    static final double MAX_NOISE = 0.01;
    static final int WORLD_NOISE = 6;
    static final int WIDTH = 422, HEIGHT = 220, TABS = 26;

    public static void main(String[] args) throws IOException {
        if (args.length != 3) throw new IllegalArgumentException("Aufruf: CompareShots.java referenzA referenzB neu");
        var a = shots(Path.of(args[0]));
        var b = shots(Path.of(args[1]));
        var fresh = shots(Path.of(args[2]));
        var names = new TreeSet<>(a.keySet());
        names.addAll(b.keySet());
        names.addAll(fresh.keySet());
        boolean failed = names.isEmpty();
        for (String name : names) {
            if (!a.containsKey(name) || !b.containsKey(name) || !fresh.containsKey(name)) {
                System.out.println("FEHLT  " + name);
                failed = true;
                continue;
            }
            failed |= !compare(name, read(a.get(name)), read(b.get(name)), read(fresh.get(name)));
        }
        System.out.println(names.size() + " Bilder, " + (failed ? "NICHT gleich" : "gleich"));
        System.exit(failed ? 1 : 0);
    }

    static boolean compare(String name, BufferedImage a, BufferedImage b, BufferedImage fresh) {
        if (a.getWidth() != b.getWidth() || a.getHeight() != b.getHeight()
            || a.getWidth() != fresh.getWidth() || a.getHeight() != fresh.getHeight()) {
            System.out.println("GRÖSSE " + name);
            return false;
        }
        // Wie Minecraft die GUI-Stufe begrenzt, dazu Größe und Lage aus BookScreen.
        int gui = Math.min(name.endsWith("-small.png") ? 2 : 4, Math.min(a.getWidth() / 320, a.getHeight() / 240));
        double w = (double) a.getWidth() / gui, h = (double) a.getHeight() / gui;
        double scale = Math.min(1, Math.min((w - 16) / WIDTH, (h - 16) / HEIGHT));
        double left = (w - WIDTH * scale) / 2 * gui, top = (h - HEIGHT * scale) / 2 * gui, unit = scale * gui;
        int noise = 0, different = 0;
        String first = "";
        for (int y = (int) top + 1; y < top + HEIGHT * unit - 1; y++) for (int x = (int) left + 1; x < left + WIDTH * unit - 1; x++) {
            // Neben den Reitern und an den Ecken scheint die Welt durch, sie rauscht um wenige Stufen.
            boolean page = x > left + (TABS + 2) * unit && x < left + (WIDTH - 2) * unit
                && y > top + 2 * unit && y < top + (HEIGHT - 2) * unit;
            int allowed = page ? 0 : WORLD_NOISE;
            int expected = a.getRGB(x, y);
            if (distance(expected, b.getRGB(x, y)) > allowed) {
                noise++;
            } else if (distance(expected, fresh.getRGB(x, y)) > allowed) {
                if (different++ == 0) first = " ab " + x + "," + y;
            }
        }
        boolean ok = different == 0 && noise <= MAX_NOISE * WIDTH * HEIGHT * unit * unit;
        System.out.printf("%-6s %s Rauschen %d, Abweichungen %d%s%n", ok ? "ok" : "FEHLER", name, noise, different, first);
        return ok;
    }

    /** Größter Unterschied der drei Farbkanäle. */
    static int distance(int a, int b) {
        int most = 0;
        for (int shift = 0; shift < 24; shift += 8) most = Math.max(most, Math.abs((a >> shift & 255) - (b >> shift & 255)));
        return most;
    }

    static Map<String, Path> shots(Path folder) throws IOException {
        var found = new TreeMap<String, Path>();
        try (var files = Files.list(folder)) {
            for (Path file : files.toList()) {
                var match = NAME.matcher(file.getFileName().toString());
                if (match.matches()) found.put(match.group(1), file);
            }
        }
        return found;
    }

    static BufferedImage read(Path file) throws IOException {
        return ImageIO.read(file.toFile());
    }
}
