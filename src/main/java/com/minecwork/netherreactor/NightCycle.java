package com.minecwork.netherreactor;

import org.bukkit.Bukkit;
import org.bukkit.GameRule;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.logging.Level;

/**
 * {@code nether_reactor:infinite_night} and its two companions, kept exactly as the original
 * implements them - including the fact that the night stays frozen afterwards.
 *
 * <pre>
 * infinite_night:
 *   execute store result score daytime nether_reactor run time query daytime
 *   execute if score daytime matches 18000.. if score daytime matches ..18149 run function infinite_night/0
 *   execute if score daytime matches ..17999 run time add 100
 *   execute if score daytime matches 18150.. run time add 100
 *
 * infinite_night/0:
 *   execute unless data storage nether_reactor:night hadCycle
 *     store result storage nether_reactor:night hadCycle int 1 run gamerule doDaylightCycle
 *   gamerule doDaylightCycle false
 *
 * remove_infinite_night:
 *   execute if data storage nether_reactor:night {hadCycle:1} run gamerule doDaylightCycle true
 *   data remove storage nether_reactor:night hadCycle
 *   data remove storage nether_reactor:night enabled
 * </pre>
 *
 * <p>So: while a reactor runs in the overworld the day is fast-forwarded by 100 ticks per tick
 * until daytime lands inside 18000..18149, and there {@code doDaylightCycle} is switched off and
 * left off. The only thing that ever restores it is a reactor reaching step 920 while no other
 * reactor is still running - {@code nether_reactor:core/end}. Breaking a running reactor leaves the
 * world frozen at midnight, which is the early-MCPE behaviour this is meant to reproduce, so the
 * plugin does not "fix" it.
 *
 * <p>The datapack keeps {@code enabled} and {@code hadCycle} in {@code command_storage}, which is
 * persisted to disk; the port keeps them in {@code state.yml}.
 */
final class NightCycle {

    private final NetherReactorPlugin plugin;
    private final File stateFile;

    private boolean enabled;
    /** The {@code hadCycle} storage entry, {@code null} while it has not been stored yet. */
    private Integer hadCycle;

    NightCycle(NetherReactorPlugin plugin) {
        this.plugin = plugin;
        this.stateFile = new File(plugin.getDataFolder(), "state.yml");
        load();
    }

    /** {@code data modify storage nether_reactor:night enabled set value 1}. */
    void enable() {
        if (!plugin.settings().infiniteNight() || enabled) {
            return;
        }
        enabled = true;
        save();
        if (plugin.settings().debug()) {
            plugin.getLogger().info("Infinite night enabled");
        }
    }

    boolean isEnabled() {
        return enabled;
    }

    /** {@code remove_infinite_night}. */
    void disable() {
        if (!enabled && hadCycle == null) {
            return;
        }
        World overworld = overworld();
        if (overworld != null && hadCycle != null && hadCycle == 1) {
            overworld.setGameRule(GameRule.DO_DAYLIGHT_CYCLE, Boolean.TRUE);
        }
        enabled = false;
        hadCycle = null;
        save();
        if (plugin.settings().debug()) {
            plugin.getLogger().info("Infinite night disabled");
        }
    }

    /** {@code nether_reactor:infinite_night}, called once per server tick. */
    void tick() {
        if (!enabled) {
            return;
        }
        World world = overworld();
        if (world == null) {
            return;
        }
        // "time query daytime", i.e. dayTime % 24000.
        long daytime = world.getTime();
        if (daytime >= 18000L && daytime <= 18149L) {
            if (hadCycle == null) {
                Boolean current = world.getGameRuleValue(GameRule.DO_DAYLIGHT_CYCLE);
                hadCycle = current != null && current ? 1 : 0;
                save();
            }
            world.setGameRule(GameRule.DO_DAYLIGHT_CYCLE, Boolean.FALSE);
            return;
        }
        if (daytime <= 17999L || daytime >= 18150L) {
            world.setFullTime(world.getFullTime() + 100L);
        }
    }

    private World overworld() {
        for (World world : Bukkit.getWorlds()) {
            if (world.getEnvironment() == World.Environment.NORMAL) {
                return world;
            }
        }
        return null;
    }

    private void load() {
        if (!stateFile.isFile()) {
            return;
        }
        YamlConfiguration state = YamlConfiguration.loadConfiguration(stateFile);
        enabled = state.getBoolean("night.enabled", false);
        if (state.isSet("night.had-cycle")) {
            hadCycle = state.getInt("night.had-cycle");
        }
    }

    private void save() {
        YamlConfiguration state = new YamlConfiguration();
        state.set("night.enabled", enabled);
        state.set("night.had-cycle", hadCycle);
        try {
            if (!plugin.getDataFolder().isDirectory() && !plugin.getDataFolder().mkdirs()) {
                plugin.getLogger().warning("Could not create " + plugin.getDataFolder());
                return;
            }
            state.save(stateFile);
        } catch (IOException ex) {
            plugin.getLogger().log(Level.WARNING, "Could not save " + stateFile, ex);
        }
    }
}
