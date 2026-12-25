package dev.example.noskyspawns;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import dev.example.noskyspawns.worldcore.WorldLink;
import java.util.List;
import java.util.Set;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Chicken;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.SpawnCategory;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason;
import org.junit.jupiter.api.Test;

class SpawnListenerTest {

    private Settings settings =
            new Settings(Set.of(), false, Set.of(EntityType.PILLAGER),
                    Set.of(), 0);
    private final WorldLink links = linksTagging(WorldLink.Tag.NONE);
    private double roll = 0;
    private final SpawnListener listener =
            new SpawnListener(() -> settings, links, () -> roll);

    @Test
    void cancelsNaturalHostileSpawnUnderTheSky() {
        assertCancelled(true, EntityType.ZOMBIE, SpawnCategory.MONSTER,
                SpawnReason.NATURAL);
    }

    @Test
    void leavesOtherSpawnReasonsAlone() {
        for (SpawnReason reason : SpawnReason.values()) {
            assertCancelled(reason == SpawnReason.NATURAL, EntityType.ZOMBIE,
                    SpawnCategory.MONSTER, reason);
        }
    }

    @Test
    void leavesPassiveMobsAlone() {
        assertCancelled(false, EntityType.COW, SpawnCategory.ANIMAL,
                SpawnReason.NATURAL);
    }

    @Test
    void leavesExemptMobsAlone() {
        assertCancelled(false, EntityType.PILLAGER, SpawnCategory.MONSTER,
                SpawnReason.NATURAL);
    }

    @Test
    void exemptRegionLetsHostileSpawnsThrough() {
        when(links.tagAt(any())).thenReturn(WorldLink.Tag.EXEMPT);

        assertCancelled(false, EntityType.ZOMBIE, SpawnCategory.MONSTER,
                SpawnReason.NATURAL);
    }

    @Test
    void forceRegionStillBlocksHostileSpawns() {
        when(links.tagAt(any())).thenReturn(WorldLink.Tag.FORCE);

        assertCancelled(true, EntityType.ZOMBIE, SpawnCategory.MONSTER,
                SpawnReason.NATURAL);
    }

    @Test
    void tagsAreOnlyReadForHostileSpawnsThatCouldBeBlocked() {
        assertCancelled(false, EntityType.COW, SpawnCategory.ANIMAL,
                SpawnReason.NATURAL);
        assertCancelled(false, EntityType.PILLAGER, SpawnCategory.MONSTER,
                SpawnReason.NATURAL);
        verify(links, never()).tagAt(any());

        assertCancelled(true, EntityType.ZOMBIE, SpawnCategory.MONSTER,
                SpawnReason.NATURAL);
        verify(links).tagAt(any());
    }

    @Test
    void usesNewSettingsAfterAReload() {
        settings = new Settings(Set.of(), false, Set.of(EntityType.ZOMBIE),
                Set.of(), 0);

        assertCancelled(false, EntityType.ZOMBIE, SpawnCategory.MONSTER,
                SpawnReason.NATURAL);
        assertCancelled(true, EntityType.PILLAGER, SpawnCategory.MONSTER,
                SpawnReason.NATURAL);
    }

    @Test
    void letsTheConfiguredShareOfBlockedSpawnsThrough() {
        settings = new Settings(Set.of(), false, Set.of(), Set.of(), 0.25);

        roll = 0.24;
        assertCancelled(false, EntityType.ZOMBIE, SpawnCategory.MONSTER,
                SpawnReason.NATURAL);
        roll = 0.25;
        assertCancelled(true, EntityType.ZOMBIE, SpawnCategory.MONSTER,
                SpawnReason.NATURAL);
    }

    @Test
    void chanceOfZeroBlocksEveryBlockedSpawn() {
        settings = new Settings(Set.of(), false, Set.of(), Set.of(), 0);

        for (double value : new double[] {0, 0.5, 0.999999}) {
            roll = value;
            assertCancelled(true, EntityType.ZOMBIE, SpawnCategory.MONSTER,
                    SpawnReason.NATURAL);
        }
    }

    @Test
    void chanceOfOneLetsEveryBlockedSpawnThrough() {
        settings = new Settings(Set.of(), false, Set.of(), Set.of(), 1);

        for (double value : new double[] {0, 0.5, 0.999999}) {
            roll = value;
            assertCancelled(false, EntityType.ZOMBIE, SpawnCategory.MONSTER,
                    SpawnReason.NATURAL);
        }
    }

