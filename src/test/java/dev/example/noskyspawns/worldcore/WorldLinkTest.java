package dev.example.noskyspawns.worldcore;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import dev.example.worldcore.api.ApiVersion;
import dev.example.worldcore.api.Box;
import dev.example.worldcore.api.Key;
import dev.example.worldcore.api.Region;
import dev.example.worldcore.api.WorldCore;
import dev.example.worldcore.testing.FakeWorldCore;
import java.util.Optional;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.ServicesManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class WorldLinkTest {

    private static final Key EXEMPT = new Key("noskyspawns", "exempt");
    private static final Key FORCE = new Key("noskyspawns", "force");
    private static final Key FOREST = new Key("worldcore", "forest");
    private static final Key VILLAGE = new Key("worldcore", "village");
    private static final Box EVERYWHERE = new Box(0, 0, 0, 127, 255, 127);

    private final UUID worldId = UUID.randomUUID();
    private final World world = mock(World.class);
    private final Block block = mock(Block.class);
    private final Plugin plugin = mock(Plugin.class);
    private final Server server = mock(Server.class);
    private final ServicesManager services = mock(ServicesManager.class);
    private final Logger logger = mock(Logger.class);
    private final FakeWorldCore core = new FakeWorldCore();
    private final UUID base = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        when(world.getUID()).thenReturn(worldId);
        when(block.getWorld()).thenReturn(world);
        when(block.getX()).thenReturn(10);
        when(block.getY()).thenReturn(64);
        when(block.getZ()).thenReturn(20);
        when(plugin.getServer()).thenReturn(server);
        when(plugin.getLogger()).thenReturn(logger);
        when(server.getServicesManager()).thenReturn(services);
        core.putRegion(region(base, false, "Ashen Downs", FOREST, EVERYWHERE, 0));
    }

    private WorldLink connect(WorldCore service) {
        when(services.load(WorldCore.class)).thenReturn(service);
        return WorldLink.connect(plugin);
    }

    private Region region(UUID id, boolean overlay, String name, Key type, Box bounds,
            int priority) {
        return new Region(id, worldId, overlay, name, type, "worldcore", bounds, priority, 0L);
    }

    @Test
    void refusesWhenWorldCoreIsNotRunning() {
        IllegalStateException e = assertThrows(IllegalStateException.class, () -> connect(null));

        assertTrue(e.getMessage().contains("not running"));
    }

    @Test
    void refusesAnIncompatibleWorldCore() {
        WorldCore old = mock(WorldCore.class);
        when(old.apiVersion()).thenReturn("0.1.0");

        IllegalStateException e = assertThrows(IllegalStateException.class, () -> connect(old));

        assertTrue(e.getMessage().contains("0.1.0"));
    }

    @Test
    void untaggedBaseRegionIsNone() {
        WorldLink link = connect(core);

        assertEquals(WorldLink.Tag.NONE, link.tagAt(block));
    }

    @Test
    void exemptTagOnTheBaseRegionIsExempt() {
        core.setTag(base, EXEMPT, true);

        assertEquals(WorldLink.Tag.EXEMPT, connect(core).tagAt(block));
    }

    @Test
    void forceTagOnTheBaseRegionIsForce() {
        core.setTag(base, FORCE, true);

        assertEquals(WorldLink.Tag.FORCE, connect(core).tagAt(block));
    }

    @Test
    void bothTagsOnTheBaseRegionAreForce() {
        core.setTag(base, EXEMPT, true);
        core.setTag(base, FORCE, true);

        assertEquals(WorldLink.Tag.FORCE, connect(core).tagAt(block));
    }

    @Test
    void taggedOverlayDecidesOverTheBaseRegion() {
        UUID overlay = UUID.randomUUID();
        core.putRegion(region(overlay, true, "Shrine", VILLAGE, EVERYWHERE, 5));
        core.setTag(base, FORCE, true);
        core.setTag(overlay, EXEMPT, true);

        assertEquals(WorldLink.Tag.EXEMPT, connect(core).tagAt(block));
    }

    @Test
    void overlayWithoutTagsLetsTheNextOverlayDecide() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        core.putRegion(region(first, true, "Plaza", VILLAGE, EVERYWHERE, 10));
        core.putRegion(region(second, true, "Shrine", VILLAGE, EVERYWHERE, 5));
        core.setTag(second, EXEMPT, true);

        assertEquals(WorldLink.Tag.EXEMPT, connect(core).tagAt(block));
    }

    @Test
    void unknownWorldHasNoTagsAndNoName() {
        when(world.getUID()).thenReturn(UUID.randomUUID());
        WorldLink link = connect(core);

        assertEquals(WorldLink.Tag.NONE, link.tagAt(block));
        assertEquals(Optional.empty(), link.placeName(block));
    }

    @Test
    void settlementIsNamedWithItsBaseRegion() {
        UUID settlement = UUID.randomUUID();
        core.putRegion(region(settlement, true, "Ashen Village", WorldCore.SETTLEMENT,
                EVERYWHERE, 5));

        assertEquals(Optional.of("Ashen Village (region Ashen Downs)"),
                connect(core).placeName(block));
    }

    @Test
    void wildernessIsNamedWithItsBaseRegion() {
        assertEquals(Optional.of("Wilderness (region Ashen Downs)"),
                connect(core).placeName(block));
    }

    @Test
    void settlementWithoutABaseRegionIsItsOwnName() {
        FakeWorldCore settlementOnly = new FakeWorldCore();
        settlementOnly.putRegion(region(UUID.randomUUID(), true, "Ashen Village",
                WorldCore.SETTLEMENT, EVERYWHERE, 5));

        assertEquals(Optional.of("Ashen Village"), connect(settlementOnly).placeName(block));
    }

    @Test
    void worldCoreFailuresAreLoggedOnceAndActAsNoTagOrName() {
        WorldCore broken = mock(WorldCore.class);
        when(broken.apiVersion()).thenReturn(ApiVersion.CURRENT);
        when(broken.regionsAt(any(UUID.class), anyInt(), anyInt(), anyInt()))
                .thenThrow(new IllegalStateException("region lookup failed"));
        when(broken.placeName(any(UUID.class), anyInt(), anyInt(), anyInt()))
                .thenThrow(new IllegalStateException("name lookup failed"));
        WorldLink link = connect(broken);

        for (int i = 0; i < 3; i++) {
            assertEquals(WorldLink.Tag.NONE, link.tagAt(block));
            assertEquals(Optional.empty(), link.placeName(block));
        }

        verify(logger, times(1)).log(eq(Level.WARNING),
                contains("read the region tags"), any(Throwable.class));
        verify(logger, times(1)).log(eq(Level.WARNING),
                contains("read the place name"), any(Throwable.class));
    }
}
