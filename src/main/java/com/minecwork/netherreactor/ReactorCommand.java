package com.minecwork.netherreactor;

import org.bukkit.Bukkit;
import org.bukkit.block.Block;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.logging.Level;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** {@code /netherreactor} - handing out blocks, inspecting the world, and the resource pack. */
public final class ReactorCommand implements CommandExecutor, TabCompleter {

    private static final List<String> SUBCOMMANDS =
            Arrays.asList("give", "list", "activate", "stop", "pack", "reload", "info");
    private static final List<String> AMOUNTS = Arrays.asList("1", "8", "16", "32", "64");

    private final NetherReactorPlugin plugin;

    ReactorCommand(NetherReactorPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            usage(sender, label);
            return true;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "give":
                return give(sender, label, args);
            case "place":
                return place(sender, label, args);
            case "list":
                return list(sender);
            case "activate":
                return activate(sender, label, args);
            case "stop":
                return stop(sender);
            case "pack":
                return pack(sender);
            case "reload":
                return reload(sender);
            case "info":
                return info(sender);
            default:
                usage(sender, label);
                return true;
        }
    }

    private void usage(CommandSender sender, String label) {
        sender.sendMessage(ChatColor.GOLD + "NetherReactor " + ChatColor.GRAY + plugin.getDescription().getVersion());
        sender.sendMessage(ChatColor.YELLOW + "/" + label + " give <player> <core|glowing_obsidian> [amount]");
        sender.sendMessage(ChatColor.YELLOW + "/" + label + " place <core|glowing_obsidian> [x y z]"
                + ChatColor.GRAY + " - place a block directly");
        sender.sendMessage(ChatColor.YELLOW + "/" + label + " list" + ChatColor.GRAY + " - every placed reactor block");
        sender.sendMessage(ChatColor.YELLOW + "/" + label + " activate [x y z]"
                + ChatColor.GRAY + " - start a reactor, skipping the pattern check");
        sender.sendMessage(ChatColor.YELLOW + "/" + label + " stop" + ChatColor.GRAY + " - abort every running reaction");
        sender.sendMessage(ChatColor.YELLOW + "/" + label + " pack" + ChatColor.GRAY + " - write the 1.20.1 resource pack");
        sender.sendMessage(ChatColor.YELLOW + "/" + label + " reload" + ChatColor.GRAY + " - re-read config.yml");
        sender.sendMessage(ChatColor.YELLOW + "/" + label + " info" + ChatColor.GRAY + " - plugin and template status");
    }

    private boolean give(CommandSender sender, String label, String[] args) {
        if (args.length < 3) {
            sender.sendMessage(ChatColor.RED + "Usage: /" + label + " give <player> <core|glowing_obsidian> [amount]");
            return true;
        }
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) {
            sender.sendMessage(ChatColor.RED + "Player '" + args[1] + "' is not online.");
            return true;
        }
        CustomBlockType type = resolveType(args[2]);
        if (type == null) {
            sender.sendMessage(ChatColor.RED + "Unknown block '" + args[2] + "'. Use core or glowing_obsidian.");
            return true;
        }
        int amount = 1;
        if (args.length >= 4) {
            try {
                amount = Math.max(1, Math.min(64, Integer.parseInt(args[3])));
            } catch (NumberFormatException ex) {
                sender.sendMessage(ChatColor.RED + "'" + args[3] + "' is not a number.");
                return true;
            }
        }
        ItemStack stack = plugin.items().create(type, ModelVariant.BASE, amount);
        target.getInventory().addItem(stack).forEach((index, leftover) ->
                target.getWorld().dropItemNaturally(target.getLocation(), leftover));
        sender.sendMessage(ChatColor.GREEN + "Gave " + amount + "x " + type.id() + " to " + target.getName() + ".");
        if (!sender.equals(target)) {
            target.sendMessage(ChatColor.GOLD + "You received " + amount + "x " + type.id() + ".");
        }
        return true;
    }

    /**
     * {@code /netherreactor place <block> [x y z]} - runs {@code nether_reactor:block/place} by
     * hand, for map makers and for restoring a build without having to right click through it.
     */
    private boolean place(CommandSender sender, String label, String[] args) {
        if (args.length < 2) {
            sender.sendMessage(ChatColor.RED
                    + "Usage: /" + label + " place <core|glowing_obsidian> [<x> <y> <z>]");
            return true;
        }
        CustomBlockType type = resolveType(args[1]);
        if (type == null) {
            sender.sendMessage(ChatColor.RED + "Unknown block '" + args[1] + "'. Use core or glowing_obsidian.");
            return true;
        }
        Block target;
        if (args.length >= 5) {
            try {
                org.bukkit.World world = sender instanceof Player player
                        ? player.getWorld()
                        : Bukkit.getWorlds().get(0);
                target = world.getBlockAt(Integer.parseInt(args[2]), Integer.parseInt(args[3]),
                        Integer.parseInt(args[4]));
            } catch (NumberFormatException ex) {
                sender.sendMessage(ChatColor.RED + "Usage: /" + label + " place <block> [<x> <y> <z>]");
                return true;
            }
        } else if (sender instanceof Player player) {
            target = player.getTargetBlockExact(8);
        } else {
            sender.sendMessage(ChatColor.RED + "Usage: /" + label + " place <block> <x> <y> <z>");
            return true;
        }
        if (target == null) {
            sender.sendMessage(ChatColor.RED + "No target block in reach.");
            return true;
        }
        Material material = target.getType();
        if (!material.isAir() && !Tag.REPLACEABLE.isTagged(material)) {
            sender.sendMessage(ChatColor.RED + "The target block is not replaceable.");
            return true;
        }
        CustomBlock block = plugin.tracker().place(type, target, ModelVariant.BASE);
        if (block == null) {
            sender.sendMessage(ChatColor.RED + "Placing the block failed, see the console.");
            return true;
        }
        sender.sendMessage(ChatColor.GREEN + "Placed " + type.id() + " at "
                + block.x() + ", " + block.y() + ", " + block.z() + ".");
        return true;
    }

    private CustomBlockType resolveType(String raw) {
        String value = raw.toLowerCase(Locale.ROOT);
        if (value.equals("core") || value.equals("nether_reactor_core")) {
            return CustomBlockType.NETHER_REACTOR_CORE;
        }
        if (value.equals("glowing_obsidian") || value.equals("obsidian")) {
            return CustomBlockType.GLOWING_OBSIDIAN;
        }
        return CustomBlockType.byId(raw);
    }

    private boolean list(CommandSender sender) {
        var blocks = plugin.tracker().blocks();
        if (blocks.isEmpty()) {
            sender.sendMessage(ChatColor.GRAY + "No reactor blocks are placed.");
            return true;
        }
        sender.sendMessage(ChatColor.GOLD + "" + blocks.size() + " reactor block(s):");
        for (CustomBlock block : blocks) {
            var world = block.world();
            String where = (world == null ? "?" : world.getName())
                    + " " + block.x() + ", " + block.y() + ", " + block.z();
            String state = block.reacting() ? ChatColor.RED + " running (step " + block.step() + ")"
                    : ChatColor.GRAY + " " + block.variant().name().toLowerCase(Locale.ROOT);
            sender.sendMessage(ChatColor.YELLOW + " - " + ChatColor.WHITE + block.type().id()
                    + ChatColor.GRAY + " @ " + where + state);
        }
        return true;
    }

    /**
     * {@code /netherreactor activate [x y z]} - starts a reactor core without running
     * {@code nether_reactor:core/structure_check}, for reactors the pattern check does not cover.
     */
    private boolean activate(CommandSender sender, String label, String[] args) {
        Block target;
        if (args.length >= 4) {
            try {
                int x = Integer.parseInt(args[1]);
                int y = Integer.parseInt(args[2]);
                int z = Integer.parseInt(args[3]);
                org.bukkit.World world = sender instanceof Player player
                        ? player.getWorld()
                        : Bukkit.getWorlds().get(0);
                target = world.getBlockAt(x, y, z);
            } catch (NumberFormatException ex) {
                sender.sendMessage(ChatColor.RED + "Usage: /" + label + " activate [<x> <y> <z>]");
                return true;
            }
        } else if (sender instanceof Player player) {
            target = player.getTargetBlockExact(8);
        } else {
            sender.sendMessage(ChatColor.RED + "Usage: /" + label + " activate <x> <y> <z>");
            return true;
        }
        if (target == null) {
            sender.sendMessage(ChatColor.RED + "No reactor block in reach.");
            return true;
        }
        CustomBlock block = plugin.tracker().at(target);
        if (block == null) {
            sender.sendMessage(ChatColor.RED + "There is no reactor block at "
                    + target.getX() + ", " + target.getY() + ", " + target.getZ() + ".");
            return true;
        }
        if (plugin.reaction().forceStart(block)) {
            sender.sendMessage(ChatColor.GREEN + "Started " + block.type().id() + " at "
                    + block.x() + ", " + block.y() + ", " + block.z() + ".");
        } else {
            sender.sendMessage(ChatColor.RED + "That block is not an idle reactor core.");
        }
        return true;
    }

    private boolean stop(CommandSender sender) {
        int stopped = plugin.reaction().stopAll();
        sender.sendMessage(stopped == 0
                ? ChatColor.GRAY + "No reaction was running."
                : ChatColor.GREEN + "Aborted " + stopped + " running reaction(s).");
        return true;
    }

    private boolean reload(CommandSender sender) {
        plugin.reloadSettings();
        sender.sendMessage(ChatColor.GREEN + "NetherReactor configuration reloaded.");
        return true;
    }

    private boolean info(CommandSender sender) {
        sender.sendMessage(ChatColor.GOLD + "NetherReactor " + plugin.getDescription().getVersion());
        sender.sendMessage(ChatColor.GRAY + " Tracked blocks: " + ChatColor.WHITE + plugin.tracker().size());
        sender.sendMessage(ChatColor.GRAY + " Spire template: " + ChatColor.WHITE + plugin.spire().templateSize()
                + " blocks, " + plugin.spire().decaySize() + " decay rolls");
        sender.sendMessage(ChatColor.GRAY + " Infinite night: " + ChatColor.WHITE
                + (plugin.nightCycle().isEnabled() ? "engaged" : "idle"));
        sender.sendMessage(ChatColor.GRAY + " Message location: " + ChatColor.WHITE
                + plugin.settings().messageLocation().name().toLowerCase(Locale.ROOT));
        return true;
    }

    /**
     * Writes the bundled 1.20.1 resource pack to {@code plugins/NetherReactor/resourcepack} and
     * zips it, so a server owner can point {@code resource-pack=} straight at the archive.
     */
    private boolean pack(CommandSender sender) {
        List<String> entries = plugin.bundledPackFiles();
        if (entries.isEmpty()) {
            sender.sendMessage(ChatColor.RED + "The resource pack is missing from the jar.");
            return true;
        }
        File directory = new File(plugin.getDataFolder(), "resourcepack");
        for (String entry : entries) {
            plugin.saveResource(entry, true);
        }
        File archive = new File(plugin.getDataFolder(), "NetherReactor-ResourcePack.zip");
        try {
            zip(directory, archive);
        } catch (IOException ex) {
            plugin.getLogger().log(Level.SEVERE, "Could not write " + archive, ex);
            sender.sendMessage(ChatColor.RED + "Could not write the archive, see the console.");
            return true;
        }
        sender.sendMessage(ChatColor.GREEN + "Resource pack written to " + directory.getPath());
        sender.sendMessage(ChatColor.GREEN + "Archive: " + archive.getPath());
        sender.sendMessage(ChatColor.GRAY + "Set resource-pack= to that zip, or hand it to your players.");
        return true;
    }

    private static void zip(File directory, File archive) throws IOException {
        File[] files = directory.listFiles();
        if (files == null) {
            throw new IOException("No files in " + directory);
        }
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(archive))) {
            for (File file : files) {
                addToZip(directory, file, out);
            }
        }
    }

    private static void addToZip(File root, File file, ZipOutputStream out) throws IOException {
        String name = root.toPath().relativize(file.toPath()).toString().replace('\\', '/');
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) {
                    addToZip(root, child, out);
                }
            }
            return;
        }
        out.putNextEntry(new ZipEntry(name));
        try (InputStream in = new FileInputStream(file)) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) > 0) {
                out.write(buffer, 0, read);
            }
        }
        out.closeEntry();
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            return filter(SUBCOMMANDS, args[0]);
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        if (sub.equals("give")) {
            if (args.length == 2) {
                List<String> names = new ArrayList<>();
                for (Player player : Bukkit.getOnlinePlayers()) {
                    names.add(player.getName());
                }
                return filter(names, args[1]);
            }
            if (args.length == 3) {
                return filter(Arrays.asList("core", "glowing_obsidian"), args[2]);
            }
            if (args.length == 4) {
                return filter(AMOUNTS, args[3]);
            }
        }
        return new ArrayList<>();
    }

    private static List<String> filter(List<String> options, String prefix) {
        String lower = prefix.toLowerCase(Locale.ROOT);
        List<String> result = new ArrayList<>();
        for (String option : options) {
            if (option.toLowerCase(Locale.ROOT).startsWith(lower)) {
                result.add(option);
            }
        }
        return result;
    }

    /** Reads the bundled pack manifest, {@code resourcepack-files.txt}. */
    static List<String> readManifest(NetherReactorPlugin plugin) {
        List<String> entries = new ArrayList<>();
        try (InputStream in = plugin.getResource("resourcepack-files.txt")) {
            if (in == null) {
                return entries;
            }
            String content = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            for (String line : content.split("\\R")) {
                line = line.trim();
                if (!line.isEmpty() && !line.startsWith("#")) {
                    entries.add(line);
                }
            }
        } catch (IOException ex) {
            plugin.getLogger().log(Level.WARNING, "Could not read resourcepack-files.txt", ex);
        }
        return entries;
    }
}
