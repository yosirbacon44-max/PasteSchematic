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
        }
