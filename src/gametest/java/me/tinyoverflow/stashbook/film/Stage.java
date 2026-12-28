package me.tinyoverflow.stashbook.film;

import java.util.ArrayDeque;
import java.util.Random;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

/** A clearing in a generated world, around 0/0. */
public final class Stage {
    private Stage() {}

    public static TestSingleplayerContext create(ClientGameTestContext context, String seed) {
        return context.worldBuilder().adjustSettings(creator -> {
            creator.setWorldType(new WorldCreationUiState.WorldTypeEntry(creator.getSettings().worldgenLoadContext().lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.NORMAL)));
            creator.setSeed(seed);
        }).create();
    }

    /** Takes away the trees and evens the ground, and leaves the rest as it is. */
    public static void clear(ClientGameTestContext context, TestSingleplayerContext game, int floor) {
        var server = game.getServer();
        for (String command : new String[] {"send_command_feedback false", "advance_time false", "advance_weather false", "spawn_mobs false", "mob_drops false", "show_advancement_messages false"}) server.runCommand("gamerule " + command);
        server.runCommand("time set 2500");
        context.runOnClient(client -> client.options.renderDistance().set(20));
        server.runCommand("gamemode spectator @a");
        server.runCommand("tp @a 0.5 " + (floor + 1) + " 0.5 180 0");
        context.waitTicks(200);
        server.runOnServer(it -> {
            var level = it.overworld();
            var trunks = new ArrayDeque<BlockPos>();
            for (BlockPos pos : BlockPos.betweenClosed(-12, floor - 1, -18, 11, floor + 25, 9)) if (level.getBlockState(pos).is(BlockTags.LOGS)) trunks.add(pos.immutable());
            while (!trunks.isEmpty()) {
                BlockPos pos = trunks.poll();
                if (!level.getBlockState(pos).is(BlockTags.LOGS)) continue;
                level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
                for (BlockPos next : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, 1, 1))) if (level.getBlockState(next).is(BlockTags.LOGS)) trunks.add(next.immutable());
            }
        });
        // The leaves fall by themselves
        server.runCommand("gamerule random_tick_speed 4000");
        context.waitTicks(100);
        server.runCommand("gamerule random_tick_speed 0");
        server.runOnServer(it -> {
            var level = it.overworld();
            var air = Blocks.AIR.defaultBlockState();
            for (int x = -10; x <= 9; x++) for (int z = -17; z <= 7; z++) {
                boolean flat = level.getBlockState(new BlockPos(x, floor - 1, z)).is(Blocks.GRASS_BLOCK) && !level.getBlockState(new BlockPos(x, floor, z)).isSolidRender();
                boolean used = x >= -6 && x <= 5 && z >= -11 && z <= 4;
                if (flat && !used) continue;
                for (int y = floor + 4; y >= floor; y--) level.setBlock(new BlockPos(x, y, z), air, 18);
                if (flat) continue;
                level.setBlock(new BlockPos(x, floor - 1, z), Blocks.GRASS_BLOCK.defaultBlockState(), 18);
                for (int y = floor - 2; y > floor - 5; y--) if (!level.getBlockState(new BlockPos(x, y, z)).isSolidRender()) level.setBlock(new BlockPos(x, y, z), Blocks.DIRT.defaultBlockState(), 18);
            }
        });
        // A lawn would look like a garden
        var random = new Random(4);
        for (int i = 0; i < 90; i++) {
            int x = random.nextInt(20) - 10, z = random.nextInt(25) - 17;
            if (Math.abs(x) < 5 && z > -9 && z < 4) continue;
            server.runCommand("setblock " + x + " " + floor + " " + z + " minecraft:" + new String[] {"short_grass", "short_grass", "short_grass", "oxeye_daisy", "red_tulip", "dandelion"}[random.nextInt(6)] + " keep");
        }
        server.runCommand("kill @e[type=!player]");
        context.waitTicks(200);
    }

    /** Pictures of worlds to choose from, given as "seed:floor seed:floor". */
    public static void look(ClientGameTestContext context, String seeds, Runnable shaders) {
        context.getInput().resizeWindow(1280, 720);
        for (String entry : seeds.split(" ")) {
            String[] it = entry.split(":");
            try (var game = create(context, it[0])) {
                int floor = Integer.parseInt(it[1]);
                clear(context, game, floor);
                shaders.run();
                for (int[] view : new int[][] {{0, 5, 180}, {5, 3, 140}, {-5, 3, 220}, {0, -8, 0}}) {
                    game.getServer().runCommand("tp @a " + view[0] + " " + floor + " " + view[1] + " " + view[2] + " -4");
                    context.waitTicks(80);
                    context.takeScreenshot("world-" + it[0] + "-" + view[2]);
                }
            }
        }
    }
}
