package com.minecwork.netherreactor;

import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ExperienceOrb;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Everything a player can do to a reactor block: placing one, right clicking one, and taking one
 * apart again. This is the plugin's replacement for the datapack's
 * {@code nether_reactor:player/place_trace} ray trace, the {@code interaction} hitbox entity and
 * the {@code block/broken} detection.
 */
public final class CustomBlockListener implements Listener {

    /** {@code #minecraft:axes|hoes|pickaxes|shovels|swords} plus {@code minecraft:trident}. */
    @SuppressWarnings("unchecked")
    private static final Tag<Material>[] TOOL_TAGS = new Tag[]{
            Tag.ITEMS_AXES, Tag.ITEMS_HOES, Tag.ITEMS_PICKAXES, Tag.ITEMS_SHOVELS, Tag.ITEMS_SWORDS};

    private final NetherReactorPlugin plugin;

    /**
     * Tick of the last placement per player. Bukkit can deliver more than one interact event for a
     * single right click; the original only ever saw one "used item" statistic per click, so a
     * duplicate inside the same tick must not place a second block or eat a second item.
     */
    private final Map<UUID, Integer> lastPlacementTick = new HashMap<>();

    CustomBlockListener(NetherReactorPlugin plugin) {
        this.plugin = plugin;
    }

    // ------------------------------------------------------------------
    // placing and activating
    // ------------------------------------------------------------------

