package dev.example.noskyspawns;

import dev.example.worldcore.api.ConfigException;
import dev.example.worldcore.api.ConfigFile;
import dev.example.worldcore.api.ConfigReader;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.Configuration;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.EntityType;
import org.bukkit.generator.structure.Structure;

/** Immutable snapshot of config.yml. */
record Settings(
        Set<String> ignoredWorlds,
        boolean restrictTheEnd,
        Set<EntityType> exemptMobs,
        Set<Structure> exemptStructures,
        double exposedSpawnChance
) {

    Settings {
        ignoredWorlds = Set.copyOf(ignoredWorlds);
        exemptMobs = Set.copyOf(exemptMobs);
        exemptStructures = Set.copyOf(exemptStructures);
    }

    /** These lists may also be a single value, or empty. */
    static Object example(String path, Configuration bundled) {
        return switch (path) {
            case "ignored-worlds", "exempt-mobs", "exempt-structures" -> ConfigFile.ANYTHING;
            default -> null;
        };
    }

    /**
     * {@code structures} returns null for a key that does not exist.
     * {@code warn} receives a message for every value that is ignored.
     */
    static Settings load(
            ConfigurationSection config,
            Function<NamespacedKey, Structure> structures,
            Consumer<String> warn
    ) throws ConfigException {
        Set<String> worlds = entries(config, "ignored-worlds").stream()
                .map(entry -> String.valueOf(entry).trim())
                .collect(Collectors.toSet());

        return new Settings(
                worlds,
                config.getBoolean("restrict-the-end"),
                parseMobs(config),
                parseEntries(config, "exempt-structures",
                        text -> parseStructure(text, structures), warn),
                parseChance(config.getDouble("exposed-spawn-chance"), warn));
    }

    /** {@code parser} returns null for an entry it does not recognise. */
    private static <T> Set<T> parseEntries(
            ConfigurationSection config,
            String path,
            Function<String, T> parser,
            Consumer<String> warn
    ) {
        Set<T> parsed = new HashSet<>();
        for (Object entry : entries(config, path)) {
            T value = parser.apply(
                    String.valueOf(entry).trim().toLowerCase(Locale.ROOT));
            if (value == null) {
                warn.accept("Ignoring unknown " + path + " entry '"
                        + entry + "'.");
            } else {
                parsed.add(value);
            }
        }
        return parsed;
    }

    private static double parseChance(double chance, Consumer<String> warn) {
        if (chance >= 0 && chance <= 1) {
            return chance;
        }
        warn.accept("exposed-spawn-chance must be a number from 0 to 1, not '"
                + chance + "'; using 0.");
        return 0;
    }

    /** Accepts a single value as well as a list. */
    private static List<?> entries(ConfigurationSection config, String path) {
        Object value = config.get(path);
        if (value == null) {
            return List.of();
        }
        return value instanceof List<?> list ? list : List.of(value);
    }

    private static Set<EntityType> parseMobs(ConfigurationSection config) throws ConfigException {
        ConfigReader in = new ConfigReader();
        Set<EntityType> mobs = new HashSet<>();
        for (Object entry : entries(config, "exempt-mobs")) {
            mobs.add(in.entityType("exempt-mobs", String.valueOf(entry)));
        }
        if (!in.errors().isEmpty()) {
            throw new ConfigException(in.errors());
        }
        return mobs;
    }

    private static Structure parseStructure(
            String name, Function<NamespacedKey, Structure> structures) {
        NamespacedKey key = NamespacedKey.fromString(name);
        return key == null ? null : structures.apply(key);
    }
}
