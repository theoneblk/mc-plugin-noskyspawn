package dev.example.noskyspawns;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import dev.example.noskyspawns.worldcore.WorldLink;
import dev.example.worldcore.api.ConfigException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;

class NoSkySpawnsCommandTest {

    private final NoSkySpawnsPlugin plugin = mock(NoSkySpawnsPlugin.class);
    private final NoSkySpawnsCommand command = new NoSkySpawnsCommand(plugin);

    @BeforeEach
    void setUp() {
        WorldLink untagged = mock(WorldLink.class);
        when(untagged.tagAt(any())).thenReturn(WorldLink.Tag.NONE);
        when(untagged.placeName(any())).thenReturn(Optional.empty());
        when(plugin.worldLink()).thenReturn(untagged);
    }

    @Test
    void checkExplainsWhySpawnsAreBlocked() {
        when(plugin.settings()).thenReturn(new Settings(
                Set.of(), false, Set.of(), Set.of(), 0));
        World world = mock(World.class);
        when(world.getName()).thenReturn("world");
        when(world.hasSkyLight()).thenReturn(true);
        Block block = mock(Block.class);
        when(block.getWorld()).thenReturn(world);
        when(block.getLightFromSky()).thenReturn((byte) 15);
        Location location = mock(Location.class);
        when(location.getBlock()).thenReturn(block);
        Player player = mock(Player.class);
        when(player.getLocation()).thenReturn(location);

        assertEquals("Natural hostile spawns are blocked here: "
                + "sky light reaches this block.", run(player, "check"));

        when(plugin.settings()).thenReturn(new Settings(
                Set.of(), false, Set.of(), Set.of(), 0.07));
        clearInvocations(player);
        assertEquals("Natural hostile spawns are blocked here: "
                + "sky light reaches this block. Some still get through: "
                + "exposed-spawn-chance is 0.07.", run(player, "check"));

        when(plugin.settings()).thenReturn(new Settings(
                Set.of(), false, Set.of(), Set.of(), 1));
        clearInvocations(player);
        assertEquals("NoSkySpawns does not block spawns here: "
                + "exposed-spawn-chance is 1.0.", run(player, "check"));
    }

    @Test
    void checkNamesTheMobsThatStillSpawn() {
        when(plugin.settings()).thenReturn(new Settings(Set.of(), false,
                Set.of(EntityType.PHANTOM, EntityType.DROWNED), Set.of(), 0));

        assertEquals("Natural hostile spawns are blocked here: "
                + "sky light reaches this block. Exempt mobs still spawn: "
                + "drowned, phantom.", run(playerUnderSky(), "check"));
    }

    @Test
    void checkNamesThePlaceWhenWorldCoreKnowsIt() {
        WorldLink links = mock(WorldLink.class);
        when(links.placeName(any())).thenReturn(
                Optional.of("Ashen Village (region Ashen Downs)"));
        when(plugin.worldLink()).thenReturn(links);
        when(plugin.settings()).thenReturn(new Settings(
                Set.of(), false, Set.of(), Set.of(), 0));

        assertEquals("Natural hostile spawns are blocked here: "
                + "sky light reaches this block. Place: "
                + "Ashen Village (region Ashen Downs).",
                run(playerUnderSky(), "check"));
    }

    @Test
    void checkSaysWhenAForceTagAppliesHere() {
        WorldLink links = mock(WorldLink.class);
        when(links.tagAt(any())).thenReturn(WorldLink.Tag.FORCE);
        when(plugin.worldLink()).thenReturn(links);
        when(plugin.settings()).thenReturn(new Settings(
                Set.of(), false, Set.of(), Set.of(), 0));

        assertEquals("Natural hostile spawns are blocked here: "
                + "sky light reaches this block. This region is tagged "
                + "noskyspawns:force.", run(playerUnderSky(), "check"));
    }

    @Test
    void checkSaysWhenAnExemptRegionAllowsSpawns() {
        WorldLink links = mock(WorldLink.class);
        when(links.tagAt(any())).thenReturn(WorldLink.Tag.EXEMPT);
        when(links.placeName(any())).thenReturn(Optional.of("Wilderness"));
        when(plugin.worldLink()).thenReturn(links);
        when(plugin.settings()).thenReturn(new Settings(
                Set.of(), false, Set.of(), Set.of(), 0));

        assertEquals("NoSkySpawns does not block spawns here: this region "
                + "is tagged noskyspawns:exempt. Place: Wilderness.",
                run(playerUnderSky(), "check"));
    }

