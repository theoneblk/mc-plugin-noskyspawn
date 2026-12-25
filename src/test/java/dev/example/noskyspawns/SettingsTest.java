package dev.example.noskyspawns;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.example.worldcore.api.ConfigException;
import dev.example.worldcore.api.ConfigFile;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.EntityType;
import org.bukkit.generator.structure.Structure;
import org.junit.jupiter.api.Test;

class SettingsTest {

    private final List<String> warnings = new ArrayList<>();
    private final Map<NamespacedKey, Structure> structures = new HashMap<>();

    @Test
    void bundledConfigOnlyExemptsMobStructures() throws Exception {
        Set<Structure> defaults = addDefaultStructures();
        Settings settings = load(bundled());

        assertEquals(Set.of(), settings.ignoredWorlds());
        assertEquals(Set.of(), settings.exemptMobs());
        assertEquals(defaults, settings.exemptStructures());
        assertEquals(0, settings.exposedSpawnChance());
        assertEquals(List.of(), warnings);
    }

    @Test
    void readsVanillaAndDataPackStructures() throws Exception {
        Structure hut = TestStructures.create();
        Structure tower = TestStructures.create();
        structures.put(NamespacedKey.minecraft("swamp_hut"), hut);
        structures.put(NamespacedKey.fromString("mypack:tower"), tower);

        Settings settings = load(parse("exempt-structures: "
                + "[SWAMP_HUT, 'mypack:tower', witch_hut, 'not a key']"));

        assertEquals(Set.of(hut, tower), settings.exemptStructures());
        assertEquals(
                List.of("Ignoring unknown exempt-structures entry "
                                + "'witch_hut'.",
                        "Ignoring unknown exempt-structures entry "
                                + "'not a key'."),
                warnings);
    }

    @Test
    void readsSpawnChance() throws Exception {
        assertEquals(0.05, chance("0.05"));
        assertEquals(1, chance("1"));
        assertEquals(List.of(), warnings);
    }

    @Test
    void invalidSpawnChanceFallsBackToZero() throws Exception {
        for (String bad : List.of("-0.1", "10")) {
            warnings.clear();
            assertEquals(0, chance(bad), bad);
            assertEquals(1, warnings.size(), bad);
        }
    }

    private double chance(String value) throws Exception {
        return load(parse("exposed-spawn-chance: " + value))
                .exposedSpawnChance();
    }

    @Test
    void oldConfigWithoutExemptionsGetsTheDefaults() throws Exception {
        Set<Structure> defaults = addDefaultStructures();
        YamlConfiguration config = parse("ignored-worlds: [\"creative \"]");
        config.setDefaults(bundled());

        Settings settings = load(config);

        assertEquals(Set.of("creative"), settings.ignoredWorlds());
        assertEquals(Set.of(), settings.exemptMobs());
        assertEquals(defaults, settings.exemptStructures());
    }

    @Test
    void emptyExemptStructuresOverridesTheDefault() throws Exception {
        addDefaultStructures();
        YamlConfiguration config = parse("exempt-structures: []");
        config.setDefaults(bundled());

        assertEquals(Set.of(), load(config).exemptStructures());
    }

    private Set<Structure> addDefaultStructures() {
        for (String name : List.of(
                "pillager_outpost", "swamp_hut", "monument")) {
            structures.put(
                    NamespacedKey.minecraft(name), TestStructures.create());
        }
        return Set.copyOf(structures.values());
    }

    @Test
    void theEndIsUnrestrictedUnlessConfigured() throws Exception {
        YamlConfiguration old = parse("ignored-worlds: []");
        old.setDefaults(bundled());

        assertFalse(load(old).restrictTheEnd());
        assertTrue(load(parse("restrict-the-end: true")).restrictTheEnd());
    }

    @Test
    void valuesOfTheWrongTypeAreRefused() throws Exception {
        for (String bad : List.of("restrict-the-end: 'true'",
                "exposed-spawn-chance: often", "exposed-spawn-chance: .nan")) {
            assertThrows(ConfigException.class, () -> check(bad), bad);
        }
        check("ignored-worlds: lobby\nexempt-mobs: HUSK\nexempt-structures: []");
        assertEquals(List.of(), warnings);
    }

    /** Reads the text as the plugin does. */
    private void check(String yaml) throws Exception {
        String bundled = new String(Settings.class.getResourceAsStream("/config.yml")
                .readAllBytes(), StandardCharsets.UTF_8);
        warnings.addAll(ConfigFile.parse(yaml, bundled, Settings::example,
                (config, found) -> Settings.load(config, structures::get, found::add))
                .warnings());
    }

    @Test
    void acceptsEveryMobNameStyle() throws Exception {
        Settings settings = load(parse(
                "exempt-mobs: [PHANTOM, drowned, 'minecraft:guardian']"));

        assertEquals(
                Set.of(EntityType.PHANTOM, EntityType.DROWNED,
                        EntityType.GUARDIAN),
                settings.exemptMobs());
        assertEquals(List.of(), warnings);
    }

    @Test
    void warnsAboutUnknownMobsAndKeepsTheRest() throws Exception {
        Settings settings = load(parse("exempt-mobs: [PHANTON, HUSK]"));

        assertEquals(Set.of(EntityType.HUSK), settings.exemptMobs());
        assertEquals(
                List.of("Ignoring unknown exempt-mobs entry 'PHANTON'."),
                warnings);
    }

    @Test
    void acceptsASingleValueInsteadOfAList() throws Exception {
        Settings settings = load(parse(
                "ignored-worlds: world_the_end\nexempt-mobs: HUSK"));

        assertEquals(Set.of("world_the_end"), settings.ignoredWorlds());
        assertEquals(Set.of(EntityType.HUSK), settings.exemptMobs());
    }

    private Settings load(YamlConfiguration config) {
        return Settings.load(config, structures::get, warnings::add);
    }

    private static YamlConfiguration parse(String yaml) throws Exception {
        YamlConfiguration config = new YamlConfiguration();
        config.loadFromString(yaml);
        return config;
    }

    private static YamlConfiguration bundled() throws Exception {
        try (Reader reader = new InputStreamReader(
                Settings.class.getResourceAsStream("/config.yml"),
                StandardCharsets.UTF_8)) {
            return YamlConfiguration.loadConfiguration(reader);
        }
    }
}
