package com.minecwork.netherreactor;

import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.List;

/**
 * NetherReactor - the early-MCPE Nether Reactor, ported to Paper 1.20.1.
 *
 * <p>This is a port of DVdo's Minecraft 1.21.5 datapack <em>The Nether Reactor</em> and its
 * resource pack, not a rewrite: every function of the datapack has a named counterpart here so the
 * behaviour can be compared line by line. The mapping is documented in {@code README.md}; the short
 * version is:
 *
 * <table>
 *   <caption>Datapack to plugin</caption>
 *   <tr><td>{@code nether_reactor:tick}</td><td>{@link ReactionEngine#tick()}</td></tr>
 *   <tr><td>{@code nether_reactor:init}</td><td>custom block registry + {@link RecipeService}</td></tr>
 *   <tr><td>{@code nether_reactor:block/*}</td><td>{@link BlockTracker}, {@link CustomBlockListener}</td></tr>
 *   <tr><td>{@code nether_reactor:player/*}</td><td>{@link CustomBlockListener}</td></tr>
 *   <tr><td>{@code nether_reactor:core/*}</td><td>{@link ReactionEngine}</td></tr>
 *   <tr><td>{@code nether_reactor:spire}, {@code decay_spire}</td><td>{@link SpireBuilder}</td></tr>
 *   <tr><td>{@code nether_reactor:infinite_night}</td><td>{@link NightCycle}</td></tr>
 *   <tr><td>{@code nether_reactor:rewards}</td><td>{@link Rewards}</td></tr>
 * </table>
 */
public final class NetherReactorPlugin extends JavaPlugin {

    private Keys keys;
    private Settings settings;
    private ReactorItems items;
    private BlockTracker tracker;
    private ReactionEngine reaction;
    private SpireBuilder spire;
    private NightCycle nightCycle;
    private RecipeService recipes;
    private List<String> bundledPackFiles = new ArrayList<>();
    private int tickTask = -1;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        keys = new Keys(this);
        settings = Settings.load(getConfig());
        items = new ReactorItems(keys);
        tracker = new BlockTracker(this, items);
        reaction = new ReactionEngine(this);
        spire = new SpireBuilder(this);
        nightCycle = new NightCycle(this);
        recipes = new RecipeService(this);
        bundledPackFiles = ReactorCommand.readManifest(this);

        getServer().getPluginManager().registerEvents(new CustomBlockListener(this), this);
        getServer().getPluginManager().registerEvents(new TrackingListener(this), this);
        getServer().getPluginManager().registerEvents(recipes, this);

        PluginCommand command = getCommand("netherreactor");
        if (command != null) {
            ReactorCommand executor = new ReactorCommand(this);
            command.setExecutor(executor);
            command.setTabCompleter(executor);
        } else {
            getLogger().warning("Command 'netherreactor' is missing from plugin.yml");
        }

        recipes.enable();
        startTicking();

        int restored = 0;
        if (settings.restoreOnLoad()) {
            restored = tracker.restoreLoaded();
            nightCycle.tick();
        }

        getLogger().info("NetherReactor enabled - spire template " + spire.templateSize()
                + " blocks, " + spire.decaySize() + " decay rolls, " + restored + " block(s) restored.");
    }

    @Override
    public void onDisable() {
        if (tickTask != -1) {
            Bukkit.getScheduler().cancelTask(tickTask);
            tickTask = -1;
        }
        if (recipes != null) {
            recipes.disable();
        }
        getLogger().info("NetherReactor disabled.");
    }

    /** Starts (or restarts) the one tick task that drives {@code nether_reactor:tick}. */
    private void startTicking() {
        if (tickTask != -1) {
            Bukkit.getScheduler().cancelTask(tickTask);
        }
        tickTask = Bukkit.getScheduler().runTaskTimer(this, reaction::tick, 1L, 1L).getTaskId();
    }

    /** Re-reads {@code config.yml}; everything that is not a running reaction picks it up at once. */
    public void reloadSettings() {
        reloadConfig();
        settings = Settings.load(getConfig());
        recipes.disable();
        recipes.enable();
    }

    public Keys keys() {
        return keys;
    }

    public Settings settings() {
        return settings;
    }

    public ReactorItems items() {
        return items;
    }

    public BlockTracker tracker() {
        return tracker;
    }

    public ReactionEngine reaction() {
        return reaction;
    }

    public SpireBuilder spire() {
        return spire;
    }

    public NightCycle nightCycle() {
        return nightCycle;
    }

    public RecipeService recipes() {
        return recipes;
    }

    /** Paths of the resource pack files bundled in the jar, see {@code /netherreactor pack}. */
    public List<String> bundledPackFiles() {
        return bundledPackFiles;
    }
}
