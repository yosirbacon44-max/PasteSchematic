package io.github.pasteschematic;

import com.sk89q.worldedit.extent.clipboard.Clipboard;
import com.sk89q.worldedit.math.BlockVector3;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.io.File;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;

public final class PasteSchematicCommand implements CommandExecutor {

    private static final String NOT_FROM_SITE =
            "This schematic is not from https://www.minecraft-schematics.com/ !";

    private final PasteSchematicPlugin plugin;
    private final SchematicLoader loader;
    private final SchematicPaster paster = new SchematicPaster();
    private final Set<UUID> busy = new HashSet<>(); // main thread only

    public PasteSchematicCommand(PasteSchematicPlugin plugin, SchematicLoader loader) {
        this.plugin = plugin;
        this.loader = loader;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            send(sender, "Only players can use this command.", NamedTextColor.RED);
            return true;
        }
        if (!player.hasPermission("pasteschematic.use")) {
            send(player, "You do not have permission to use this command.", NamedTextColor.RED);
            return true;
        }
        if (args.length != 1) {
            send(player, "Usage: /" + label + " <url>", NamedTextColor.YELLOW);
            return true;
        }

        SchematicUrlValidator.Result url = SchematicUrlValidator.validate(args[0]);
        if (url.status() == SchematicUrlValidator.Status.WRONG_SITE) {
            send(player, NOT_FROM_SITE, NamedTextColor.RED);
            return true;
        }
        if (url.status() == SchematicUrlValidator.Status.MALFORMED) {
            send(player, "Invalid URL. Example: https://www.minecraft-schematics.com/schematic/12345/",
                    NamedTextColor.RED);
            return true;
        }
        if (!busy.add(player.getUniqueId())) {
            send(player, "Please wait, your last schematic is still loading.", NamedTextColor.YELLOW);
            return true;
        }

        Location feet = player.getLocation();
        long maxBytes = plugin.getConfig().getLong("max-file-size-mb", 5) * 1024 * 1024;
        send(player, "Loading schematic " + url.id() + "...", NamedTextColor.GRAY);
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin,
                () -> loadThenPaste(player, feet, url, maxBytes));
        return true;
    }

    private void loadThenPaste(Player player, Location feet, SchematicUrlValidator.Result url, long maxBytes) {
        try {
            Optional<File> file = loader.find(url.id());
            if (file.isEmpty()) {
                sync(player, () -> explainDownload(player, url));
                return;
            }
            Clipboard clipboard = loader.load(file.get(), maxBytes);
            sync(player, () -> paste(player, feet, url.id(), clipboard));
        } catch (Exception e) {
            plugin.getLogger().log(Level.WARNING, "Could not load schematic " + url.id(), e);
            sync(player, () -> send(player, "Invalid, unsupported or too large schematic file.",
                    NamedTextColor.RED));
        }
    }

    /** Runs on the main thread and always frees the player's slot. */
    private void sync(Player player, Runnable task) {
        if (!plugin.isEnabled()) {
            return;
        }        plugin.getServer().getScheduler().runTask(plugin, () -> {
            busy.remove(player.getUniqueId());
            if (player.isOnline()) {
                task.run();
            }
        });
    }

    private void explainDownload(Player player, SchematicUrlValidator.Result url) {
        send(player, "No local file yet. The site requires you to download it yourself.", NamedTextColor.YELLOW);
        player.sendMessage(Component.text("[Open download page]", NamedTextColor.AQUA)
                .clickEvent(ClickEvent.openUrl(url.pageUrl())));
        send(player, "Save it as plugins/PasteSchematic/schematics/" + url.id()
                + ".schem (or .schematic), then run the command again.", NamedTextColor.GRAY);
    }

    private void paste(Player player, Location feet, String id, Clipboard clipboard) {
        BlockVector3 size = clipboard.getDimensions();
        long volume = (long) size.x() * size.y() * size.z();
        if (volume > plugin.getConfig().getLong("max-volume", 2_000_000)) {
            send(player, "Paste failed: this build is over the size limit.", NamedTextColor.RED);
            return;
        }
        try {
            paster.paste(player, feet, clipboard,
                    !"origin".equalsIgnoreCase(plugin.getConfig().getString("anchor", "corner")),
                    plugin.getConfig().getBoolean("paste-air", true),
                    plugin.getConfig().getBoolean("paste-entities", false));
            send(player, "Schematic pasted! Use //undo to revert.", NamedTextColor.GREEN);
            plugin.getLogger().info(player.getName() + " pasted schematic " + id);
        } catch (Exception e) {
            plugin.getLogger().log(Level.WARNING, "Could not paste schematic " + id, e);
            send(player, "Paste failed. Check the console for details.", NamedTextColor.RED);
        }
    }

    private static void send(CommandSender to, String text, NamedTextColor color) {
        to.sendMessage(Component.text(text, color));
    }
}
