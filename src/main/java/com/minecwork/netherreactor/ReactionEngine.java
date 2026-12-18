package com.minecwork.netherreactor;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ExperienceOrb;
import org.bukkit.entity.Item;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.PigZombie;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * The behaviour of a placed custom block: {@code nether_reactor:tick},
 * {@code nether_reactor:block/tick}, {@code nether_reactor:block/broken},
 * {@code nether_reactor:block/interacted} and the whole 920 tick
 * {@code nether_reactor:core/reaction} state machine.
 */
public final class ReactionEngine {

    /** {@code #nether_reactor:reactor_base}. */
    private static final Set<Material> REACTOR_BASE = EnumSet.of(
            Material.COBBLESTONE, Material.COBBLED_DEEPSLATE, Material.BLACKSTONE);

    private static final int[][] GOLD_CORNERS = {{-1, -1, -1}, {-1, -1, 1}, {1, -1, -1}, {1, -1, 1}};
    private static final int[][] BOTTOM_PLUS = {{0, -1, 0}, {-1, -1, 0}, {0, -1, -1}, {1, -1, 0}, {0, -1, 1}};
    private static final int[][] TOP_PLUS = {{0, 1, 0}, {-1, 1, 0}, {0, 1, -1}, {1, 1, 0}, {0, 1, 1}};
    private static final int[][] MIDDLE_CORNERS = {{-1, 0, -1}, {-1, 0, 1}, {1, 0, -1}, {1, 0, 1}};
    private static final int[][] MIDDLE_SIDES = {{-1, 0, 0}, {0, 0, -1}, {1, 0, 0}, {0, 0, 1}};
    private static final int[][] UPPER_CORNERS = {{-1, 1, -1}, {-1, 1, 1}, {1, 1, -1}, {1, 1, 1}};

    private final NetherReactorPlugin plugin;

    ReactionEngine(NetherReactorPlugin plugin) {
        this.plugin = plugin;
    }

    // ------------------------------------------------------------------
    // nether_reactor:tick
    // ------------------------------------------------------------------

    /** Runs once per server tick, the plugin's {@code #minecraft:tick} function tag. */
    public void tick() {
        for (CustomBlock block : plugin.tracker().blocks()) {
            tickBlock(block);
        }
        plugin.nightCycle().tick();
    }

    /** {@code nether_reactor:block/tick} followed by {@code nether_reactor:core/reaction}. */
    private void tickBlock(CustomBlock block) {
        ItemDisplay display = block.display();
        if (display == null) {
            // block/tick kills the display once the base block is gone; a display that vanished
            // some other way simply stops rendering, exactly like a killed item_display does.
            plugin.tracker().forget(block);
            return;
        }
        World world = display.getWorld();
        if (!world.isChunkLoaded(block.x() >> 4, block.z() >> 4)) {
            return;
        }
        Block base = block.block();
        if (base == null) {
            return;
        }
        if (base.getType().isAir()) {
            // execute if block ~ ~ ~ #minecraft:air run function nether_reactor:block/broken
            int killed = killContents(base);
            destroy(block, killed >= 1);
            return;
        }
        if (block.reacting()) {
            advance(block, base);
        }
    }

    // ------------------------------------------------------------------
    // nether_reactor:block/broken
    // ------------------------------------------------------------------

    /**
     * {@code nether_reactor:block/broken}: clears whatever is lying in the block, drops the custom
     * item when something would have dropped, takes the boss bar down and removes the real block
     * together with its renderer.
     *
     * <p>Note that this deliberately does <em>not</em> touch {@code nether_reactor:night}: the
     * original only ever restores the daylight cycle from {@code core/end}.
     */
    public void destroy(CustomBlock block, boolean dropItem) {
        if (dropItem) {
            drop(block);
        }
        if (block.type() == CustomBlockType.NETHER_REACTOR_CORE) {
            removeBossBar(block);
        }
        if (plugin.settings().debug()) {
            plugin.getLogger().info("Removing " + block + (dropItem ? " (dropping the item)" : ""));
        }
        Block base = block.block();
        plugin.tracker().destroyDisplay(block);

        // block/broken runs *after* the real block is gone, which holds for the display tick path
        // (it only fires once the cell is air). The BlockBreakEvent path cancels the vanilla break
        // instead, so the real block is still standing and has to be taken down here - otherwise a
        // bare base block, and with it a breakable piece of the reactor, is left behind.
        if (base != null && !base.getType().isAir()) {
            base.setType(Material.AIR, false);
        }
    }

