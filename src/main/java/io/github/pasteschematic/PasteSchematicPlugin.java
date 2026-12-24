package io.github.pasteschematic;

import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.Objects;

public final class PasteSchematicPlugin extends JavaPlugin {

    @Override
    public void onEnable() {
        saveDefaultConfig();
        File folder = new File(getDataFolder(), "schematics");
        if (!folder.isDirectory() && !folder.mkdirs()) {
            getLogger().severe("Could not create " + folder);
        }
        Objects.requireNonNull(getCommand("pasteschematic"))
                .setExecutor(new PasteSchematicCommand(this, new SchematicLoader(folder)));
    }
}
