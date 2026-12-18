package com.minecwork.netherreactor;

import org.bukkit.block.Block;

import java.util.UUID;

/** Identity of a block position, used to find the custom block a player is looking at. */
record BlockKey(UUID world, int x, int y, int z) {

    static BlockKey of(Block block) {
        return new BlockKey(block.getWorld().getUID(), block.getX(), block.getY(), block.getZ());
    }

    static BlockKey of(UUID world, int x, int y, int z) {
        return new BlockKey(world, x, y, z);
    }
}
