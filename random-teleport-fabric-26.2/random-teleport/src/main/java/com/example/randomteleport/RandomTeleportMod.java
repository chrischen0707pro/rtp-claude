package com.example.randomteleport;

import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * /rtp overworld | nether | end
 * Teleports the player to a random safe location in the chosen dimension.
 */
public class RandomTeleportMod implements ModInitializer {

    // How far from 0,0 (in blocks) the random spot can be.
    private static final int OVERWORLD_RADIUS = 5000;
    private static final int NETHER_RADIUS = 1500;
    private static final int END_RADIUS = 60; // keeps you on the main End island

    private static final int MAX_ATTEMPTS = 50;
    private static final int NETHER_SEARCH_TOP = 120;    // stay under the bedrock roof (y=127)
    private static final int NETHER_SEARCH_BOTTOM = 33;  // stay above the lava ocean (y=31)

    @Override
    public void onInitialize() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
            dispatcher.register(
                Commands.literal("rtp")
                    .executes(ctx -> {
                        ctx.getSource().sendFailure(Component.literal("Usage: /rtp <overworld|nether|end>"));
                        return 0;
                    })
                    .then(Commands.literal("overworld")
                        .executes(ctx -> teleport(ctx, Level.OVERWORLD, "the Overworld", OVERWORLD_RADIUS)))
                    .then(Commands.literal("nether")
                        .executes(ctx -> teleport(ctx, Level.NETHER, "the Nether", NETHER_RADIUS)))
                    .then(Commands.literal("end")
                        .executes(ctx -> teleport(ctx, Level.END, "the End", END_RADIUS)))
            )
        );
    }

    private static int teleport(CommandContext<CommandSourceStack> ctx, ResourceKey<Level> dimension,
                                String displayName, int radius) throws CommandSyntaxException {
        CommandSourceStack source = ctx.getSource();
        ServerPlayer player = source.getPlayerOrException();
        ServerLevel level = source.getServer().getLevel(dimension);

        if (level == null) {
            source.sendFailure(Component.literal("That dimension isn't available on this server."));
            return 0;
        }

        BlockPos target = findSafeSpot(level, dimension, radius);
        if (target == null) {
            source.sendFailure(Component.literal("Couldn't find a safe spot in " + displayName + ". Try again!"));
            return 0;
        }

        player.teleportTo(level,
            target.getX() + 0.5, target.getY(), target.getZ() + 0.5,
            Set.of(), player.getYRot(), player.getXRot(), true);

        source.sendSuccess(() -> Component.literal(
            "Teleported to " + target.getX() + ", " + target.getY() + ", " + target.getZ() + " in " + displayName), false);
        return 1;
    }

    private static BlockPos findSafeSpot(ServerLevel level, ResourceKey<Level> dimension, int radius) {
        ThreadLocalRandom random = ThreadLocalRandom.current();

        for (int i = 0; i < MAX_ATTEMPTS; i++) {
            int x = random.nextInt(-radius, radius + 1);
            int z = random.nextInt(-radius, radius + 1);

            BlockPos pos = (dimension == Level.NETHER)
                ? findInNether(level, x, z)
                : findOnSurface(level, x, z);

            if (pos != null) {
                return pos;
            }
        }
        return null;
    }

    /** Overworld and End: stand on the highest non-leaf block of the column. */
    private static BlockPos findOnSurface(ServerLevel level, int x, int z) {
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        if (y <= level.getMinY()) {
            return null; // empty column (e.g. void in the End)
        }
        BlockPos feet = new BlockPos(x, y, z);
        return isSafe(level, feet) ? feet : null;
    }

    /** Nether: scan downward from under the roof for an air pocket with a solid floor. */
    private static BlockPos findInNether(ServerLevel level, int x, int z) {
        for (int y = NETHER_SEARCH_TOP; y >= NETHER_SEARCH_BOTTOM; y--) {
            BlockPos feet = new BlockPos(x, y, z);
            if (isSafe(level, feet)) {
                return feet;
            }
        }
        return null;
    }

    /** Solid, non-hazardous floor with two blocks of free, non-fluid space above it. */
    private static boolean isSafe(ServerLevel level, BlockPos feet) {
        BlockPos floorPos = feet.below();
        BlockPos headPos = feet.above();

        BlockState floor = level.getBlockState(floorPos);
        BlockState body = level.getBlockState(feet);
        BlockState head = level.getBlockState(headPos);

        if (!floor.getFluidState().isEmpty()
            || !body.getFluidState().isEmpty()
            || !head.getFluidState().isEmpty()) {
            return false;
        }
        if (floor.getCollisionShape(level, floorPos).isEmpty()) {
            return false; // nothing to stand on
        }
        if (!body.getCollisionShape(level, feet).isEmpty()
            || !head.getCollisionShape(level, headPos).isEmpty()) {
            return false; // would spawn inside blocks
        }
        return !isHazard(floor) && !isHazard(body) && !isHazard(head);
    }

    private static boolean isHazard(BlockState state) {
        return state.is(Blocks.MAGMA_BLOCK)
            || state.is(Blocks.CACTUS)
            || state.is(Blocks.FIRE)
            || state.is(Blocks.SOUL_FIRE)
            || state.is(Blocks.CAMPFIRE)
            || state.is(Blocks.SOUL_CAMPFIRE)
            || state.is(Blocks.SWEET_BERRY_BUSH)
            || state.is(Blocks.POWDER_SNOW);
    }
}
