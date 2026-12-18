package com.minecwork.netherreactor;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;

/**
 * Every string the original datapack sends through {@code nether_reactor:message}.
 *
 * <p>The datapack passes real translate components, e.g.
 * {@code {translate:block.nether_reactor.core.active,fallback:"Active!",color:yellow}}. The port
 * sends the same translate keys with the same {@code fallback} text, so the wording comes from the
 * shipped resource pack whenever it is installed (all fifteen languages of the original are
 * included) and degrades to the original English fallback when it is not.
 */
public final class Messages {

    public static final String KEY_TITLE = "block.nether_reactor.title";
    public static final String KEY_CORE = "block.nether_reactor.core";
    public static final String KEY_GLOWING_OBSIDIAN = "block.nether_reactor.glowing_obsidian";
    public static final String KEY_TOO_LOW = "block.nether_reactor.core.tooLow";
    public static final String KEY_TOO_HIGH = "block.nether_reactor.core.tooHigh";
    public static final String KEY_WRONG_PATTERN = "block.nether_reactor.core.wrongPattern";
    public static final String KEY_ACTIVE = "block.nether_reactor.core.active";

    private Messages() {
    }

    /** The boss bar title, {@code block.nether_reactor.title}. */
    public static Component title() {
        return translatable(KEY_TITLE, "Nether Reactor", null);
    }

    /** The item name of the reactor core, {@code block.nether_reactor.core}. */
    public static Component core() {
        return translatable(KEY_CORE, "Nether Reactor Core", null);
    }

    /**
     * The item name of glowing obsidian. The original marks it {@code rarity:uncommon}, which 1.20.1
     * cannot express through {@code ItemMeta}, so the yellow rarity colour is applied directly.
     */
    public static Component glowingObsidian() {
        return translatable(KEY_GLOWING_OBSIDIAN, "Glowing Obsidian", NamedTextColor.YELLOW);
    }

    /** {@code activation_check/0} - "The Nether reactor needs to be built higher up." */
    public static Component tooLow() {
        return translatable(KEY_TOO_LOW, "The Nether reactor needs to be built higher up.", null);
    }

    /** {@code activation_check/1} - "The Nether reactor needs to be built lower down." */
    public static Component tooHigh() {
        return translatable(KEY_TOO_HIGH, "The Nether reactor needs to be built lower down.", null);
    }

    /** {@code activation_check/2} - "Not the correct pattern!" */
    public static Component wrongPattern() {
        return translatable(KEY_WRONG_PATTERN, "Not the correct pattern!", null);
    }

    /** {@code core/start} - "Active!", coloured yellow like the original component. */
    public static Component active() {
        return translatable(KEY_ACTIVE, "Active!", NamedTextColor.YELLOW);
    }

    private static Component translatable(String key, String fallback, TextColor color) {
        Component component = Component.translatable(key).fallback(fallback);
        return color == null ? component : component.color(color);
    }
}