    @Test
    void blockedJockeyLeavesTheChickenItFoundUntouched() {
        LivingEntity zombie = zombie();
        Chicken chicken = chicken(500, SpawnReason.EGG);
        when(zombie.getVehicle()).thenReturn(chicken);

        assertCancelled(true, zombie, SpawnReason.NATURAL);
        verify(zombie).leaveVehicle();
        verify(chicken).setIsChickenJockey(false);
    }

    @Test
    void chickenSpawnedForAnEarlierJockeyCanStillDespawn() {
        LivingEntity zombie = zombie();
        Chicken chicken = chicken(500, SpawnReason.MOUNT);
        when(zombie.getVehicle()).thenReturn(chicken);

        assertCancelled(true, zombie, SpawnReason.NATURAL);
        verify(zombie).leaveVehicle();
        verify(chicken).setIsChickenJockey(true);
    }

    @Test
    void blockedJockeyTakesTheChickenSpawnedForItAlong() {
        LivingEntity zombie = zombie();
        Chicken chicken = chicken(0, SpawnReason.MOUNT);
        when(zombie.getVehicle()).thenReturn(chicken);

        assertCancelled(true, zombie, SpawnReason.NATURAL);
        verify(zombie, never()).leaveVehicle();
    }

    @Test
    void allowedJockeyKeepsItsChicken() {
        settings = new Settings(Set.of(), false, Set.of(), Set.of(), 1);
        LivingEntity zombie = zombie();
        Chicken chicken = chicken(500, SpawnReason.EGG);
        when(zombie.getVehicle()).thenReturn(chicken);

        assertCancelled(false, zombie, SpawnReason.NATURAL);
        verify(zombie, never()).leaveVehicle();
        verify(chicken, never()).setIsChickenJockey(anyBoolean());
    }

    @Test
    void blockedHuskTakesTheParchedOnItsCamelAlong() {
        LivingEntity husk = entity(EntityType.HUSK, SpawnCategory.MONSTER);
        Entity parched = mock(Entity.class);
        Entity camel = mount(0, SpawnReason.DEFAULT);
        when(camel.getPassengers()).thenReturn(List.of(husk, parched));
        when(husk.getVehicle()).thenReturn(camel);

        assertCancelled(true, husk, SpawnReason.NATURAL);
        verify(parched).remove();
        verify(husk, never()).remove();
    }

    @Test
    void riderFollowsTheMountItSpawnedWith() {
        LivingEntity zombie = zombie();
        Entity horse = mount(0, SpawnReason.NATURAL);
        when(zombie.getVehicle()).thenReturn(horse);

        assertCancelled(false, zombie, SpawnReason.NATURAL);
    }

    private static WorldLink linksTagging(WorldLink.Tag tag) {
        WorldLink links = mock(WorldLink.class);
        when(links.tagAt(any())).thenReturn(tag);
        return links;
    }

    private static Entity mount(int ticksLived, SpawnReason reason) {
        Entity mount = mock(Entity.class);
        when(mount.getTicksLived()).thenReturn(ticksLived);
        when(mount.getEntitySpawnReason()).thenReturn(reason);
        return mount;
    }

    private static Chicken chicken(int ticksLived, SpawnReason reason) {
        Chicken chicken = mock(Chicken.class);
        when(chicken.getTicksLived()).thenReturn(ticksLived);
        when(chicken.getEntitySpawnReason()).thenReturn(reason);
        return chicken;
    }

    private static LivingEntity zombie() {
        return entity(EntityType.ZOMBIE, SpawnCategory.MONSTER);
    }

    private void assertCancelled(
            boolean expected,
            EntityType type,
            SpawnCategory category,
            SpawnReason reason
    ) {
        assertCancelled(expected, entity(type, category), reason);
    }

    private void assertCancelled(
            boolean expected, LivingEntity entity, SpawnReason reason) {
        CreatureSpawnEvent event = new CreatureSpawnEvent(entity, reason);
        listener.onCreatureSpawn(event);

        assertEquals(expected, event.isCancelled(),
                entity.getType() + " " + reason);
    }

    /** An entity at a block in full sky light. */
    private static LivingEntity entity(
            EntityType type, SpawnCategory category) {
        World world = mock(World.class);
        when(world.getName()).thenReturn("world");
        when(world.hasSkyLight()).thenReturn(true);

        Block block = mock(Block.class);
        when(block.getWorld()).thenReturn(world);
        when(block.getLightFromSky()).thenReturn((byte) 15);

        Location location = mock(Location.class);
        when(location.getBlock()).thenReturn(block);

        LivingEntity entity = mock(LivingEntity.class);
        when(entity.getType()).thenReturn(type);
        when(entity.getSpawnCategory()).thenReturn(category);
        when(entity.getLocation()).thenReturn(location);
        return entity;
    }
}
