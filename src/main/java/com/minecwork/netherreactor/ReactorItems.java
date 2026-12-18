package com.minecwork.netherreactor;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

/**
 * Builds and recognises the reactor items.
 *
 * <p>The original hands out {@code minecraft:warped_fungus_on_a_stick} carrying an
 * {@code item_model} component plus {@code custom_data:{"nether_reactor:block_id": ...}}. 1.20.1
 * cannot change an item's model or its stack size through components, so the port uses
 * {@link Material#CRYING_OBSIDIAN}:
 *
 * <ul>
 *   <li>it stacks to 64, which is what the original asked for with
 *       {@code "minecraft:max_stack_size":64}, and it has no durability bar,</li>
 *   <li>it has no use action of its own, so right clicking it is free for the plugin,</li>
 *   <li>it is a plain inert block: if the plugin is ever removed, the stacks players are holding
 *       degrade into ordinary crying obsidian rather than into something that can spawn mobs, and
 *       it is the very block the custom blocks are built on,</li>
 *   <li>it is dark obsidian, the material the reactor is made of, so the fallback look without the
 *       resource pack still reads as "nether reactor".</li>
 * </ul>
 *
 * <p>Block identity travels in the item's persistent data, which is 1.20.1's equivalent of the
 * original {@code custom_data}.
 */
public final class ReactorItems {

    /** The item the resource pack hook is written for. */
    public static final Material BASE_ITEM = Material.CRYING_OBSIDIAN;

    private final Keys keys;

    ReactorItems(Keys keys) {
        this.keys = keys;
    }

    /** Creates a stack of the given custom block, the way the original loot tables do. */
    public ItemStack create(CustomBlockType type, ModelVariant variant, int amount) {
        ItemStack stack = new ItemStack(BASE_ITEM, Math.max(1, amount));
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(type.displayName());
        meta.setCustomModelData(type.customModelData(variant));
        meta.getPersistentDataContainer().set(keys.blockId(), PersistentDataType.STRING, type.id());
        stack.setItemMeta(meta);
        return stack;
    }

    /** The single item shown by the {@code item_display} rendering a placed block. */
    public ItemStack createDisplayItem(CustomBlockType type, ModelVariant variant) {
        return create(type, variant, 1);
    }

    /** Resolves the custom block type of a stack, or {@code null} when it is not one of ours. */
    public CustomBlockType typeOf(ItemStack stack) {
        if (stack == null || stack.getType() != BASE_ITEM || !stack.hasItemMeta()) {
            return null;
        }
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) {
            return null;
        }
        String id = meta.getPersistentDataContainer().get(keys.blockId(), PersistentDataType.STRING);
        return CustomBlockType.byId(id);
    }

    /** The model variant a stack currently shows, derived from its custom model data. */
    public ModelVariant variantOf(CustomBlockType type, ItemStack stack) {
        if (type == null || stack == null || !stack.hasItemMeta()) {
            return ModelVariant.BASE;
        }
        ItemMeta meta = stack.getItemMeta();
        if (meta == null || !meta.hasCustomModelData()) {
            return ModelVariant.BASE;
        }
        return type.variantOf(meta.getCustomModelData());
    }
}
