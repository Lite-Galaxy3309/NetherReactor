package com.minecwork.netherreactor;

import net.kyori.adventure.text.Component;
import org.bukkit.Material;

/**
 * The two custom blocks of the original datapack, together with the
 * {@code nether_reactor:blocks} storage entry they were built from:
 *
 * <pre>
 * data modify storage nether_reactor:blocks "nether_reactor:nether_reactor_core" set value
 *   {components:{...,"minecraft:item_model":"nether_reactor:nether_reactor_core",...},
 *    displayItem:"minecraft:diamond_ore", baseBlock:"minecraft:spawner", interact:true}
 * </pre>
 *
 * <p>In 1.21.5 the appearance was carried by the {@code minecraft:item_model} component. 1.20.1 has
 * no such component, so the port uses {@code custom_model_data} overrides in the resource pack
 * instead. The numbers below are the contract between this class and
 * {@code assets/minecraft/models/item/crying_obsidian.json} in the shipped resource pack.
 */
public final class CustomBlockType {

    public static final String ID_NETHER_REACTOR_CORE = "nether_reactor:nether_reactor_core";
    public static final String ID_GLOWING_OBSIDIAN = "nether_reactor:glowing_obsidian";

    /**
     * The original declares {@code baseBlock:"minecraft:spawner"}.
     *
     * <p>The world block is deliberately <b>not</b> a spawner here. A real spawner accepts spawn
     * eggs, which would turn a placed reactor into a working mob spawner, and it keeps being one
     * whenever the renderer entity goes missing - after {@code /kill @e[type=item_display]}, an
     * entity cleaner sweeping item displays, or the plugin being removed from the server. Crying
     * obsidian is inert, breaks in survival, and is the block the reactor turns into anyway.
     */
    public static final CustomBlockType NETHER_REACTOR_CORE = new CustomBlockType(
            ID_NETHER_REACTOR_CORE, Material.CRYING_OBSIDIAN, 1, 2, 3, true, Messages.core());

    /** {@code baseBlock:"minecraft:crying_obsidian"}, {@code rarity:uncommon}. */
    public static final CustomBlockType GLOWING_OBSIDIAN = new CustomBlockType(
            ID_GLOWING_OBSIDIAN, Material.CRYING_OBSIDIAN, 4, 4, 4, false, Messages.glowingObsidian());

    private static final CustomBlockType[] VALUES = {NETHER_REACTOR_CORE, GLOWING_OBSIDIAN};

    private final String id;
    private final Material baseBlock;
    private final int modelBase;
    private final int modelActive;
    private final int modelDead;
    private final boolean interactive;
    private final Component displayName;

    private CustomBlockType(String id, Material baseBlock, int modelBase, int modelActive,
                            int modelDead, boolean interactive, Component displayName) {
        this.id = id;
        this.baseBlock = baseBlock;
        this.modelBase = modelBase;
        this.modelActive = modelActive;
        this.modelDead = modelDead;
        this.interactive = interactive;
        this.displayName = displayName;
    }

    /** Looks a block type up by its datapack id, or returns {@code null} when it is unknown. */
    public static CustomBlockType byId(String id) {
        if (id == null) {
            return null;
        }
        for (CustomBlockType type : VALUES) {
            if (type.id.equals(id)) {
                return type;
            }
        }
        return null;
    }

    /** All registered types, in registration order. */
    public static CustomBlockType[] values() {
        return VALUES.clone();
    }

    public String id() {
        return id;
    }

    /** The real block placed in the world, the {@code baseBlock} of the original. */
    public Material baseBlock() {
        return baseBlock;
    }

    /** True when right clicking the placed block does something, the {@code interact} flag. */
    public boolean interactive() {
        return interactive;
    }

    /** The translatable name, carrying the original {@code item_name} and {@code rarity}. */
    public Component displayName() {
        return displayName;
    }

    /** The {@code custom_model_data} value that renders this type in the given variant. */
    public int customModelData(ModelVariant variant) {
        switch (variant) {
            case ACTIVE:
                return modelActive;
            case DEAD:
                return modelDead;
            case BASE:
            default:
                return modelBase;
        }
    }

    /** Reverses {@link #customModelData(ModelVariant)}. */
    public ModelVariant variantOf(int customModelData) {
        if (modelActive != modelBase && customModelData == modelActive) {
            return ModelVariant.ACTIVE;
        }
        if (modelDead != modelBase && customModelData == modelDead) {
            return ModelVariant.DEAD;
        }
        return ModelVariant.BASE;
    }

    @Override
    public String toString() {
        return id;
    }
}
