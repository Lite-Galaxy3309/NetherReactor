package com.minecwork.netherreactor;

import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.ItemDisplay;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * One placed custom block.
 *
 * <p>In the original datapack the whole state of a block lives on its {@code item_display} entity:
 * its position is the block, {@code data."nether_reactor:block"} marks it, the item's
 * {@code custom_model_data} carries the model variant and the {@code nether_reactor__step}
 * scoreboard holds the reaction progress. This class mirrors that one-to-one, and the state is
 * written back into the entity's persistent data so it survives a restart exactly like the
 * entity NBT and the scoreboard file do.
 */
public final class CustomBlock {

    /** The reaction runs for 920 ticks, {@code bossbar set ... max 920}. */
    public static final int REACTION_LENGTH = 920;

    private final UUID displayId;
    private final BlockKey key;
    private final CustomBlockType type;

    /** Live handle to the renderer; refreshed whenever the entity re-enters the world. */
    private ItemDisplay display;

    private ModelVariant variant = ModelVariant.BASE;

    /** {@code nether_reactor__step}; -1 means no reaction is running. */
    private int step = -1;

    /** Transient: the original's per-reactor {@code bossbar add nether_reactor:<uuid>}. */
    private BossBar bossBar;
    private final Set<UUID> bossBarViewers = new HashSet<>();

    CustomBlock(ItemDisplay display, CustomBlockType type, int x, int y, int z) {
        this.display = display;
        this.displayId = display.getUniqueId();
        this.key = BlockKey.of(display.getWorld().getUID(), x, y, z);
        this.type = type;
    }

    public UUID displayId() {
        return displayId;
    }

    /** The indexed position of this block. */
    BlockKey key() {
        return key;
    }

    public CustomBlockType type() {
        return type;
    }

    public int x() {
        return key.x();
    }

    public int y() {
        return key.y();
    }

    public int z() {
        return key.z();
    }

    /** The world this block lives in, or {@code null} when it is no longer loaded. */
    public World world() {
        return Bukkit.getWorld(key.world());
    }

    /** The real block backing this custom block, {@code baseBlock} of the original. */
    public Block block() {
        World world = world();
        return world == null ? null : world.getBlockAt(x(), y(), z());
    }

    public ItemDisplay display() {
        return display == null || !display.isValid() ? null : display;
    }

    void setDisplay(ItemDisplay display) {
        this.display = display;
    }

    public ModelVariant variant() {
        return variant;
    }

    void setVariant(ModelVariant variant) {
        this.variant = variant;
    }

    public int step() {
        return step;
    }

    void setStep(int step) {
        this.step = step;
    }

    /** True while the 920 tick reaction is running. */
    public boolean reacting() {
        return step >= 0;
    }

    public BossBar bossBar() {
        return bossBar;
    }

    void setBossBar(BossBar bossBar) {
        this.bossBar = bossBar;
    }

    Set<UUID> bossBarViewers() {
        return bossBarViewers;
    }

    @Override
    public String toString() {
        return type.id() + "@" + x() + "," + y() + "," + z();
    }
}
