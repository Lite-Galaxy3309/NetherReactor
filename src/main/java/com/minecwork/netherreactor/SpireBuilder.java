package com.minecwork.netherreactor;

import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.logging.Level;

/**
 * Builds and decays the nether spire.
 *
 * <p>The original loads it with a structure block:
 *
 * <pre>
 * setblock ~ ~-3 ~ minecraft:structure_block{mode:LOAD,name:"nether_reactor:nether_spire",posX:-8,posY:0,posZ:-8}
 * setblock ~ ~-2 ~ minecraft:redstone_block
 * </pre>
 *
 * and removes a quarter of it again through the 1970 lines of
 * {@code nether_reactor:decay_spire}.
 *
 * <p>The port writes both out as plain block data instead. The 17x34x17 template lives at
 * {@code data/nether_spire.txt} inside the jar, one {@code dx dy dz block} line per non-air cell,
 * already translated into offsets relative to the reactor core ({@code posX:-8,posY:0,posZ:-8}
 * from a structure block three blocks below the core). Air cells are deliberately left out:
 * pasting them would erase the reactor that is being started, and everything else standing in the
 * 17x34x17 box.
 */
public final class SpireBuilder {

    private static final String SPIRE_RESOURCE = "data/nether_spire.txt";
    private static final String DECAY_RESOURCE = "data/spire_decay.txt";

    private record Placement(int x, int y, int z, Material material) {
    }

    private record Offset(int x, int y, int z) {
    }

    private final NetherReactorPlugin plugin;
    private final List<Placement> spire = new ArrayList<>();
    private final List<Offset> decay = new ArrayList<>();

    SpireBuilder(NetherReactorPlugin plugin) {
        this.plugin = plugin;
        loadSpire();
        loadDecay();
    }

    /** Number of blocks the spire template places. */
    public int templateSize() {
        return spire.size();
    }

    /** Number of positions {@code decay_spire} rolls for. */
    public int decaySize() {
        return decay.size();
    }

    private void loadSpire() {
        List<String> lines = readLines(SPIRE_RESOURCE);
        for (String line : lines) {
            String[] parts = line.split("\\s+");
            if (parts.length < 4) {
                continue;
            }
            try {
                Material material = Material.matchMaterial("minecraft:" + parts[3]);
                if (material == null || !material.isBlock()) {
                    plugin.getLogger().warning("Unknown spire block '" + parts[3] + "' in " + SPIRE_RESOURCE);
                    continue;
                }
                spire.add(new Placement(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]),
                        Integer.parseInt(parts[2]), material));
            } catch (NumberFormatException ex) {
                plugin.getLogger().warning("Malformed spire line: " + line);
            }
        }
    }

    private void loadDecay() {
        for (String line : readLines(DECAY_RESOURCE)) {
            String[] parts = line.split("\\s+");
            if (parts.length < 3) {
                continue;
            }
            try {
                decay.add(new Offset(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]),
                        Integer.parseInt(parts[2])));
            } catch (NumberFormatException ex) {
                plugin.getLogger().warning("Malformed decay line: " + line);
            }
        }
    }

    private List<String> readLines(String resource) {
        List<String> lines = new ArrayList<>();
        try (InputStream stream = plugin.getResource(resource)) {
            if (stream == null) {
                plugin.getLogger().severe("Bundled resource " + resource + " is missing from the jar");
                return lines;
            }
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    line = line.trim();
                    if (!line.isEmpty() && !line.startsWith("#")) {
                        lines.add(line);
                    }
                }
            }
        } catch (IOException ex) {
            plugin.getLogger().log(Level.SEVERE, "Could not read " + resource, ex);
        }
        return lines;
    }

    /** {@code nether_reactor:spire} - raises the spire around the given core block. */
    public void build(Block core) {
        if (!plugin.settings().spireEnabled() || spire.isEmpty()) {
            return;
        }
        World world = core.getWorld();
        int minY = world.getMinHeight();
        int maxY = world.getMaxHeight();
        int placed = 0;
        for (Placement placement : spire) {
            int y = core.getY() + placement.y();
            if (y < minY || y >= maxY) {
                continue;
            }
            world.getBlockAt(core.getX() + placement.x(), y, core.getZ() + placement.z())
                    .setType(placement.material(), false);
            placed++;
        }
        if (plugin.settings().debug()) {
            plugin.getLogger().info("Raised the nether spire (" + placed + " blocks) around "
                    + core.getX() + "," + core.getY() + "," + core.getZ());
        }
    }

    /**
     * {@code nether_reactor:decay_spire} - the original calls
     * {@code execute positioned ~dx ~dy ~dz run function nether_reactor:decay} for every listed
     * position, and {@code decay} clears the block on a {@code random value 0..3 == 0} roll.
     */
    public void decay(Block core) {
        if (!plugin.settings().spireEnabled() || decay.isEmpty()) {
            return;
        }
        double chance = plugin.settings().decayChance();
        if (chance <= 0.0D) {
            return;
        }
        World world = core.getWorld();
        int minY = world.getMinHeight();
        int maxY = world.getMaxHeight();
        ThreadLocalRandom random = ThreadLocalRandom.current();
        int removed = 0;
        for (Offset offset : decay) {
            if (random.nextDouble() >= chance) {
                continue;
            }
            int y = core.getY() + offset.y();
            if (y < minY || y >= maxY) {
                continue;
            }
            world.getBlockAt(core.getX() + offset.x(), y, core.getZ() + offset.z())
                    .setType(Material.AIR, false);
            removed++;
        }
        if (plugin.settings().debug()) {
            plugin.getLogger().info("Decayed " + removed + " of " + decay.size() + " spire blocks around "
                    + core.getX() + "," + core.getY() + "," + core.getZ());
        }
    }
}
