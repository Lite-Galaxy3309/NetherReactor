package com.minecwork.netherreactor;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;

/**
 * Keeps track of every placed custom block and owns the two world mutations the original performs
 * for them: {@code nether_reactor:block/place} and {@code nether_reactor:block/remove}.
 *
 * <p>Indexing is done twice, mirroring the datapack's two ways of finding a block:
 *
 * <ul>
 *   <li>by {@code item_display} uuid, for the per tick sweep,</li>
 *   <li>by block position, for the
 *       {@code @n[type=minecraft:item_display,nbt={data:{"nether_reactor:block":1b}},distance=..0.01]}
 *       lookups.</li>
 * </ul>
 */
public final class BlockTracker {

    /**
     * {@code data modify entity @s transformation.scale set value [1.001f,1.001f,1.001f]}.
     *
     * <p>With the default (fixed) item display transform a {@code block/cube_all} model is exactly
     * one block big; the 0.001 nudge is what the original uses so the model covers the real block
     * without z-fighting.
     */
    private static final float DISPLAY_SCALE = 1.001F;

    private final NetherReactorPlugin plugin;
    private final ReactorItems items;

    private final Map<UUID, CustomBlock> byDisplay = new HashMap<>();
    private final Map<BlockKey, CustomBlock> byBlock = new HashMap<>();

    BlockTracker(NetherReactorPlugin plugin, ReactorItems items) {
        this.plugin = plugin;
        this.items = items;
    }

    /** Every tracked block, as a snapshot so callers may place and destroy freely. */
    public Collection<CustomBlock> blocks() {
        return new ArrayList<>(byDisplay.values());
    }

    public int size() {
        return byDisplay.size();
    }

    /** The custom block occupying the given position, or {@code null}. */
    public CustomBlock at(Block block) {
        return block == null ? null : byBlock.get(BlockKey.of(block));
    }

    /**
     * Indexes the given entity when it is one of ours. Safe to call repeatedly: an entity that
     * re-enters the world (chunk reload) simply refreshes the cached handle.
     */
    public CustomBlock track(ItemDisplay display) {
        PersistentDataContainer data = display.getPersistentDataContainer();
        if (data.get(plugin.keys().blockMarker(), PersistentDataType.BYTE) == null) {
            return null;
        }
        String id = data.get(plugin.keys().blockId(), PersistentDataType.STRING);
        CustomBlockType type = CustomBlockType.byId(id);
        if (type == null) {
            plugin.getLogger().warning("Ignoring custom block with unknown id '" + id + "'");
            return null;
        }

        CustomBlock existing = byDisplay.get(display.getUniqueId());
        if (existing != null) {
            existing.setDisplay(display);
            return existing;
        }

        Location location = display.getLocation();
        CustomBlock block = new CustomBlock(display, type, location.getBlockX(), location.getBlockY(),
                location.getBlockZ());
        block.setVariant(ModelVariant.byName(data.get(plugin.keys().model(), PersistentDataType.STRING)));
        Integer step = data.get(plugin.keys().step(), PersistentDataType.INTEGER);
        block.setStep(step == null ? -1 : step);

        byDisplay.put(block.displayId(), block);
        CustomBlock clashing = byBlock.put(block.key(), block);
        if (clashing != null && plugin.settings().debug()) {
            plugin.getLogger().info("Replaced stale tracking for " + clashing + " with " + block);
        }
        if (plugin.settings().debug()) {
            plugin.getLogger().info("Tracking " + block);
        }
        return block;
    }

    /** Drops every index entry pointing at the given block. */
    public void forget(CustomBlock block) {
        byDisplay.remove(block.displayId());
        byBlock.remove(block.key(), block);
    }

    /** Drops the index entry for the given entity. */
    public void forget(ItemDisplay display) {
        CustomBlock block = byDisplay.get(display.getUniqueId());
        if (block != null) {
            forget(block);
        }
    }