    private void drop(CustomBlock block) {
        World world = block.world();
        if (world == null) {
            return;
        }
        Location centre = new Location(world, block.x() + 0.5D, block.y() + 0.5D, block.z() + 0.5D);
        world.dropItem(centre, plugin.items().create(block.type(), ModelVariant.BASE, 1));
    }

    /** The two {@code kill @e[...,dx=0,dy=0,dz=0]} calls of {@code block/broken}. */
    static int killContents(Block block) {
        int killed = 0;
        for (Entity entity : block.getWorld().getNearbyEntities(block.getBoundingBox())) {
            if (entity instanceof Item || entity instanceof ExperienceOrb) {
                entity.remove();
                killed++;
            }
        }
        return killed;
    }

    // ------------------------------------------------------------------
    // nether_reactor:block/interacted -> core/activation_check
    // ------------------------------------------------------------------

    /**
     * {@code nether_reactor:block/interacted}. Only answers while the core still carries the
     * {@code data."nether_reactor:interact"} flag: {@code core/start} removes it, so a core can be
     * activated exactly once until it is broken and placed again.
     */
    public void activate(CustomBlock block, Player player) {
        if (block.type() != CustomBlockType.NETHER_REACTOR_CORE || block.variant() != ModelVariant.BASE) {
            return;
        }
        Block core = block.block();
        if (core == null) {
            return;
        }
        // activation_check first runs positioned ~ ~-8 ~ and ~ ~30 ~ through
        // nether_reactor:is_void. That function ends in "return fail" on both of its branches, so
        // neither check can ever succeed and the "too low" / "too high" warnings are unreachable
        // in the released datapack. The port keeps that behaviour rather than inventing a height
        // rule the original does not actually apply.
        if (!structureCheck(core)) {
            message(player, Messages.wrongPattern());
            return;
        }
        start(block, core, player);
    }

    /** {@code nether_reactor:core/structure_check}. */
    private boolean structureCheck(Block core) {
        // 4 gold corners
        for (int[] offset : GOLD_CORNERS) {
            if (core.getRelative(offset[0], offset[1], offset[2]).getType() != Material.GOLD_BLOCK) {
                return false;
            }
        }
        // cobblestone plus, top and bottom
        for (int[] offset : BOTTOM_PLUS) {
            if (!isReactorBase(core, offset)) {
                return false;
            }
        }
        for (int[] offset : TOP_PLUS) {
            if (!isReactorBase(core, offset)) {
                return false;
            }
        }
        // 4 cobblestone corners on the core's own layer
        for (int[] offset : MIDDLE_CORNERS) {
            if (!isReactorBase(core, offset)) {
                return false;
            }
        }
        // 4 air sides
        for (int[] offset : MIDDLE_SIDES) {
            if (!core.getRelative(offset[0], offset[1], offset[2]).getType().isAir()) {
                return false;
            }
        }
        // 4 air corners above
        for (int[] offset : UPPER_CORNERS) {
            if (!core.getRelative(offset[0], offset[1], offset[2]).getType().isAir()) {
                return false;
            }
        }
        return true;
    }

    private static boolean isReactorBase(Block core, int[] offset) {
        return REACTOR_BASE.contains(core.getRelative(offset[0], offset[1], offset[2]).getType());
    }

    /** {@code nether_reactor:core/start}. */
    private void start(CustomBlock block, Block core, Player player) {
        plugin.tracker().writeVariant(block, ModelVariant.ACTIVE);
        message(player, Messages.active());
        ensureBossBar(block);
        plugin.tracker().writeStep(block, 0);
        if (core.getWorld().getEnvironment() == World.Environment.NORMAL) {
            plugin.nightCycle().enable();
        }
        plugin.spire().build(core);
    }