    @Test
    void checkOutsideAnyRegionAddsNoPlaceOrTag() {
        when(plugin.settings()).thenReturn(new Settings(
                Set.of(), false, Set.of(), Set.of(), 0));

        assertEquals("Natural hostile spawns are blocked here: "
                + "sky light reaches this block.",
                run(playerUnderSky(), "check"));
    }

    private Player playerUnderSky() {
        World world = mock(World.class);
        when(world.getName()).thenReturn("world");
        when(world.hasSkyLight()).thenReturn(true);
        Block block = mock(Block.class);
        when(block.getWorld()).thenReturn(world);
        when(block.getLightFromSky()).thenReturn((byte) 15);
        Location location = mock(Location.class);
        when(location.getBlock()).thenReturn(block);
        Player player = mock(Player.class);
        when(player.getLocation()).thenReturn(location);
        return player;
    }

    @Test
    void checkNeedsAPlayer() {
        assertEquals("Only players can use this.",
                run(mock(CommandSender.class), "check"));
    }

    @Test
    void unknownOrMissingSubcommandShowsUsage() {
        assertEquals("Usage: /nss <check|reload>",
                run(mock(CommandSender.class)));
        assertEquals("Usage: /nss <check|reload>",
                run(mock(CommandSender.class), "nope"));
    }

    @Test
    void completesSubcommands() {
        assertEquals(List.of("reload"), command.onTabComplete(
                mock(CommandSender.class), mock(Command.class), "nss",
                new String[] {"r"}));
    }

    @Test
    void malformedConfigKeepsTheOldSettings(@TempDir Path folder) throws Exception {
        loadConfigFrom(folder);

        Path file = folder.resolve("config.yml");
        Files.writeString(file, "ignored-worlds: [oops");
        assertThrows(ConfigException.class, plugin::reloadSettings);
        Files.writeString(file, "restrict-the-end: 'true'");
        assertThrows(ConfigException.class, plugin::reloadSettings);
        assertNull(plugin.settings());

        Files.writeString(file, "exempt-structures: []\nignored-worlds: [fixed]");
        assertEquals(List.of(), plugin.reloadSettings());
        assertEquals(Set.of("fixed"), plugin.settings().ignoredWorlds());
    }

    @Test
    void reloadTellsTheSenderWhichValuesAreIgnored(@TempDir Path folder) throws Exception {
        String yaml = "exempt-structures: []\nexposed-spawn-chance: 10";
        Files.writeString(folder.resolve("config.yml"), yaml);
        loadConfigFrom(folder);
        CommandSender sender = mock(CommandSender.class);

        command.onCommand(sender, mock(Command.class), "nss",
                new String[] {"reload"});

        ArgumentCaptor<Component> sent =
                ArgumentCaptor.forClass(Component.class);
        verify(sender, times(2)).sendMessage(sent.capture());
        assertEquals(
                List.of("Configuration reloaded, with warnings:",
                        " - exposed-spawn-chance must be a number from 0 to 1, not '10.0'; using 0."),
                sent.getAllValues().stream()
                        .map(text -> ((TextComponent) text).content())
                        .toList());
    }

    @Test
    void anUnknownMobKeepsTheOldSettings(@TempDir Path folder) throws Exception {
        loadConfigFrom(folder);
        Files.writeString(folder.resolve("config.yml"), "exempt-structures: []\nexempt-mobs: [PHANTON]");
        assertThrows(ConfigException.class, plugin::reloadSettings);
        assertNull(plugin.settings());
    }

    /** Makes the plugin mock run the real reload on {@code folder}. */
    private void loadConfigFrom(Path folder) throws Exception {
        Logger log = Logger.getAnonymousLogger();
        log.setLevel(Level.OFF);
        when(plugin.getLogger()).thenReturn(log);
        when(plugin.getDataFolder()).thenReturn(folder.toFile());
        when(plugin.getResource("config.yml")).thenAnswer(call ->
                Settings.class.getResourceAsStream("/config.yml"));
        when(plugin.settings()).thenCallRealMethod();
        when(plugin.reloadSettings()).thenCallRealMethod();
    }

    /** Runs the command and returns the text sent back. */
    private String run(CommandSender sender, String... args) {
        assertTrue(command.onCommand(
                sender, mock(Command.class), "nss", args));
        ArgumentCaptor<Component> sent =
                ArgumentCaptor.forClass(Component.class);
        verify(sender).sendMessage(sent.capture());
        return ((TextComponent) sent.getValue()).content();
    }
}
