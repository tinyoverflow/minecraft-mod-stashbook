import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import javax.imageio.ImageIO;

/**
 * Zeichnet Icon, Lesezeichen und Spielfigur. Die Buchtexturen liegen in Bookbinder. Aufruf im Projektordner: java tools/GenerateTextures.java
 * Gleiche Eingabe ergibt gleiche Bilder, Änderungen an Farben gehören hierher statt in die PNGs.
 */
public class GenerateTextures {
    static final Path GUI = Path.of("src/client/resources/assets/stashbook/textures/gui");
    static final int SHINE = 0x30FFFFFF;

    // Farben des hellen Buchs
    static final int OUTLINE = 0x2a160c, LEATHER = 0x6d3f22, LEATHER_LIGHT = 0x8a5430, LEATHER_DARK = 0x4e2b16;
    static final int BRASS = 0xd9a441, BRASS_LIGHT = 0xf5d483, BRASS_DARK = 0x94691f;
    static final int PAGE = 0xf3e6c4, PAGE_MIDDLE = 0xd8c294, RIBBON = 0xb5472f;

    public static void main(String[] args) throws IOException {
        bookmarks();
        save(GUI.resolve("sprites/player.png"), player());
        save(Path.of("src/main/resources/assets/stashbook/icon.png"), enlarge(icon(), 16));
    }

    static void bookmarks() throws IOException {
        Path dir = GUI.resolve("sprites/bookmark");
        int grey = 0x8b8b8b;
        save(dir.resolve("off.png"), bookmark(0x2b2b2b, grey));
        save(dir.resolve("off_hovered.png"), bookmark(0x2b2b2b, mix(grey, 0xffffff, .25)));
        save(dir.resolve("on.png"), bookmark(OUTLINE, RIBBON));
        save(dir.resolve("on_hovered.png"), bookmark(OUTLINE, mix(RIBBON, 0xffffff, .2)));
    }

    /** Kleine Spielfigur für „hier bist du“. */
    static BufferedImage player() {
        String[] rows = {".HHHH.", ".HHHH.", ".HSSH.", ".ESSE.", ".SBBS.", "CCCCCC", "SCCCCS", "SCCCCS", ".PPPP.", ".PPPP.", ".K..K."};
        var colors = Map.of('H', 0x4a2f1b, 'S', 0xc68e6f, 'E', 0x4b3fa0, 'B', 0x8a5540, 'C', 0x1fa5a5, 'P', 0x4a45a8, 'K', 0x5c5c5c);
        var image = new BufferedImage(6, rows.length, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < rows.length; y++) for (int x = 0; x < 6; x++) {
            Integer color = colors.get(rows[y].charAt(x));
            if (color != null) image.setRGB(x, y, 0xff000000 | color);
        }
        return image;
    }

    /** Mod-Logo: ein Buch, dessen Einband eine Truhe mit Schloss ist. */
    static BufferedImage icon() {
        return draw(32, 32, g -> {
            // Lesezeichen hinter dem Buch
            rect(g, OUTLINE, 20, 25, 6, 7);
            rect(g, RIBBON, 21, 25, 4, 6);
            g.setComposite(AlphaComposite.Clear);
            g.fillRect(22, 31, 2, 1);
            rect(g, OUTLINE, 22, 30, 2, 1);
            // Umriss, Buchblock rechts und unten
            rect(g, OUTLINE, 3, 1, 25, 27);
            rect(g, OUTLINE, 2, 2, 28, 26);
            rect(g, PAGE, 5, 24, 24, 3);
            rect(g, PAGE, 26, 3, 3, 24);
            rect(g, PAGE_MIDDLE, 6, 25, 21, 1);
            rect(g, PAGE_MIDDLE, 27, 4, 1, 22);
            rect(g, OUTLINE, 3, 24, 23, 1);
            rect(g, OUTLINE, 26, 2, 1, 23);
            // Einband mit Rücken
            rect(g, LEATHER, 3, 2, 23, 22);
            rect(g, LEATHER_LIGHT, 3, 2, 23, 1);
            rect(g, LEATHER_DARK, 3, 23, 23, 1);
            rect(g, LEATHER_DARK, 3, 2, 3, 25);
            rect(g, LEATHER, 4, 3, 1, 23);
            // Deckelfuge und Bretter der Truhe
            rect(g, LEATHER_LIGHT, 7, 4, 18, 6);
            rect(g, LEATHER, 7, 7, 18, 1);
            rect(g, OUTLINE, 6, 11, 20, 1);
            rect(g, LEATHER_LIGHT, 6, 12, 20, 1);
            rect(g, LEATHER_DARK, 7, 17, 18, 1);
            // Messingecken
            for (int[] c : new int[][] {{22, 2}, {22, 20}}) {
                rect(g, BRASS, c[0], c[1], 4, 4);
                rect(g, BRASS_LIGHT, c[0], c[1], 4, 1);
                rect(g, BRASS_DARK, c[0], c[1] + 3, 4, 1);
            }
            // Schloss
            rect(g, OUTLINE, 12, 7, 8, 10);
            rect(g, BRASS, 13, 8, 6, 8);
            rect(g, BRASS_LIGHT, 13, 8, 6, 1);
            rect(g, BRASS_LIGHT, 13, 8, 1, 7);
            rect(g, BRASS_DARK, 13, 15, 6, 1);
            rect(g, BRASS_DARK, 18, 9, 1, 7);
            rect(g, OUTLINE, 15, 10, 2, 2);
            rect(g, OUTLINE, 15, 12, 2, 2);
        });
    }

    static BufferedImage enlarge(BufferedImage image, int factor) {
        return draw(image.getWidth() * factor, image.getHeight() * factor,
            g -> g.drawImage(image, 0, 0, image.getWidth() * factor, image.getHeight() * factor, null));
    }

    /** Hängt rechts am Behälter, dessen Rand die linke Kante bildet. */
    static BufferedImage bookmark(int outline, int color) {
        return draw(25, 28, g -> {
            rect(g, outline, 0, 0, 25, 28);
            rect(g, color, 0, 1, 24, 26);
            shine(g, 0, 1, 24);
        });
    }

    interface Painter { void paint(Graphics2D g); }

    static BufferedImage draw(int w, int h, Painter painter) {
        var image = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        var g = image.createGraphics();
        painter.paint(g);
        g.dispose();
        return image;
    }

    static void rect(Graphics2D g, int rgb, int x, int y, int w, int h) {
        g.setComposite(AlphaComposite.Src);
        g.setColor(new Color(rgb));
        g.fillRect(x, y, w, h);
    }

    static void shine(Graphics2D g, int x, int y, int w) {
        blend(g, SHINE & 0xffffff, (SHINE >>> 24) / 255.0, x, y, w, 1);
    }

    static void blend(Graphics2D g, int rgb, double alpha, int x, int y, int w, int h) {
        g.setComposite(AlphaComposite.SrcOver.derive((float) alpha));
        g.setColor(new Color(rgb));
        g.fillRect(x, y, w, h);
    }

    static int mix(int a, int b, double part) {
        int out = 0;
        for (int shift = 0; shift <= 16; shift += 8) {
            int from = a >> shift & 255, to = b >> shift & 255;
            out |= (int) Math.round(from + (to - from) * part) << shift;
        }
        return out;
    }

    static void save(Path file, BufferedImage image) throws IOException {
        Files.createDirectories(file.getParent());
        ImageIO.write(image, "png", file.toFile());
    }
}
