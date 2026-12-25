package dev.example.noskyspawns;

import dev.example.noskyspawns.worldcore.WorldLink;
import dev.example.worldcore.api.ConfigException;
import dev.example.worldcore.api.ConfigFile;
import dev.example.worldcore.api.WorldCore;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Restricts natural hostile mob spawning to locations that have no sky light
 * and a solid block overhead.
 */
public final class NoSkySpawnsPlugin extends JavaPlugin {

    private volatile Settings settings;
    private WorldLink worldLink;

    @Override
    public void onEnable() {
        worldLink = WorldCore.connectOrDisable(this, () -> WorldLink.connect(this));
        if (worldLink == null) {
            return;
        }

        settings = ConfigFile.loadOrDisable(this, this::loadSettings);
        if (settings == null) {
            return;
        }

        getServer().getPluginManager().registerEvents(
                new SpawnListener(
                        this::settings,
                        worldLink,
                        () -> ThreadLocalRandom.current().nextDouble()),
                this);

        PluginCommand command = Objects.requireNonNull(
                getCommand("noskyspawns"), "command missing from plugin.yml");
        command.setExecutor(new NoSkySpawnsCommand(this));
    }

    /** The link to WorldCore. */
    WorldLink worldLink() {
        return worldLink;
    }

    Settings settings() {
        return settings;
    }

    private ConfigFile.Loaded<Settings> loadSettings() throws ConfigException {
        return ConfigFile.load(this, Settings::example,
                (config, warnings) -> Settings.load(config,
                        // Includes structures added by data packs.
                        key -> RegistryAccess.registryAccess()
                                .getRegistry(RegistryKey.STRUCTURE).get(key),
                        warnings::add));
    }

    /**
     * Reads config.yml again and applies it.
     *
     * @return what the admin should know
     * @throws ConfigException if the file can't be used; the previous settings then stay in use
     */
    List<String> reloadSettings() throws ConfigException {
        ConfigFile.Loaded<Settings> loaded = loadSettings();
        settings = loaded.settings();
        return loaded.warnings();
    }
}