    /**
     * Starts a reactor without running {@code nether_reactor:core/structure_check}, for
     * {@code /netherreactor activate}. Used to build reactors the pattern check does not cover, for
     * example inside a spawn area that was rebuilt by hand.
     *
     * @return {@code false} when the block is not an idle reactor core
     */
    public boolean forceStart(CustomBlock block) {
        if (block.type() != CustomBlockType.NETHER_REACTOR_CORE || block.reacting()) {
            return false;
        }
        Block core = block.block();
        if (core == null) {
            return false;
        }
        start(block, core, null);
        return true;
    }

    // ------------------------------------------------------------------
    // nether_reactor:core/reaction
    // ------------------------------------------------------------------

    /** One step of {@code nether_reactor:core/reaction}. */
    private void advance(CustomBlock block, Block core) {
        int step = block.step() + 1;
        plugin.tracker().writeStep(block, step);

        updateBossBar(block, core);
        angerPiglins(core);

        // # Reaction steps
        switch (step) {
            case 40:
                // glowing obsidian replacing cobblestone
                placeAll(core, BOTTOM_PLUS);
                return;
            case 60:
                placeAll(core, MIDDLE_CORNERS);
                return;
            case 80:
                placeAll(core, TOP_PLUS);
                return;
            case 140:
                // gold is replaced
                placeAll(core, GOLD_CORNERS);
                return;
            case 200:
            case 260:
            case 400:
                spawnItems(core, 15);
                spawnMobs(core, 2);
                return;
            case 440:
                spawnItems(core, random(0, 35));
                spawnMobs(core, 1);
                return;
            case 500:
                spawnItems(core, random(0, 40));
                spawnMobs(core, 1);
                return;
            case 600:
                spawnItems(core, random(0, 32));
                return;
            case 680:
                spawnItems(core, random(0, 20));
                return;
            case 720:
                spawnItems(core, random(0, 24));
                return;
            case 760:
                spawnItems(core, random(0, 36));
                return;
            case 800:
                spawnItems(core, random(0, 20));
                return;
            case 860:
                // burning out of obsidian
                clearLayer(core, 1);
                fillLayer(core, 1);
                return;
            case 880:
                clearRing(core, 0);
                fillRing(core, 0);
                return;
            case 900:
                clearLayer(core, -1);
                fillLayer(core, -1);
                return;
            default:
                break;
        }
        // # end of reaction
        if (step >= CustomBlock.REACTION_LENGTH) {
            end(block, core);
        }
    }

    /** {@code nether_reactor:core/end}. */
    private void end(CustomBlock block, Block core) {
        plugin.tracker().writeStep(block, -1);
        plugin.tracker().writeVariant(block, ModelVariant.DEAD);
        removeBossBar(block);

        if (core.getWorld().getEnvironment() == World.Environment.NORMAL && !anyOtherReactorRunning(block)) {
            plugin.nightCycle().disable();
        }

        // # structure changes
        fillLayer(core, 1);
        fillRing(core, 0);
        fillLayer(core, -1);
        plugin.spire().decay(core);
    }

    /** Aborts every running reaction, used by {@code /netherreactor stop}. */
    public int stopAll() {
        int stopped = 0;
        for (CustomBlock block : plugin.tracker().blocks()) {
            if (block.reacting()) {
                plugin.tracker().writeStep(block, -1);
                removeBossBar(block);
                stopped++;
            }
        }
        return stopped;
    }

    private boolean anyOtherReactorRunning(CustomBlock self) {
        for (CustomBlock candidate : plugin.tracker().blocks()) {
            if (candidate != self && candidate.reacting()) {
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------
    // reaction helpers
    // ------------------------------------------------------------------

    private void placeAll(Block core, int[][] offsets) {
        for (int[] offset : offsets) {
            plugin.tracker().place(CustomBlockType.GLOWING_OBSIDIAN,
                    core.getRelative(offset[0], offset[1], offset[2]), ModelVariant.BASE);
        }
    }

    /** The nine cells of the 3x3 layer {@code dy} blocks above/below the core. */
    private void clearLayer(Block core, int dy) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                plugin.tracker().removeBlockAt(core.getRelative(dx, dy, dz));
            }
        }
    }

