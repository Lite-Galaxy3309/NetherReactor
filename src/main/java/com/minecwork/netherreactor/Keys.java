package com.minecwork.netherreactor;

import org.bukkit.NamespacedKey;
import org.bukkit.plugin.Plugin;

/**
 * Every persistent key the plugin writes, created once at startup.
 *
 * <p>The original datapack keeps its state in three places, and so does this plugin:
 *
 * <ul>
 *   <li>the entity tag {@code data."nether_reactor:block"} and the block id in
 *       {@code item.components."minecraft:custom_data"} -&gt; {@link #blockMarker} and
 *       {@link #blockId}, stored on the {@code item_display} entity,</li>
 *   <li>the {@code minecraft:custom_model_data} string ({@code active} / {@code dead}) -&gt;
 *       {@link #model},</li>
 *   <li>the {@code nether_reactor__step} scoreboard objective -&gt; {@link #step}.</li>
 * </ul>
 */
public final class Keys {

    private final NamespacedKey blockMarker;
    private final NamespacedKey blockId;
    private final NamespacedKey model;
    private final NamespacedKey step;
    private final NamespacedKey recipeUnlocked;
    private final NamespacedKey coreRecipe;

    public Keys(Plugin plugin) {
        this.blockMarker = new NamespacedKey(plugin, "block");
        this.blockId = new NamespacedKey(plugin, "block_id");
        this.model = new NamespacedKey(plugin, "model");
        this.step = new NamespacedKey(plugin, "step");
        this.recipeUnlocked = new NamespacedKey(plugin, "core_recipe_unlocked");
        this.coreRecipe = new NamespacedKey(plugin, "core");
    }

    /** Marks an entity as a rendered reactor block ({@code data."nether_reactor:block"}). */
    public NamespacedKey blockMarker() {
        return blockMarker;
    }

    /** The block id, e.g. {@code nether_reactor:nether_reactor_core}. */
    public NamespacedKey blockId() {
        return blockId;
    }

    /** The model variant currently rendered, see {@link ModelVariant}. */
    public NamespacedKey model() {
        return model;
    }

    /** The reaction step counter, the {@code nether_reactor__step} objective. */
    public NamespacedKey step() {
        return step;
    }

    /** Marks a player as already granted the reactor core recipe. */
    public NamespacedKey recipeUnlocked() {
        return recipeUnlocked;
    }

    /** The key of the crafting recipe registered under {@code nether_reactor:core}. */
    public NamespacedKey coreRecipe() {
        return coreRecipe;
    }
}
