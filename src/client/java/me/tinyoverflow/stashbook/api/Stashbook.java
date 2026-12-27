package me.tinyoverflow.stashbook.api;

import java.util.Map;
import java.util.function.Supplier;
import me.tinyoverflow.bookbinder.api.widget.BookWidget;
import me.tinyoverflow.stashbook.client.Marker;
import me.tinyoverflow.stashbook.client.Session;
import me.tinyoverflow.stashbook.client.StockAccess;
import me.tinyoverflow.stashbook.client.book.FoundList;
import net.minecraft.world.item.Item;

/**
 * What other mods can ask Stashbook. Only use it on the render thread, and only after checking that the mod {@code stashbook} is loaded.
 * Everything is about the server or world the player is in right now, and as old as the last look into each container.
 */
public final class Stashbook {
    private Stashbook() {}

    /** Whether the player is in a world. Otherwise everything here is empty. */
    public static boolean isReady() {
        return Session.INSTANCE.getStash() != null;
    }

    /** Another number than before means that something about the stored items has changed. */
    public static int getChanges() {
        return Session.INSTANCE.getChanges();
    }

    /** How many of each item are stored in all worlds of the server, including those in shulker boxes and bundles. */
    public static Map<Item, Long> getCounts() {
        return Map.copyOf(StockAccess.INSTANCE.counts());
    }

    public static long getCount(Item item) {
        return StockAccess.INSTANCE.counts().getOrDefault(item, 0L);
    }

    /**
     * A list for a book page with all containers that have an item, the nearest one first. A click highlights the container in the world.
     *
     * @param item asked all the time. Null for an empty list
     */
    public static BookWidget createContainerList(Supplier<Item> item) {
        return new FoundList(item::get);
    }

    /** @param containers how many are highlighted for it
     *  @param missing what is not stored in this world */
    public record Fetched(int containers, Map<Item, Long> missing) {}

    /** Highlights the nearest containers in this world that have enough of these items together. Other highlights stay. */
    public static Fetched fetch(Map<Item, Long> wanted) {
        var found = StockAccess.INSTANCE.fetch(wanted);
        return new Fetched(found.getFirst(), Map.copyOf(found.getSecond()));
    }

    /** How many containers are highlighted. */
    public static int getHighlighted() {
        return Marker.INSTANCE.getMarked().size();
    }

    public static void clearHighlights() {
        Marker.INSTANCE.clear();
    }
}
