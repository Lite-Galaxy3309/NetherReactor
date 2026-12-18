package com.minecwork.netherreactor;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.persistence.PersistentDataType;

/**
 * {@code nether_reactor:core} and {@code nether_reactor:learn_core}.
 *
 * <pre>
 * recipe core.json:
 *   {"type":"minecraft:crafting_shaped","pattern":["idi","idi","idi"],
 *    "key":{"d":"minecraft:diamond","i":"minecraft:iron_ingot"},
 *    "result":{"id":"minecraft:warped_fungus_on_a_stick","components":{...}}}
 *
 * advancement learn_core.json:
 *   {"criteria":{"got_diamond":{"trigger":"inventory_changed",
 *     "conditions":{"items":[{"items":"minecraft:diamond"}]}}},
 *    "rewards":{"recipes":["nether_reactor:core"]}}
 * </pre>
 *
 * <p>So the recipe appears the moment the player picks up a diamond. The plugin polls the
 * inventories of everyone online for that, which covers every way a diamond can be obtained
 * without listening to half a dozen inventory events.
 */
public final class RecipeService implements org.bukkit.event.Listener {

    /** How often the online players are checked, in ticks. */
    private static final long CHECK_INTERVAL = 100L;

    private final NetherReactorPlugin plugin;
    private int taskId = -1;

    RecipeService(NetherReactorPlugin plugin) {
        this.plugin = plugin;
    }

    /** Registers the recipe and starts the unlock poll. */
    void enable() {
        if (!plugin.settings().recipeEnabled()) {
            return;
        }
        registerRecipe();
        if (plugin.settings().recipeUnlockOnDiamond()) {
            taskId = Bukkit.getScheduler().runTaskTimer(plugin, this::checkAll, CHECK_INTERVAL, CHECK_INTERVAL)
                    .getTaskId();
        }
    }

    /** Removes the recipe and stops the poll. */
    void disable() {
        if (taskId != -1) {
            Bukkit.getScheduler().cancelTask(taskId);
            taskId = -1;
        }
        NamespacedKey key = plugin.keys().coreRecipe();
        if (Bukkit.getRecipe(key) != null) {
            Bukkit.removeRecipe(key);
        }
    }

    private void registerRecipe() {
        NamespacedKey key = plugin.keys().coreRecipe();
        if (Bukkit.getRecipe(key) != null) {
            Bukkit.removeRecipe(key);
        }
        ItemStack result = plugin.items().create(CustomBlockType.NETHER_REACTOR_CORE, ModelVariant.BASE, 1);
        ShapedRecipe recipe = new ShapedRecipe(key, result);
        recipe.shape("idi", "idi", "idi");
        recipe.setIngredient('i', new RecipeChoice.MaterialChoice(Material.IRON_INGOT));
        recipe.setIngredient('d', new RecipeChoice.MaterialChoice(Material.DIAMOND));
        try {
            Bukkit.addRecipe(recipe);
        } catch (IllegalStateException ex) {
            plugin.getLogger().warning("Could not register the nether_reactor:core recipe: " + ex.getMessage());
        }
    }

    /** Grants the recipe to everyone online who owns a diamond, {@code learn_core}. */
    public void checkAll() {
        if (!plugin.settings().recipeEnabled() || !plugin.settings().recipeUnlockOnDiamond()) {
            return;
        }
        for (Player player : Bukkit.getOnlinePlayers()) {
            check(player);
        }
    }

    /** {@code inventory_changed} with a diamond; only ever granted once per player. */
    public void check(Player player) {
        if (!plugin.settings().recipeEnabled() || !plugin.settings().recipeUnlockOnDiamond()) {
            return;
        }
        if (player.getPersistentDataContainer().has(plugin.keys().recipeUnlocked(), PersistentDataType.BYTE)) {
            return;
        }
        if (!player.getInventory().containsAtLeast(new ItemStack(Material.DIAMOND), 1)) {
            return;
        }
        player.discoverRecipe(plugin.keys().coreRecipe());
        player.getPersistentDataContainer()
                .set(plugin.keys().recipeUnlocked(), PersistentDataType.BYTE, (byte) 1);
    }

    /** No point waiting up to five seconds for a player who joins holding a diamond already. */
    @org.bukkit.event.EventHandler
    public void onJoin(org.bukkit.event.player.PlayerJoinEvent event) {
        check(event.getPlayer());
    }
}
