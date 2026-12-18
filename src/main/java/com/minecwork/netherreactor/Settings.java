package com.minecwork.netherreactor;

import org.bukkit.configuration.file.FileConfiguration;

/** Immutable snapshot of {@code config.yml}; rebuilt by {@code /netherreactor reload}. */
public final class Settings {

    /** Where a {@code nether_reactor:message} line ends up, {@code storage nether_reactor:warn loc}. */
    public enum MessageLocation {
        ACTIONBAR,
        TITLE,
        CHAT;

        static MessageLocation parse(String raw) {
            if (raw != null) {
                for (MessageLocation value : values()) {
                    if (value.name().equalsIgnoreCase(raw.trim())) {
                        return value;
                    }
                }
            }
            return ACTIONBAR;
        }
    }

    private final MessageLocation messageLocation;
    private final boolean placeSound;
    private final double placeDistance;
    private final boolean spireEnabled;
    private final double decayChance;
    private final boolean spawnItems;
    private final boolean spawnMobs;
    private final boolean infiniteNight;
    private final boolean recipeEnabled;
    private final boolean recipeUnlockOnDiamond;
    private final boolean restoreOnLoad;
    private final boolean debug;

    private Settings(FileConfiguration config) {
        this.messageLocation = MessageLocation.parse(config.getString("message-location", "actionbar"));
        this.placeSound = config.getBoolean("place-sound", true);
        this.placeDistance = clamp(config.getDouble("place-distance", 5.0D), 0.5D, 64.0D);
        this.spireEnabled = config.getBoolean("spire.enabled", true);
        this.decayChance = clamp(config.getDouble("spire.decay-chance", 0.25D), 0.0D, 1.0D);
        this.spawnItems = config.getBoolean("reaction.spawn-items", true);
        this.spawnMobs = config.getBoolean("reaction.spawn-mobs", true);
        this.infiniteNight = config.getBoolean("infinite-night.enabled", true);
        this.recipeEnabled = config.getBoolean("recipe.enabled", true);
        this.recipeUnlockOnDiamond = config.getBoolean("recipe.unlock-on-diamond", true);
        this.restoreOnLoad = config.getBoolean("persistence.restore-on-load", true);
        this.debug = config.getBoolean("debug", false);
    }

    /** Reads the current configuration file. */
    public static Settings load(FileConfiguration config) {
        return new Settings(config);
    }

    private static double clamp(double value, double min, double max) {
        return value < min ? min : (value > max ? max : value);
    }

    public MessageLocation messageLocation() {
        return messageLocation;
    }

    public boolean placeSound() {
        return placeSound;
    }

    /** Ray trace reach in blocks; the original's 500 steps of 0.01 blocks equal 5.0. */
    public double placeDistance() {
        return placeDistance;
    }

    public boolean spireEnabled() {
        return spireEnabled;
    }

    public double decayChance() {
        return decayChance;
    }

    public boolean spawnItems() {
        return spawnItems;
    }

    public boolean spawnMobs() {
        return spawnMobs;
    }

    public boolean infiniteNight() {
        return infiniteNight;
    }

    public boolean recipeEnabled() {
        return recipeEnabled;
    }

    public boolean recipeUnlockOnDiamond() {
        return recipeUnlockOnDiamond;
    }

    public boolean restoreOnLoad() {
        return restoreOnLoad;
    }

    public boolean debug() {
        return debug;
    }
}