    /**
     * {@code nether_reactor:block/place} - writes the base block and spawns the renderer.
     *
     * <pre>
     * $setblock ~ ~ ~ $(baseBlock)
     * execute align xyz positioned ~0.5 ~0.5 ~0.5 summon minecraft:item_display run function block/place/1
     * data modify entity @s transformation.scale set value [1.001f,1.001f,1.001f]
     * </pre>
     */
    public CustomBlock place(CustomBlockType type, Block target, ModelVariant variant) {
        CustomBlock previous = at(target);
        if (previous != null) {
            // Normally block/remove has already cleared the position; keep the world free of
            // orphaned displays when it has not.
            destroyDisplay(previous);
        }

        World world = target.getWorld();
        target.setType(type.baseBlock(), false);

        Location centre = new Location(world, target.getX() + 0.5D, target.getY() + 0.5D, target.getZ() + 0.5D);
        ItemDisplay display = world.spawn(centre, ItemDisplay.class, entity -> {
            entity.setItemStack(items.createDisplayItem(type, variant));
            entity.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
            entity.setBillboard(Display.Billboard.FIXED);
            entity.setTransformation(new Transformation(
                    new Vector3f(0.0F, 0.0F, 0.0F),
                    new AxisAngle4f(0.0F, 0.0F, 0.0F, 1.0F),
                    new Vector3f(DISPLAY_SCALE, DISPLAY_SCALE, DISPLAY_SCALE),
                    new AxisAngle4f(0.0F, 0.0F, 0.0F, 1.0F)));
            PersistentDataContainer data = entity.getPersistentDataContainer();
            data.set(plugin.keys().blockMarker(), PersistentDataType.BYTE, (byte) 1);
            data.set(plugin.keys().blockId(), PersistentDataType.STRING, type.id());
            data.set(plugin.keys().model(), PersistentDataType.STRING, variant.name());
        });

        CustomBlock block = track(display);
        if (block == null) {
            plugin.getLogger().log(Level.WARNING, "Failed to track a freshly placed " + type.id());
            display.remove();
        }
        return block;
    }

    /**
     * {@code nether_reactor:block/remove} - clears the base block and the renderer standing on it.
     *
     * <pre>
     * setblock ~ ~ ~ minecraft:air
     * execute align xyz positioned ~0.5 ~0.5 ~0.5 run kill @n[type=minecraft:item_display, ...]
     * </pre>
     */
    public void removeBlockAt(Block block) {
        CustomBlock existing = at(block);
        if (existing != null) {
            destroyDisplay(existing);
        }
        block.setType(Material.AIR, false);
    }

    /** Removes the renderer entity and its indexes, leaving the real block untouched. */
    public void destroyDisplay(CustomBlock block) {
        ItemDisplay display = block.display();
        if (display != null) {
            display.remove();
        }
        forget(block);
    }

    /** Persists the model variant, {@code item.components."minecraft:custom_model_data"}. */
    void writeVariant(CustomBlock block, ModelVariant variant) {
        block.setVariant(variant);
        ItemDisplay display = block.display();
        if (display != null) {
            display.setItemStack(items.createDisplayItem(block.type(), variant));
            display.getPersistentDataContainer()
                    .set(plugin.keys().model(), PersistentDataType.STRING, variant.name());
        }
    }

    /** Persists the reaction step, the {@code nether_reactor__step} objective. */
    void writeStep(CustomBlock block, int step) {
        block.setStep(step);
        ItemDisplay display = block.display();
        if (display != null) {
            if (step < 0) {
                display.getPersistentDataContainer().remove(plugin.keys().step());
            } else {
                display.getPersistentDataContainer()
                        .set(plugin.keys().step(), PersistentDataType.INTEGER, step);
            }
        }
    }

    /** Scans every loaded chunk for renderers placed before the last restart. */
    public int restoreLoaded() {
        int found = 0;
        for (World world : plugin.getServer().getWorlds()) {
            for (ItemDisplay display : world.getEntitiesByClass(ItemDisplay.class)) {
                if (track(display) != null) {
                    found++;
                }
            }
        }
        return found;
    }
}
