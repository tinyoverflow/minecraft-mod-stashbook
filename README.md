<img src="https://raw.githubusercontent.com/tinyoverflow/minecraft-mod-stashbook/main/gallery/title.png" alt="Stashbook" width="100%">

**Which chest did I put that in?** Stashbook remembers what is inside your storage containers and lets you search all of them from anywhere, in a book that looks like it belongs in Minecraft.

[![Stashbook: watch the tutorial on YouTube](https://raw.githubusercontent.com/tinyoverflow/minecraft-mod-stashbook/main/gallery/video.jpg)](https://youtu.be/jRiExqsdFfE)

It runs entirely on your client. The server needs nothing installed, so it works in singleplayer, on vanilla servers and on large networks alike.

## How it works

1. Open a chest and click the **bookmark** to its left. Stashbook now remembers this container.
2. Press **B** to open the book.
3. Type what you are looking for. The left page lists the matching items, the right page the containers they are in, nearest first.
4. Double-click a container to highlight it in the world, even through walls. The highlight disappears once you open it.

Need several containers? Click the small **flag** at the right edge of each one, the book stays open. Press **U** to clear all highlights.

![A highlighted chest, visible through a wall](https://raw.githubusercontent.com/tinyoverflow/minecraft-mod-stashbook/main/gallery/highlight.jpg)

Prefer not to click bookmarks? Turn on **automatic tracking** in the settings and every container you open is remembered.

## Putting things away

Press **N** and hold an item. Stashbook highlights where it belongs, and the highlight follows as you switch items. Press **N** again to turn it off. It also works for an item you point at in your inventory.

There are three views, which you can switch in the settings. Two of them are about the item in your hand:

| Best container | All containers |
| --- | --- |
| ![One chest highlighted in blue while holding a block of quartz](https://raw.githubusercontent.com/tinyoverflow/minecraft-mod-stashbook/main/gallery/sorting-best.jpg) | ![Seven containers highlighted from red to blue while holding a block of quartz](https://raw.githubusercontent.com/tinyoverflow/minecraft-mod-stashbook/main/gallery/sorting-all.jpg) |
| The nearest container that already stores a good amount of the item, in **blue**. | Every container that holds the item, from **blue** (most) to **red** (little). |

The third view, **whole inventory**, is for coming home with full pockets. It highlights every container that something in your inventory belongs to. Open one of them, and the slots that belong in there are marked:

| In the world | In the open container |
| --- | --- |
| ![Four labelled barrels highlighted in blue, one for each kind of item in the hotbar that belongs there](https://raw.githubusercontent.com/tinyoverflow/minecraft-mod-stashbook/main/gallery/sorting-inventory.jpg) | ![An open chest, and the slots of the inventory that belong in it marked in blue](https://raw.githubusercontent.com/tinyoverflow/minecraft-mod-stashbook/main/gallery/sorting-slots.jpg) |
| Coal, iron, redstone and oak logs each have their barrel. | **Blue background:** this item belongs in here. **Blue frame only:** a shulker box or bundle with something inside that belongs in here. |

### Labels

Took all the planks out of your plank chest? Put a **label** on it, and Stashbook still knows what belongs there. Open the container, click the name tag next to it, then click an item in the container or in your inventory. A small menu opens, and you choose how exact the label is: only this item, its kind (**all chests**, **all wooden stairs**), its material (**everything made of copper**) or where it is from.

| Choose how exact | See what belongs there |
| --- | --- |
| ![A menu next to a chest in the inventory: only this item, chests or containers, each with examples](https://raw.githubusercontent.com/tinyoverflow/minecraft-mod-stashbook/main/gallery/labels-menu.jpg) | ![A note next to an open chest lists dirt, sand and gravel, with flint and clay balls crossed out](https://raw.githubusercontent.com/tinyoverflow/minecraft-mod-stashbook/main/gallery/labels-note.jpg) |
| Every line shows examples of what it includes. | Click an item to cross it out. Here, flint and clay balls do not belong in the chest. |

- A label counts even if the container is empty, and for items you have never stored before.
- The most exact label wins. Without a label, or when the labelled container is full, the contents decide as before.
- Labelled containers get small bookmarks on the right. Point at one to pull out a note that lists everything that belongs in there. Click an item on it to exclude it, and click it again to include it. The cross removes the whole label.

### Distance

Full containers are skipped in all views. Containers count up to 64 blocks away, and you can change that distance in the settings.

## Features

- **Search everything:** chests, large chests, barrels, placed shulker boxes and ender chests. Items packed inside shulker boxes and bundles are found too. Sort the results by amount, name or distance.
- **Sorting help:** shows you where the item in your hand, or everything in your inventory, belongs.
- **Labels:** decide what belongs in a container, from a single item to groups such as all wooden stairs.
- **Browse by category:** your items sorted into the groups of the creative inventory.
- **All your containers:** see every container with its name, contents and distance.
- **Statistics:** what you have the most and the least of, how many slots are used, and more.
- **Highlighting:** the outline fits the actual container and also works with Iris shaders.
- **Several worlds per server:** Stashbook tells the worlds of a server network apart as far as the client can see a difference. You can give each one its own name.
- **Cleans up after itself:** containers you break, or that turn out to be gone, are removed from the book.
- **Three looks:** light book, dark book, or the textures of your resource pack.
- **Languages:** English and German.

| Categories | Containers |
| --- | --- |
| ![Items grouped by category](https://raw.githubusercontent.com/tinyoverflow/minecraft-mod-stashbook/main/gallery/categories.png) | ![List of containers with the contents of a chest](https://raw.githubusercontent.com/tinyoverflow/minecraft-mod-stashbook/main/gallery/containers.png) |
| **Statistics** | **Dark design** |
| ![Statistics about the stored items](https://raw.githubusercontent.com/tinyoverflow/minecraft-mod-stashbook/main/gallery/statistics.png) | ![The book in its dark design](https://raw.githubusercontent.com/tinyoverflow/minecraft-mod-stashbook/main/gallery/dark.png) |

## Good to know

- Minecraft only tells your client what is in a container **while you have it open**. If other players or hoppers change it, the book shows the new contents the next time you look inside.
- Removing an entry from the book never touches the container in the world.

## Settings

All settings are in the book, behind the last tab. There you also choose between the light book, the dark book and the look of your resource pack, and you can hide tabs or change their order. All keys can be changed in Minecraft's own controls menu.

## Requirements

- Minecraft 26.3 with [Fabric Loader](https://fabricmc.net/use/)
- [Fabric API](https://modrinth.com/mod/fabric-api)
- [Fabric Language Kotlin](https://modrinth.com/mod/fabric-language-kotlin)

Stashbook is built with [Bookbinder](https://github.com/tinyoverflow/minecraft-mod-bookbinder), which is already included.

A small note tells you when a container was added or removed and when sorting is on or off. You can turn off either one under "Toasts".

## For developers

Other mods can ask for the stored amounts, show the list of containers in their own book and highlight containers with `me.tinyoverflow.stashbook.api.Stashbook`. `./gradlew publishToMavenLocal` makes it available to your build.

## Your data

Everything stays on your computer. Stashbook sends nothing to anyone. Your containers are saved in the `stashbook` folder of your game directory and can be deleted from within the book.

## License

Copyright © 2026 tinyoverflow. Stashbook is open source under the [GNU Lesser General Public License, version 3](https://github.com/tinyoverflow/minecraft-mod-stashbook/blob/main/COPYING.LESSER). You may use it, share it, change it and put it in modpacks. If you pass on a changed version, its source code must be available under the same license.

<!-- modrinth:end -->

## Building

You need JDK 25.

```sh
tools/bookbinder.sh             # once per version of Bookbinder
./gradlew build                 # jar in build/libs
./gradlew runClientGameTest     # tests in a real client, needs a display
```
