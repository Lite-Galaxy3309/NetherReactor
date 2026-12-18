package com.minecwork.netherreactor;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.inventory.ItemStack;

import java.util.concurrent.ThreadLocalRandom;

/**
 * {@code nether_reactor:rewards}, the loot table {@code nether_reactor:core/spawn_items} rolls:
 *
 * <pre>
 * {"type":"command","pools":[{"rolls":1,"entries":[
 *   {"type":"minecraft:item","name":"minecraft:red_mushroom","weight":1},
 *   {"type":"minecraft:item","name":"minecraft:brown_mushroom","weight":1},
 *   {"type":"minecraft:item","name":"minecraft:cactus","weight":1},
 *   {"type":"minecraft:item","name":"minecraft:quartz","weight":1,"functions":[set_count 4]},
 *   {"type":"minecraft:item","name":"minecraft:sugar_cane","weight":1},
 *   {"type":"minecraft:item","name":"minecraft:glowstone_dust","weight":1,"functions":[set_count 3]},
 *   {"type":"minecraft:item","name":"minecraft:pumpkin_seeds","weight":1},
 *   {"type":"minecraft:item","name":"minecraft:melon_seeds","weight":1}]}]}
 * </pre>
 *
 * <p>Every entry has weight 1, so one uniform roll over the eight entries reproduces it.
 */
final class Rewards {

    private static final Material[] POOL = {
            Material.RED_MUSHROOM,
            Material.BROWN_MUSHROOM,
            Material.CACTUS,
            Material.QUARTZ,
            Material.SUGAR_CANE,
            Material.GLOWSTONE_DUST,
            Material.PUMPKIN_SEEDS,
            Material.MELON_SEEDS,
    };

    private static final int[] COUNTS = {1, 1, 1, 4, 1, 3, 1, 1};

    private Rewards() {
    }

    /** {@code loot spawn ~ ~ ~ loot nether_reactor:rewards}. */
    static void spawn(World world, Location where) {
        int index = ThreadLocalRandom.current().nextInt(POOL.length);
        world.dropItem(where, new ItemStack(POOL[index], COUNTS[index]));
    }
}
