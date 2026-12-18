package com.minecwork.netherreactor;

/**
 * The three states the reactor core model can be in.
 *
 * <p>The original stores a string list in
 * {@code item.components."minecraft:custom_model_data".strings}, which the 1.21.5 item definition
 * turns into a model choice:
 *
 * <ul>
 *   <li>{@code nether_reactor:core/start} sets {@code [active]},</li>
 *   <li>{@code nether_reactor:core/end} sets {@code [dead]},</li>
 *   <li>anything else - a freshly placed or broken block - falls back to {@code BASE}.</li>
 * </ul>
 */
public enum ModelVariant {

    BASE,
    ACTIVE,
    DEAD;

    /** Parses a stored variant name, falling back to {@link #BASE}. */
    public static ModelVariant byName(String name) {
        if (name != null) {
            for (ModelVariant variant : values()) {
                if (variant.name().equals(name)) {
                    return variant;
                }
            }
        }
        return BASE;
    }
}