    private void fillLayer(Block core, int dy) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                setObsidian(core.getRelative(dx, dy, dz));
            }
        }
    }

    /** The eight cells around the core on its own layer; the core itself is left alone. */
    private void clearRing(Block core, int dy) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) {
                    continue;
                }
                plugin.tracker().removeBlockAt(core.getRelative(dx, dy, dz));
            }
        }
    }

    private void fillRing(Block core, int dy) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) {
                    continue;
                }
                setObsidian(core.getRelative(dx, dy, dz));
            }
        }
    }

    /**
     * {@code fill ... minecraft:obsidian} / {@code setblock ~ ~ ~ minecraft:obsidian}.
     *
     * <p>The original pastes the obsidian straight over anything standing there, which would leave
     * a custom block's renderer floating in place. Any tracked block is taken down first so the
     * result is the obsidian shell the datapack intends.
     */
    private void setObsidian(Block block) {
        CustomBlock existing = plugin.tracker().at(block);
        if (existing != null) {
            plugin.tracker().destroyDisplay(existing);
        }
        block.setType(Material.OBSIDIAN, false);
    }

    /** {@code nether_reactor:core/spawn_items}. */
    private void spawnItems(Block core, int drops) {
        if (!plugin.settings().spawnItems() || drops <= 0) {
            return;
        }
        World world = core.getWorld();
        for (int i = 0; i < drops; i++) {
            Rewards.spawn(world, randomSpot(core, world));
        }
    }

    /** {@code nether_reactor:core/spawn_mobs}. */
    private void spawnMobs(Block core, int mobCap) {
        if (!plugin.settings().spawnMobs()) {
            return;
        }
        int mobCount = countPiglins(core);
        int remaining = mobCap;
        while (mobCount <= 2 && remaining >= 1) {
            spawnMob(core);
            mobCount++;
            remaining--;
        }
    }

    private int countPiglins(Block core) {
        int count = 0;
        for (Entity entity : core.getWorld().getNearbyEntities(reactionBox(core))) {
            if (entity instanceof PigZombie) {
                count++;
            }
        }
        return count;
    }

    /** {@code nether_reactor:core/spawn_mob}. */
    private void spawnMob(Block core) {
        World world = core.getWorld();
        world.spawn(randomSpot(core, world), PigZombie.class,
                pig -> pig.getEquipment().setItemInMainHand(new ItemStack(Material.GOLDEN_SWORD)));
    }

    /**
     * {@code nether_reactor:core/random_spot}: a distance of 3 to 7 blocks in half block steps,
     * at a random angle in 5 degree steps, one block below the core.
     */
    private Location randomSpot(Block core, World world) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        double radius = (random.nextInt(7, 16) - 1) * 0.5D;
        double yaw = random.nextInt(1, 73) * 5.0D;
        double radians = Math.toRadians(yaw);
        double directionX = -Math.sin(radians);
        double directionZ = Math.cos(radians);
        return new Location(world,
                core.getX() + directionX * radius,
                core.getY() - 1.0D,
                core.getZ() + directionZ * radius);
    }

    private static int random(int minInclusive, int maxInclusive) {
        return ThreadLocalRandom.current().nextInt(minInclusive, maxInclusive + 1);
    }

    /**
     * The {@code @a[dx=14,dy=3,dz=14]} volume the boss bar and the piglin sweep use, anchored at
     * {@code positioned ~-7.5 ~-1 ~-7.5} relative to the core block.
     */
    private static BoundingBox reactionBox(Block core) {
        return BoundingBox.of(
                new Vector(core.getX() - 7.5D, core.getY() - 1.0D, core.getZ() - 7.5D),
                new Vector(core.getX() + 6.5D, core.getY() + 2.0D, core.getZ() + 6.5D));
    }

    /** {@code nether_reactor:anger}, applied to every zombified piglin of the reactor's volume. */
    private void angerPiglins(Block core) {
        World world = core.getWorld();
        for (Entity entity : world.getNearbyEntities(reactionBox(core))) {
            if (!(entity instanceof PigZombie pig)) {
                continue;
            }
            // execute unless data entity @s AngryAt
            if (pig.getTarget() != null) {
                continue;
            }
            Player nearest = null;
            double best = Double.MAX_VALUE;
            for (Player player : world.getPlayers()) {
                GameMode mode = player.getGameMode();
                if (mode == GameMode.CREATIVE || mode == GameMode.SPECTATOR) {
                    continue;
                }
                double distance = player.getLocation().distanceSquared(pig.getLocation());
                if (distance <= 16.0D && distance < best) {
                    best = distance;
                    nearest = player;
                }
            }
            if (nearest == null) {
                continue;
            }
            // data modify entity @s AngerTime set value 50 / AngryAt set from @p
            pig.setAnger(50);
            pig.setAngry(true);
            pig.setTarget(nearest);
        }
    }

    // ------------------------------------------------------------------
    // boss bar
    // ------------------------------------------------------------------

    private void ensureBossBar(CustomBlock block) {
        if (block.bossBar() != null) {
            return;
        }
        // bossbar add <id> {translate: block.nether_reactor.title} / color blue / max 920
        block.setBossBar(BossBar.bossBar(Messages.title(), 0.0F, BossBar.Color.BLUE, BossBar.Overlay.PROGRESS));
    }

    /** {@code nether_reactor:core/remove_bossbar}. */
    private void removeBossBar(CustomBlock block) {
        BossBar bar = block.bossBar();
        if (bar == null) {
            return;
        }
        for (UUID id : new HashSet<>(block.bossBarViewers())) {
            Player player = Bukkit.getPlayer(id);
            if (player != null) {
                player.hideBossBar(bar);
            }
        }
        block.bossBarViewers().clear();
        block.setBossBar(null);
    }

    /** {@code nether_reactor:core/reaction/0}, the per tick boss bar refresh. */
    private void updateBossBar(CustomBlock block, Block core) {
        ensureBossBar(block);
        BossBar bar = block.bossBar();
        if (bar == null) {
            return;
        }
        int step = block.step();
        bar.progress(Math.min(1.0F, Math.max(0.0F, step / (float) CustomBlock.REACTION_LENGTH)));
        // reaction/5/0 sets red, reaction/15/0 sets purple; blue until then.
        bar.color(step >= 860 ? BossBar.Color.PURPLE
                : step >= 200 ? BossBar.Color.RED
                : BossBar.Color.BLUE);

        World world = core.getWorld();
        BoundingBox box = reactionBox(core);
        Set<UUID> current = new HashSet<>();
        for (Player player : world.getPlayers()) {
            if (box.contains(player.getLocation().toVector())) {
                current.add(player.getUniqueId());
            }
        }
        Set<UUID> shown = block.bossBarViewers();
        for (UUID id : current) {
            if (!shown.contains(id)) {
                Player player = Bukkit.getPlayer(id);
                if (player != null) {
                    player.showBossBar(bar);
                }
            }
        }
        for (UUID id : new HashSet<>(shown)) {
            if (!current.contains(id)) {
                Player player = Bukkit.getPlayer(id);
                if (player != null) {
                    player.hideBossBar(bar);
                }
            }
        }
        shown.clear();
        shown.addAll(current);
    }

    // ------------------------------------------------------------------
    // nether_reactor:message
    // ------------------------------------------------------------------

    private void message(Player player, Component component) {
        if (player == null) {
            return;
        }
        switch (plugin.settings().messageLocation()) {
            case TITLE:
                player.showTitle(Title.title(component, Component.empty()));
                break;
            case CHAT:
                player.sendMessage(component);
                break;
            case ACTIONBAR:
            default:
                player.sendActionBar(component);
                break;
        }
    }
}
