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
 * Zeichnet alle Buchtexturen. Aufruf im Projektordner: java tools/GenerateTextures.java
 * Gleiche Eingabe ergibt gleiche Bilder, Änderungen an Farben gehören hierher statt in die PNGs.
 */
public class GenerateTextures {
    static final Path GUI = Path.of("src/client/resources/assets/stashbook/textures/gui");
    static final int W = 396, H = 220;
    static final int SHINE = 0x30FFFFFF;

    record Theme(int outline, int leather, int leatherLight, int leatherDark, int brass, int brassLight, int brassDark,
                 int pageEdge, int pageMiddle, int page, int shade, int grain, double grainAlpha,
                 int selection, int selectionBorder, int button, int buttonBorder, int primary, int primaryBorder,
                 int slot, int slotDark, int slotLight, int tab, int tabActive) {}

    static final Map<String, Theme> THEMES = Map.of(
        "light", new Theme(0x2a160c, 0x6d3f22, 0x8a5430, 0x4e2b16, 0xd9a441, 0xf5d483, 0x94691f,
            0xb99f6e, 0xd8c294, 0xf3e6c4, 0x6e4b23, 0x96733c, .13,
            0xe2cb95, 0xa87f42, 0xe2cb95, 0xa87f42, 0xa5452a, 0x6b2c17,
            0xdcc798, 0xa88c58, 0xfff6dc, 0x8a6a3a, 0xb5472f),
        "dark", new Theme(0x0c0806, 0x3b2519, 0x543626, 0x23150d, 0xa07a35, 0xc9a25a, 0x5e4519,
            0x15110f, 0x1d1815, 0x2c2521, 0x000000, 0xffe1b4, .035,
            0x44382f, 0xa98250, 0x40352d, 0x6d5a49, 0x96402a, 0x4d1d10,
            0x211b18, 0x120e0c, 0x4a3e36, 0x4c3a28, 0x96402a));

    public static void main(String[] args) throws IOException {
        bookmarks();
        save(GUI.resolve("sprites/player.png"), player());
        save(Path.of("src/main/resources/assets/stashbook/icon.png"), enlarge(icon(), 16));
        for (var entry : THEMES.entrySet()) {
            String name = entry.getKey();
            Theme t = entry.getValue();
            save(GUI.resolve("book/" + name + ".png"), book(t));

            Path dir = GUI.resolve("sprites/book/" + name);
            save(dir.resolve("tab.png"), tab(t, t.tab));
            save(dir.resolve("tab_active.png"), tab(t, t.tabActive));
            save(dir.resolve("slot.png"), slot(t, t.slot));
            save(dir.resolve("slot_highlighted.png"), slot(t, t.brass));
            stretch(dir, "selection", box(t.selectionBorder, t.selection, 0, 8, 8), 1);
            stretch(dir, "button", box(t.buttonBorder, t.button, SHINE, 8, 17), 2);
            stretch(dir, "button_hovered", box(t.brassDark, mix(t.button, 0xffffff, .22), SHINE, 8, 17), 2);
            stretch(dir, "button_primary", box(t.primaryBorder, t.primary, SHINE, 8, 17), 2);
            stretch(dir, "button_primary_hovered", box(t.primaryBorder, mix(t.primary, 0xffffff, .15), SHINE, 8, 17), 2);
            stretch(dir, "field", field(t), 1);
            stretch(dir, "scroll_track", track(t), 1);
            stretch(dir, "scroll_thumb", thumb(t), 1);
        }
    }

    static void bookmarks() throws IOException {
        Path dir = GUI.resolve("sprites/bookmark");
        int grey = 0x8b8b8b, red = 0xb5472f;
        save(dir.resolve("off.png"), bookmark(0x2b2b2b, grey));
        save(dir.resolve("off_hovered.png"), bookmark(0x2b2b2b, mix(grey, 0xffffff, .25)));
        save(dir.resolve("on.png"), bookmark(0x2a160c, red));
        save(dir.resolve("on_hovered.png"), bookmark(0x2a160c, mix(red, 0xffffff, .2)));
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
        Theme t = THEMES.get("light");
        return draw(32, 32, g -> {
            // Lesezeichen hinter dem Buch
            rect(g, t.outline, 20, 25, 6, 7);
            rect(g, t.tabActive, 21, 25, 4, 6);
            g.setComposite(AlphaComposite.Clear);
            g.fillRect(22, 31, 2, 1);
            rect(g, t.outline, 22, 30, 2, 1);
            // Umriss, Buchblock rechts und unten
            rect(g, t.outline, 3, 1, 25, 27);
            rect(g, t.outline, 2, 2, 28, 26);
            rect(g, t.page, 5, 24, 24, 3);
            rect(g, t.page, 26, 3, 3, 24);
            rect(g, t.pageMiddle, 6, 25, 21, 1);
            rect(g, t.pageMiddle, 27, 4, 1, 22);
            rect(g, t.outline, 3, 24, 23, 1);
            rect(g, t.outline, 26, 2, 1, 23);
            // Einband mit Rücken
            rect(g, t.leather, 3, 2, 23, 22);
            rect(g, t.leatherLight, 3, 2, 23, 1);
            rect(g, t.leatherDark, 3, 23, 23, 1);
            rect(g, t.leatherDark, 3, 2, 3, 25);
            rect(g, t.leather, 4, 3, 1, 23);
            // Deckelfuge und Bretter der Truhe
            rect(g, t.leatherLight, 7, 4, 18, 6);
            rect(g, t.leather, 7, 7, 18, 1);
            rect(g, t.outline, 6, 11, 20, 1);
            rect(g, t.leatherLight, 6, 12, 20, 1);
            rect(g, t.leatherDark, 7, 17, 18, 1);
            // Messingecken
            for (int[] c : new int[][] {{22, 2}, {22, 20}}) {
                rect(g, t.brass, c[0], c[1], 4, 4);
                rect(g, t.brassLight, c[0], c[1], 4, 1);
                rect(g, t.brassDark, c[0], c[1] + 3, 4, 1);
            }
            // Schloss
            rect(g, t.outline, 12, 7, 8, 10);
            rect(g, t.brass, 13, 8, 6, 8);
            rect(g, t.brassLight, 13, 8, 6, 1);
            rect(g, t.brassLight, 13, 8, 1, 7);
            rect(g, t.brassDark, 13, 15, 6, 1);
            rect(g, t.brassDark, 18, 9, 1, 7);
            rect(g, t.outline, 15, 10, 2, 2);
            rect(g, t.outline, 15, 12, 2, 2);
        });
    }

