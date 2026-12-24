<img src="https://raw.githubusercontent.com/tinyoverflow/minecraft-mod-stashbook/main/gallery/title.png" alt="Stashbook" width="100%">

**Which chest did I put that in?** Stashbook remembers what is inside your storage containers and lets you search all of them from anywhere, in a book that looks like it belongs in Minecraft.

It runs entirely on your client. The server needs nothing installed, so it works in singleplayer, on vanilla servers and on large networks alike.

## How it works

1. Open a chest and click the **bookmark** to its right. Stashbook now remembers this container.
2. Press **B** to open the book.
3. Type what you are looking for. The left page lists the matching items, the right page the containers they are in, nearest first.
4. Double-click a container to highlight it in the world, even through walls. The highlight disappears once you open it.

Prefer not to click bookmarks? Turn on **automatic tracking** in the settings and every container you open is remembered.

## Features

- **Search everything:** chests, large chests, barrels, placed shulker boxes and ender chests. Items packed inside shulker boxes and bundles are found too.
- **Browse by category:** your items sorted into the groups of the creative inventory.
- **All your containers:** see every container with its name, contents and distance.
- **Statistics:** what you have the most and the least of, how many slots are used, and more.
- **Highlighting:** the outline fits the actual container and also works with Iris shaders.
- **Several worlds per server:** Stashbook tells the worlds of a server network apart as far as the client can see a difference. You can give each one its own name.
- **Cleans up after itself:** containers you break, or that turn out to be gone, are removed from the book.
- **Three looks:** light book, dark book, or the textures of your resource pack.
- **Languages:** English and German.

## Good to know

- Minecraft only tells your client what is in a container **while you have it open**. If other players or hoppers change it, the book shows the new contents the next time you look inside.
- Removing an entry from the book never touches the container in the world.

## Requirements

- Minecraft 26.3 with [Fabric Loader](https://fabricmc.net/use/)
- [Fabric API](https://modrinth.com/mod/fabric-api)
- [Fabric Language Kotlin](https://modrinth.com/mod/fabric-language-kotlin)

The key can be changed in Minecraft's own controls menu. All other settings are on the last tab of the book.

## Your data

Everything stays on your computer. Stashbook sends nothing to anyone. Your containers are saved in the `stashbook` folder of your game directory and can be deleted from within the book.

## License

Copyright © 2026 tinyoverflow. Stashbook is open source under the [GNU Lesser General Public License, version 3](https://github.com/tinyoverflow/minecraft-mod-stashbook/blob/main/COPYING.LESSER). You may use it, share it, change it and put it in modpacks. If you pass on a changed version, its source code must be available under the same license.

<!-- modrinth:end -->

## Building

You need JDK 25.

```sh
./gradlew build                 # jar in build/libs
./gradlew runClientGameTest     # tests in a real client, needs a display
```

## Releasing

Releases are made from the commit messages, which follow [Conventional Commits](https://www.conventionalcommits.org). `feat:`, `fix:` and `perf:` end up in the changelog, everything else does not.

1. After each push to `main`, GitHub Actions opens or updates a pull request with the next version and its changelog.
2. Merging that pull request creates the tag and the GitHub release, attaches the jar and uploads the same jar and changelog to Modrinth.

Versions starting with `0.` or ending in `-RC` are published as beta, on GitHub as pre-release. All others are full releases. To choose the next version yourself, for example `1.0.0-RC` or `1.0.0`, add a line `Release-As: 1.0.0` at the end of a commit message.

The description on Modrinth is this README up to the "Building" section. Its first paragraph is also the summary there, and the links come from `contact` in `fabric.mod.json`. Icon and gallery are synced too: `gallery/gallery.json` lists the images with title and description. Images that exist only on Modrinth are deleted there.

`./gradlew modrinth modrinthSyncBody modrinthSyncPage -PmodrinthDebug --no-configuration-cache` shows what would happen without uploading anything.

The gallery images come from `GalleryGameTest`, the title image from `tools/GenerateTitle.java`, the icon from `tools/GenerateTextures.java`.

Under *Settings → Actions → General*, GitHub Actions must be allowed to create pull requests. Under *Settings → Secrets and variables → Actions*, two entries are needed:

| Kind | Name | Value |
| --- | --- | --- |
| Variable | `MODRINTH_PROJECT_ID` | ID of the Modrinth project |
| Secret | `MODRINTH_TOKEN` | Modrinth token with the scopes *Create versions* and *Write projects* |
