package me.tinyoverflow.stashbook.film;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.GpuTexture;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.UncheckedIOException;
import java.nio.channels.Channels;
import java.nio.channels.WritableByteChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import me.tinyoverflow.bookbinder.api.Skins;
import me.tinyoverflow.stashbook.film.mixin.MouseHandlerInvoker;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

/**
 * Records the game as a video. While it runs, the clock of the game only moves by one picture at a time,
 * so the video is smooth no matter how long a picture takes.
 */
public final class Film {
    private static final int RATE = Integer.getInteger("film.rate", 60);
    /** For small screens: hard cuts, a big title, and captions that are added later. */
    public static final boolean SHORT = System.getenv("SHORT") != null;
    private static final String[] ARROW = {
        "X", "XX", "XoX", "XooX", "XoooX", "XooooX", "XoooooX", "XooooooX", "XoooooooX", "XooooXXXXX", "XooXooX", "XoX XooX", "XX  XooX", "X    XooX", "     XooX", "      XX"
    };

    /** Something that moves for some time. Gets the progress from 0 to 1. */
    private record Motion(long from, long length, Consumer<Double> step) {}

    private static Thread renderThread;
    private static boolean running;
    private static long frame;
    private static long start;
    private static long offset;
    private static Motion motion;
    private static final int CAPTION = 104, MARGIN = 12;
    private static String caption;
    private static final Map<String, Double> LENGTHS = lengths();
    private long spoken;
    private double length;
    private static String key;
    private static long captionSince;
    private static Process encoder;
    private static WritableByteChannel output;
    private static long startedAt;
    private static PrintWriter sounds;
    /** Where the mouse is in each picture, so a short one can show that part of the book larger. */
    private static PrintWriter views;
    private static final Identifier TITLE = Identifier.fromNamespaceAndPath("stashbook-gametest", "textures/title.png");
    private static boolean title;
    private static long titleSince = Long.MIN_VALUE / 2;
    /** How dark the picture is, for the change to another scene. */
    private static double dark;

    /** Fades out what is left of a way, with the speed it has at the beginning. So a new way never starts with a jolt. */
    private record Glide(double left, double speed, long from, double seconds) {
        double at() {
            double t = Math.clamp((frame - from) / (double) RATE / seconds, 0, 1), v = speed * seconds;
            return left + v * t + t * t * t * (-10 * left - 6 * v + t * (15 * left + 8 * v + t * (-6 * left - 3 * v)));
        }

        boolean isOver() { return frame - from >= seconds * RATE; }
    }

    /** Where the player looks. */
    private static Supplier<Vec3> gaze;
    private static Entity eye;
    private static Glide turnYaw, turnPitch;
    private static double yaw, pitch, yawSpeed, pitchSpeed, softYaw, softPitch;
    /** Where the free camera flies to. */
    private static Vec3 flight;
    private static Vec3 flightSpeed = Vec3.ZERO;
    private static Glide[] flights;

    private final ClientGameTestContext context;
    private final Random random = new Random(4);
    private Vec3 goal;
    private double pace = .075;
    private double speed;
    private final Set<Function<Options, KeyMapping>> held = new HashSet<>();

    public Film(ClientGameTestContext context) {
        this.context = context;
    }

    public static long now() {
        if (Thread.currentThread() != renderThread) return System.nanoTime();
        return running ? start + frame * 1_000_000_000L / RATE : System.nanoTime() + offset;
    }

    public static boolean isRunning() { return running; }

    // What the test calls

