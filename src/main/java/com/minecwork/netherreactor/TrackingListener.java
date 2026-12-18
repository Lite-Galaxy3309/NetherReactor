package com.minecwork.netherreactor;

import com.destroystokyo.paper.event.entity.EntityAddToWorldEvent;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.world.EntitiesLoadEvent;

/**
 * Re-attaches the plugin to custom blocks that are already in the world.
 *
 * <p>The datapack's blocks <em>are</em> the {@code item_display} entities, so they come back with
 * the chunk automatically. The port stores the same marker in the entity's persistent data, which
 * survives a restart too, and picks the entities up again here.
 */
public final class TrackingListener implements Listener {

    private final NetherReactorPlugin plugin;

    TrackingListener(NetherReactorPlugin plugin) {
        this.plugin = plugin;
    }

    /** Fired for every entity that enters a world, including when a chunk is loaded again. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityAdd(EntityAddToWorldEvent event) {
        if (!plugin.settings().restoreOnLoad()) {
            return;
        }
        if (event.getEntity() instanceof ItemDisplay display) {
            plugin.tracker().track(display);
        }
    }

    /** Paper's per chunk entity load event, a second safety net for the same job. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntitiesLoad(EntitiesLoadEvent event) {
        if (!plugin.settings().restoreOnLoad()) {
            return;
        }
        for (var entity : event.getEntities()) {
            if (entity instanceof ItemDisplay display) {
                plugin.tracker().track(display);
            }
        }
    }
}