    /**
     * {@code nether_reactor:player/place_check} and {@code nether_reactor:block/interacted}.
     *
     * <p>The original detects item use through the
     * {@code minecraft.used:minecraft.warped_fungus_on_a_stick} statistic and hits the placed block
     * through an {@code interaction} entity. Both arrive here as a single
     * {@link PlayerInteractEvent}.
     */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) {
            // The off hand is handled together with the main hand, exactly like place_check does.
            return;
        }
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        Player player = event.getPlayer();
        Block clicked = event.getClickedBlock();

        // 1) nether_reactor:block/interacted - only the core reacts, and only until it started once.
        if (clicked != null) {
            CustomBlock target = plugin.tracker().at(clicked);
            if (target != null && target.type().interactive()) {
                event.setCancelled(true);
                event.setUseInteractedBlock(Event.Result.DENY);
                event.setUseItemInHand(Event.Result.DENY);
                plugin.reaction().activate(target, player);
                return;
            }
            // Never steal a click from a block that has its own right click behaviour unless the
            // player is sneaking, which is the usual convention for custom block items.
            if (clicked.getType().isInteractable() && !player.isSneaking()) {
                return;
            }
        }

        // 2) nether_reactor:player/place_check - main hand first, off hand only when the main hand
        // holds nothing or a tool, matching nether_reactor:player/mainhand_has_use.
        ItemStack main = player.getInventory().getItemInMainHand();
        ItemStack off = player.getInventory().getItemInOffHand();
        ItemStack used;
        EquipmentSlot slot;
        CustomBlockType type = plugin.items().typeOf(main);
        if (type != null) {
            used = main;
            slot = EquipmentSlot.HAND;
        } else if (!mainhandHasUse(main) && (type = plugin.items().typeOf(off)) != null) {
            used = off;
            slot = EquipmentSlot.OFF_HAND;
        } else {
            return;
        }

        Block destination = raycast(player);
        if (destination == null) {
            return;
        }

        int ticksLived = player.getTicksLived();
        Integer previous = lastPlacementTick.put(player.getUniqueId(), ticksLived);
        if (previous != null && previous == ticksLived) {
            return;
        }

        // Consume the click so no vanilla item or block action happens.
        event.setCancelled(true);
        event.setUseInteractedBlock(Event.Result.DENY);
        event.setUseItemInHand(Event.Result.DENY);

        plugin.tracker().place(type, destination, ModelVariant.BASE);

        // nether_reactor:player/place_trace
        if (plugin.settings().placeSound()) {
            player.playSound(player.getLocation(), Sound.BLOCK_STONE_PLACE, SoundCategory.BLOCKS, 1.0F, 1.0F);
        }
        if (player.getGameMode() != GameMode.CREATIVE) {
            if (used.getAmount() <= 1) {
                setHand(player, slot, null);
            } else {
                used.setAmount(used.getAmount() - 1);
                setHand(player, slot, used);
            }
        }
        player.swingHand(slot);
    }

    private static void setHand(Player player, EquipmentSlot slot, ItemStack stack) {
        if (slot == EquipmentSlot.OFF_HAND) {
            player.getInventory().setItemInOffHand(stack);
        } else {
            player.getInventory().setItemInMainHand(stack);
        }
    }

    /**
     * {@code nether_reactor:player/mainhand_has_use}:
     * {@code inverted{any_of[mainhand in #nether_reactor:tools, mainhand count 0]}}.
     */
    private static boolean mainhandHasUse(ItemStack main) {
        if (main == null || main.getType().isAir()) {
            return false;
        }
        if (main.getType() == Material.TRIDENT) {
            return false;
        }
        for (Tag<Material> tag : TOOL_TAGS) {
            if (tag.isTagged(main.getType())) {
                return false;
            }
        }
        return true;
    }

    /**
     * {@code nether_reactor:player/place_trace/0}: walk 500 steps of 0.01 blocks from the eyes,
     * keep the last {@code #minecraft:replaceable} cell and place into it, unless something other
     * than a display, an item, an experience orb or an interaction entity is in the way.
     */
    private Block raycast(Player player) {
        Location eye = player.getEyeLocation();
        World world = eye.getWorld();
        double step = 0.01D;
        int steps = (int) Math.round(plugin.settings().placeDistance() / step);
        if (steps <= 0) {
            return null;
        }
        org.bukkit.util.Vector direction = eye.getDirection();
        double length = direction.length();
        if (length < 1.0E-6D) {
            return null;
        }
        double stepX = direction.getX() / length * step;
        double stepY = direction.getY() / length * step;
        double stepZ = direction.getZ() / length * step;

        double x = eye.getX();
        double y = eye.getY();
        double z = eye.getZ();
        Block last = null;
        for (int i = 0; i < steps; i++) {
            x += stepX;
            y += stepY;
            z += stepZ;
            Block candidate = world.getBlockAt((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));
            if (!isReplaceable(candidate)) {
                break;
            }
            last = candidate;
        }
        if (last == null) {
            return null;
        }
        return isOccupied(last, player) ? null : last;
    }

    /** {@code #minecraft:replaceable} plus air. */
    private static boolean isReplaceable(Block block) {
        Material material = block.getType();
        return material.isAir() || Tag.REPLACEABLE.isTagged(material);
    }

    /** {@code type=!#nether_reactor:raytrace_ignores,tag=!nether_reactor__raytracer}. */
    private static boolean isOccupied(Block block, Player placer) {
        for (Entity entity : block.getWorld().getNearbyEntities(block.getBoundingBox())) {
            if (entity.getUniqueId().equals(placer.getUniqueId())) {
                continue;
            }
            if (entity instanceof Item || entity instanceof ExperienceOrb
                    || entity instanceof Interaction || entity instanceof Display) {
                continue;
            }
            return true;
        }
        return false;
    }

    // ------------------------------------------------------------------
    // breaking
    // ------------------------------------------------------------------

    /**
     * {@code nether_reactor:block/broken}. The original lets the base block break first and then
     * kills whatever dropped in the cell; if anything did drop, the custom item is spawned in its
     * place - which is why a reactor core broken without silk touch (a spawner drops nothing)
     * yields nothing at all, while glowing obsidian always comes back.
     */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        CustomBlock target = plugin.tracker().at(block);
        if (target == null) {
            return;
        }
        Player player = event.getPlayer();
        boolean wouldDrop = player.getGameMode() != GameMode.CREATIVE
                && !block.getDrops(player.getInventory().getItemInMainHand()).isEmpty();

        event.setCancelled(true);
        ReactionEngine.killContents(block);
        plugin.reaction().destroy(target, wouldDrop);
    }

    /** Explosions never produce drops, so the custom item is not restored either. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        destroyAll(event.blockList());
    }

    /** Same for block explosions (beds, respawn anchors, ...). */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        destroyAll(event.blockList());
    }

    private void destroyAll(List<Block> blocks) {
        for (Block block : blocks) {
            CustomBlock target = plugin.tracker().at(block);
            if (target != null) {
                plugin.reaction().destroy(target, false);
            }
        }
    }

    /** Keeps {@link #lastPlacementTick} bounded by the number of players who ever placed a block. */
    @EventHandler
    public void onQuit(org.bukkit.event.player.PlayerQuitEvent event) {
        lastPlacementTick.remove(event.getPlayer().getUniqueId());
    }
}