    public void start(Path file) {
        context.runOnClient(client -> {
            if (renderThread == null) {
                renderThread = Thread.currentThread();
                Util.setTimeSource(Film::now);
            }
            client.options.framerateLimit().set(260);
            // The speed of walking changes, but the view should not
            client.options.fovEffectScale().set(0.0);
            var target = client.gameRenderer.mainRenderTarget();
            try {
                sounds = new PrintWriter(Files.newBufferedWriter(Path.of(file + ".tsv")), true);
                if (SHORT) views = new PrintWriter(Files.newBufferedWriter(Path.of(file + ".view")), true);
                encoder = new ProcessBuilder("ffmpeg", "-y", "-loglevel", "error", "-f", "rawvideo", "-pixel_format", "rgba", "-video_size", target.width + "x" + target.height,
                    "-framerate", "" + RATE, "-i", "-", "-vf", "vflip,scale=out_color_matrix=bt709", "-c:v", "libx264", "-preset", "medium", "-crf", "16", "-pix_fmt", "yuv420p",
                    "-colorspace", "bt709", "-color_primaries", "bt709", "-color_trc", "bt709", "-movflags", "+faststart", file.toString())
                    .redirectError(ProcessBuilder.Redirect.INHERIT).redirectOutput(ProcessBuilder.Redirect.INHERIT).start();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            output = Channels.newChannel(encoder.getOutputStream());
            start = now();
            frame = 0;
            startedAt = System.nanoTime();
            // The first scene fades in as well
            dark = SHORT ? 0 : 1;
            running = true;
        });
    }

    public void stop() {
        context.runOnClient(client -> {
            offset = now() - System.nanoTime();
            running = false;
            caption = null;
            System.out.printf("FILM %d pictures, %.2f s each%n", frame, (System.nanoTime() - startedAt) / 1e9 / frame);
        });
        // The last pictures are still on their way from the graphics card.
        context.waitTicks(20);
        context.runOnClient(client -> {
            try {
                sounds.close();
                output.close();
                if (encoder.waitFor() != 0) throw new AssertionError("ffmpeg failed");
            } catch (IOException | InterruptedException e) {
                throw new AssertionError(e);
            }
        });
    }

    /** Ends the recording after an error, so that the game can close. */
    public static void abort() {
        running = false;
        if (encoder == null) return;
        try {
            // Without the last pictures, but one can see what went wrong
            Thread.sleep(500);
            output.close();
            encoder.waitFor();
        } catch (IOException | InterruptedException e) {
            encoder.destroyForcibly();
        }
    }

    /** Nobody sees what happens in between. */
    public void cut(Runnable change) {
        if (!SHORT) move(.8, at -> dark = ease(at));
        stay();
        if (SHORT) context.runOnClient(client -> views.println("cut"));
        context.runOnClient(client -> {
            offset = now() - System.nanoTime();
            running = false;
            caption = null;
            flight = null;
            gaze = null;
            eye = null;
        });
        change.run();
        context.runOnClient(client -> {
            start = now() - frame * 1_000_000_000L / RATE;
            running = true;
        });
    }

    /** After a cut, when the player already moves again. */
    public void fadeIn() { fadeIn(.9); }

    public void fadeIn(double seconds) {
        if (SHORT) return;
        move(seconds, at -> dark = 1 - ease(at));
    }

    /** Shows or hides the name of the mod in the middle of the picture. */
    public void title(boolean shown) {
        context.runOnClient(client -> {
            title = shown;
            titleSince = now();
        });
    }

    public void fadeOut(double seconds) {
        move(seconds, at -> dark = at);
    }

    public void type(String text) {
        for (char letter : text.toCharArray()) {
            context.getInput().typeChar(letter);
            ticks(letter == ' ' ? 3 : 2 + random.nextInt(2));
        }
    }

    public void hold(double seconds) {
        ticks((int) Math.round(seconds * 20));
    }

    private void ticks(int count) {
        for (int i = 0; i < count; i++) tick();
    }

    private void tick() {
        steer();
        context.waitTick();
    }

    public void until(Predicate<Minecraft> done, int ticks) {
        for (int i = 0; !context.<Boolean, RuntimeException>computeOnClient(done::test); i++) {
            if (i >= ticks) throw new AssertionError("This did not happen in the film");
            tick();
        }
    }

    // Walking

    /** Starts to walk there, while the player can look somewhere else and work. */
    public void walk(double x, double z) {
        walk(x, z, .075);
    }

    /** @param pace .1 is the usual one */
    public void walk(double x, double z, double pace) {
        goal = new Vec3(x, 0, z);
        this.pace = pace;
    }

    public void arrive() {
        for (int i = 0; goal != null; i++) {
            if (i >= 200) throw new AssertionError("The player does not get to " + goal);
            tick();
        }
    }

    public void stay() {
        goal = null;
        speed = 0;
        for (var key : Set.copyOf(held)) hold(key, false);
    }

    /** Holds the keys that lead to the goal, whatever the direction of the view is. */
    private void steer() {
        if (goal == null) return;
        double[] way = context.computeOnClient(client -> {
            var player = client.player;
            // It slides a bit after the keys are released.
            double x = goal.x - player.getX() - 1.2 * player.getDeltaMovement().x;
            double z = goal.z - player.getZ() - 1.2 * player.getDeltaMovement().z;
            double turn = Math.toRadians(player.getYRot());
            return new double[] {-x * Math.sin(turn) + z * Math.cos(turn), x * Math.cos(turn) + z * Math.sin(turn)};
        });
        double length = Math.hypot(way[0], way[1]);
        if (length < .12) {
            stay();
            return;
        }
        // Starts and stops gently
        speed = Math.min(pace * Math.min(1, .3 + length / 1.1), speed + .012);
        context.runOnClient(client -> client.player.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(speed));
        double forward = way[0] / length, left = way[1] / length;
        hold(FORWARD, forward > .39);
        hold(BACK, forward < -.39);
        hold(LEFT, left > .39);
        hold(RIGHT, left < -.39);
    }

    private static final Function<Options, KeyMapping> FORWARD = options -> options.keyUp, BACK = options -> options.keyDown,
        LEFT = options -> options.keyLeft, RIGHT = options -> options.keyRight;

    private void hold(Function<Options, KeyMapping> key, boolean down) {
        if (down && held.add(key)) context.getInput().holdKey(key);
        else if (!down && held.remove(key)) context.getInput().releaseKey(key);
    }

    // Looking

    /** Starts to look there, and stays there while the player walks. Long ways take longer. */
    public void look(Vec3 at) { look(() -> at); }

    /** At something that can move. */
    public void look(Supplier<Vec3> at) {
        double way = context.computeOnClient(client -> {
            adopt(client);
            double[] to = angles(at.get());
            return Math.hypot(to[0] - yaw, to[1] - pitch);
        });
        look(at, Math.clamp(.6 + way * .02, .7, 2.2));
    }

    public void look(Vec3 at, double seconds) { look(() -> at, seconds); }

    public void look(Supplier<Vec3> at, double seconds) {
        context.runOnClient(client -> {
            adopt(client);
            gaze = at;
            double[] to = angles(at.get());
            turnYaw = new Glide(yaw - to[0], yawSpeed, frame, seconds);
            turnPitch = new Glide(pitch - to[1], pitchSpeed, frame, seconds);
        });
    }

    /** The same for somebody who knows what to do. */
    public void aimFast(Vec3 at) {
        double way = context.computeOnClient(client -> {
            adopt(client);
            double[] to = angles(at);
            return Math.hypot(to[0] - yaw, to[1] - pitch);
        });
        look(at, Math.clamp(.25 + way * .01, .3, .8));
        settle();
    }

    /** Until the view rests at its target. */
    public void aim(Vec3 at) {
        look(at);
        settle();
    }

    public void settle() {
        until(client -> {
            double[] to = angles(gaze.get());
            return turnYaw.isOver() && Math.hypot(to[0] - softYaw, to[1] - softPitch) < .7;
        }, 120);
    }

    /** The free camera starts to fly there. */
    public void fly(Vec3 to, double seconds) {
        context.runOnClient(client -> {
            Vec3 left = client.getCameraEntity().position().subtract(to);
            flight = to;
            flights = new Glide[] {new Glide(left.x, flightSpeed.x, frame, seconds), new Glide(left.y, flightSpeed.y, frame, seconds), new Glide(left.z, flightSpeed.z, frame, seconds)};
        });
    }

    public void land() {
        context.runOnClient(client -> {
            flight = null;
            flightSpeed = Vec3.ZERO;
        });
    }

    private static void adopt(Minecraft client) {
        var entity = client.getCameraEntity();
        if (entity == eye) return;
        eye = entity;
        yaw = softYaw = entity.getYRot();
        pitch = softPitch = entity.getXRot();
        yawSpeed = pitchSpeed = 0;
        turnYaw = turnPitch = null;
    }

    private static double[] angles(Vec3 at) {
        Vec3 way = at.subtract(Minecraft.getInstance().gameRenderer.mainCamera().position());
        double to = Math.toDegrees(Math.atan2(-way.x, way.z));
        return new double[] {yaw + Mth.wrapDegrees(to - yaw), -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance()))};
    }

    /** One picture further. */
    private static void turn() {
        var client = Minecraft.getInstance();
        if (gaze == null || client.player == null) return;
        if (client.gui.screen() != null) {
            // Goes on from rest afterwards, instead of catching up all at once
            yawSpeed = pitchSpeed = 0;
            if (turnYaw != null) {
                double[] to = angles(gaze.get());
                turnYaw = new Glide(yaw - to[0], 0, frame, turnYaw.seconds);
                turnPitch = new Glide(pitch - to[1], 0, frame, turnPitch.seconds);
            }
            return;
        }
        adopt(client);
        if (flight != null && eye != client.player) {
            Vec3 next = flight.add(flights[0].at(), flights[1].at(), flights[2].at());
            flightSpeed = next.subtract(eye.position()).scale(RATE);
            eye.setPos(next);
        }
        double[] to = angles(gaze.get());
        if (turnYaw == null) {
            // Back from the free camera
            turnYaw = new Glide(yaw - to[0], 0, frame, 1.5);
            turnPitch = new Glide(pitch - to[1], 0, frame, 1.5);
        }
        double nextYaw = to[0] + turnYaw.at(), nextPitch = to[1] + turnPitch.at();
        yawSpeed = (nextYaw - yaw) * RATE;
        pitchSpeed = (nextPitch - pitch) * RATE;
        yaw = nextYaw;
        pitch = nextPitch;
        // The player only moves with the ticks, this hides it
        double soft = 1 - Math.exp(-1.0 / RATE / .09);
        softYaw += (yaw - softYaw) * soft;
        softPitch += (pitch - softPitch) * soft;
        eye.setYRot((float) softYaw);
        eye.setXRot((float) Math.clamp(softPitch, -90, 90));
        if (eye == client.player) {
            eye.yRotO = eye.getYRot();
            eye.xRotO = eye.getXRot();
        } else eye.setOldPosAndRot();
    }

    /** With a key in front of the text, or null. */
    public void say(String key, String text) {
        context.runOnClient(client -> {
            Film.key = key;
            caption = text;
            captionSince = now();
        });
    }

    // The voice

    /** The next part of the voice over, as soon as the one before is over. */
    public void voice(String part) {
        cue(Double.MAX_VALUE);
        spoken = context.computeOnClient(client -> {
            sounds.println((double) frame / RATE + "\tvoice:" + part + "\t1\t1\t0");
            return frame;
        });
        length = LENGTHS.getOrDefault(part, 0.0);
    }

    /** Until the voice has come to this second of its part, or to the end of it. */
    public void cue(double second) {
        long end = spoken + Math.round(Math.min(second, length) * RATE);
        until(client -> frame >= end, 1200);
    }

    /** Until the part is over, and some time to breathe. */
    public void pause(double seconds) {
        cue(Double.MAX_VALUE);
        hold(seconds);
    }

    private static Map<String, Double> lengths() {
        String file = System.getenv("VIDEO_VOICE");
        if (file == null) return Map.of();
        try (var lines = Files.lines(Path.of(file))) {
            return lines.map(line -> line.split("\t")).collect(Collectors.toMap(it -> it[0], it -> Double.parseDouble(it[1])));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private void move(double seconds, Consumer<Double> step) {
        context.runOnClient(client -> motion = new Motion(now(), (long) (seconds * 1e9), step));
        until(client -> motion == null, 400);
    }

    /** In pixels of the window. The way is slightly bent, and long ways take longer. */
    public void point(double x, double y) {
        double[] from = context.computeOnClient(client -> new double[] {client.mouseHandler.xpos(), client.mouseHandler.ypos(), client.getWindow().getGuiScale()});
        double wayX = x - from[0], wayY = y - from[1];
        double length = Math.hypot(wayX, wayY) / from[2];
        double bend = (random.nextBoolean() ? 1 : -1) * .05;
        move(Math.clamp(.45 + length / 400, .5, 1.1), at -> {
            double along = ease(at), side = bend * Math.sin(Math.PI * along);
            moveMouse(from[0] + wayX * along - wayY * side, from[1] + wayY * along + wayX * side);
        });
    }

    private static double ease(double t) { return t * t * t * (t * (6 * t - 15) + 10); }

    private static void moveMouse(double x, double y) {
        var client = Minecraft.getInstance();
        ((MouseHandlerInvoker) client.mouseHandler).film$onMove(client.getWindow().handle(), x, y, x - client.mouseHandler.xpos(), y - client.mouseHandler.ypos());
    }

    public void click() {
        ticks(4);
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        ticks(6);
    }

    // What the game calls

    /** Writes down what sounds when, because the game plays it at the wrong speed. */
    public static void hear(SoundInstance sound) {
        if (!running || Thread.currentThread() != renderThread || sound.getSource() == SoundSource.MUSIC || sound.isLooping()) return;
        var client = Minecraft.getInstance();
        if (sound.getOrResolve(client.getSoundManager()) == null) return;
        double volume = Math.clamp(sound.getVolume(), 0, 1);
        double side = 0;
        if (!sound.isRelative() && sound.getAttenuation() == SoundInstance.Attenuation.LINEAR) {
            var ear = client.gameRenderer.mainCamera();
            Vec3 way = new Vec3(sound.getX(), sound.getY(), sound.getZ()).subtract(ear.position());
            volume *= Math.max(0, 1 - way.length() / sound.getSound().getAttenuationDistance(sound.getVolume()));
            double yaw = Math.toRadians(ear.yRot());
            if (way.length() > .5) side = way.normalize().dot(new Vec3(-Math.cos(yaw), 0, -Math.sin(yaw)));
        }
        if (volume > 0) sounds.println(String.join("\t", "" + frame / (double) RATE, sound.getSound().getPath().toString(), "" + volume, "" + Math.clamp(sound.getPitch(), .5, 2), "" + side));
    }

    /** Before each picture. */
    public static void before() {
        if (!running) return;
        frame++;
        if (SHORT) {
            var client = Minecraft.getInstance();
            var window = client.getWindow();
            var screen = client.gui.screen();
            // How much larger it may be, so that a page or a chest fills the picture
            double zoom = screen == null ? 0 : window.getGuiScaledWidth() / (screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> ? -225.0 : 288);
            views.println(zoom + "\t" + client.mouseHandler.xpos() / window.getScreenWidth() + "\t" + client.mouseHandler.ypos() / window.getScreenHeight());
        }
        turn();
        var current = motion;
        if (current == null) return;
        double at = Math.clamp((now() - current.from) / (double) current.length, 0, 1);
        current.step.accept(at);
        if (at >= 1) motion = null;
    }

    /** After each picture. */
    public static void after() {
        if (!running) return;
        GpuTexture texture = Minecraft.getInstance().gameRenderer.mainRenderTarget().getColorTexture();
        long size = (long) texture.getWidth(0) * texture.getHeight(0) * texture.getFormat().blockSize();
        GpuBuffer buffer = RenderSystem.getDevice().createBuffer(() -> "Film", 9, size);
        RenderSystem.getDevice().createCommandEncoder().copyTextureToBuffer(texture, buffer, 0L, () -> {
            try (GpuBufferSlice.MappedView read = buffer.map(true, false)) {
                var data = read.data();
                while (data.hasRemaining()) output.write(data);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            buffer.close();
        }, 0);
    }

    /** Above everything else: what is explained, and the mouse, which is not part of the picture otherwise. */
    public static void draw(GuiGraphicsExtractor g) {
        if (!running) return;
        var client = Minecraft.getInstance();
        g.nextStratum();
        if (caption != null && !SHORT) drawCaption(g, client);
        if (client.gui.screen() != null) drawMouse(g, client);
        drawTitle(g);
        if (dark > 0) g.fill(0, 0, g.guiWidth(), g.guiHeight(), (int) Math.round(dark * 255) << 24);
    }

    private static void drawTitle(GuiGraphicsExtractor g) {
        double at = ease(Math.clamp((now() - titleSince) / 8e8, 0, 1)), shown = title ? at : 1 - at;
        if (shown <= 0) return;
        // The icon and the letters fill the picture from 150 to 690
        float scale = (float) (g.guiWidth() * (SHORT ? .8 : .46) / 1800);
        g.pose().pushMatrix();
        g.pose().translate(g.guiWidth() / 2f, (float) (g.guiHeight() * (SHORT ? .3 : .42) + (title ? 8 * (1 - at) : 0)));
        g.pose().scale(scale);
        g.blit(RenderPipelines.GUI_TEXTURED, TITLE, -900, -420, 0, 0, 1800, 757, 1800, 757, (int) Math.round(shown * 255) << 24 | 0xffffff);
        g.pose().popMatrix();
    }

    private static void drawMouse(GuiGraphicsExtractor g, Minecraft client) {
        double scale = client.getWindow().getGuiScale();
        g.pose().pushMatrix();
        g.pose().translate((float) (client.mouseHandler.xpos() / scale), (float) (client.mouseHandler.ypos() / scale));
        g.pose().scale((float) (Math.max(1, Math.round(scale / 2)) / scale));
        for (int y = 0; y < ARROW.length; y++) for (int x = 0; x < ARROW[y].length(); x++) {
            char pixel = ARROW[y].charAt(x);
            if (pixel != ' ') g.fill(x, y, x + 1, y + 1, pixel == 'X' ? 0xff000000 : 0xffffffff);
        }
        g.pose().popMatrix();
    }

    /** At the bottom left, next to the book and away from the edges of the picture. */
    private static void drawCaption(GuiGraphicsExtractor g, Minecraft client) {
        var skin = Skins.active();
        var colors = skin.getPage();
        var font = client.font;
        int cap = key == null ? 0 : font.width(key) + 14;
        var lines = font.split(Component.literal(caption), CAPTION - cap);
        int width = lines.stream().mapToInt(font::width).max().orElse(0) + cap + 20, height = lines.size() * 11 + 9;
        double in = Math.clamp((now() - captionSince) / 4e8, 0, 1);
        double scale = client.getWindow().getGuiScale();
        g.pose().pushMatrix();
        g.pose().translate((float) (Math.round((MARGIN - (width + MARGIN + 6) * Math.pow(1 - in, 3)) * scale) / scale), g.guiHeight() - MARGIN - height);
        skin.note(g, 0, 0, width, height, 1);
        if (key != null) {
            int y = height / 2 - 7;
            g.fill(10, y, cap + 4, y + 14, 0xff5a4a3a);
            g.fill(11, y + 1, cap + 3, y + 11, 0xfffbf4e2);
            g.text(font, key, 14, y + 2, 0xff3f3023, false);
        }
        for (int i = 0; i < lines.size(); i++) g.text(font, lines.get(i), 10 + cap, 5 + i * 11 + 1, colors.heading(), colors.shadow());
        g.pose().popMatrix();
    }
}