    static BufferedImage enlarge(BufferedImage image, int factor) {
        return draw(image.getWidth() * factor, image.getHeight() * factor,
            g -> g.drawImage(image, 0, 0, image.getWidth() * factor, image.getHeight() * factor, null));
    }

    static BufferedImage book(Theme t) {
        var image = new BufferedImage(512, 256, BufferedImage.TYPE_INT_ARGB);
        var g = image.createGraphics();
        // Ledereinband mit Messingecken
        rect(g, t.outline, 1, 0, W - 2, H);
        rect(g, t.outline, 0, 1, W, H - 2);
        rect(g, t.leather, 1, 1, W - 2, H - 2);
        rect(g, t.leatherLight, 1, 1, W - 2, 1);
        rect(g, t.leatherDark, 1, H - 2, W - 2, 1);
        for (int[] c : new int[][] {{1, 1}, {W - 11, 1}, {1, H - 11}, {W - 11, H - 11}}) {
            rect(g, t.brass, c[0], c[1], 10, 10);
            rect(g, t.brassLight, c[0], c[1], 10, 1);
            rect(g, t.brassDark, c[0], c[1] + 9, 10, 1);
        }
        page(g, t, 6, 191, true);
        page(g, t, 198, 192, false);
        rect(g, t.leatherDark, 197, 6, 1, H - 13);
        g.dispose();
        return image;
    }

    static void page(Graphics2D g, Theme t, int x, int w, boolean left) {
        rect(g, t.pageEdge, x, 6, w, H - 11);
        rect(g, t.pageMiddle, x, 6, w, H - 13);
        rect(g, t.page, x + 1, 6, w - 2, H - 15);
        // Schatten zum Falz hin
        for (int i = 0; i < 10; i++) {
            blend(g, t.shade, .26 * (1 - i / 10.0), left ? x + w - 1 - i : x + i, 6, 1, H - 13);
        }
        // Papierkörnung mit festem Startwert
        long s = left ? 7 : 19;
        for (int i = 0; i < 150; i++) {
            s = (s * 16807) % 2147483647L;
            int px = (int) (x + 3 + s % (w - 8));
            s = (s * 16807) % 2147483647L;
            blend(g, t.grain, t.grainAlpha, px, (int) (9 + s % (H - 22)), (int) (1 + s % 3), 1);
        }
    }

    static BufferedImage tab(Theme t, int color) {
        return draw(27, 28, g -> {
            rect(g, t.outline, 0, 0, 27, 28);
            rect(g, color, 1, 1, 26, 26);
            shine(g, 1, 1, 26);
        });
    }

    /** Hängt rechts am Behälter, dessen Rand die linke Kante bildet. */
    static BufferedImage bookmark(int outline, int color) {
        return draw(25, 28, g -> {
            rect(g, outline, 0, 0, 25, 28);
            rect(g, color, 0, 1, 24, 26);
            shine(g, 0, 1, 24);
        });
    }

    static BufferedImage slot(Theme t, int inner) {
        return draw(18, 18, g -> {
            rect(g, t.slotDark, 0, 0, 18, 18);
            rect(g, t.slotLight, 1, 1, 17, 17);
            rect(g, inner, 1, 1, 16, 16);
        });
    }

    static BufferedImage box(int border, int inner, int shine, int w, int h) {
        return draw(w, h, g -> {
            rect(g, border, 0, 0, w, h);
            rect(g, inner, 1, 1, w - 2, h - 2);
            if (shine != 0) shine(g, 1, 1, w - 2);
        });
    }

    static BufferedImage field(Theme t) {
        return draw(8, 8, g -> rect(g, t.selectionBorder, 0, 7, 8, 1));
    }

    static BufferedImage track(Theme t) {
        return draw(5, 8, g -> {
            rect(g, t.slot, 0, 0, 5, 8);
            rect(g, t.slotDark, 0, 0, 1, 8);
        });
    }

    static BufferedImage thumb(Theme t) {
        return draw(5, 8, g -> {
            rect(g, t.buttonBorder, 0, 0, 5, 8);
            rect(g, t.brass, 1, 0, 3, 7);
            rect(g, t.brassLight, 1, 0, 3, 1);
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

    static void stretch(Path dir, String name, BufferedImage image, int border) throws IOException {
        save(dir.resolve(name + ".png"), image);
        Files.writeString(dir.resolve(name + ".png.mcmeta"), """
            {
              "gui": {
                "scaling": {
                  "type": "nine_slice",
                  "stretch_inner": true,
                  "width": %d,
                  "height": %d,
                  "border": %d
                }
              }
            }
            """.formatted(image.getWidth(), image.getHeight(), border));
    }

    static void save(Path file, BufferedImage image) throws IOException {
        Files.createDirectories(file.getParent());
        ImageIO.write(image, "png", file.toFile());
    }
}
