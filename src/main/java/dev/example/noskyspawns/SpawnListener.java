package dev.example.noskyspawns;

import dev.example.noskyspawns.worldcore.WorldLink;
import java.util.function.DoubleSupplier;
import java.util.function.Supplier;
import org.bukkit.entity.Chicken;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.SpawnCategory;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;

/** Cancels natural hostile spawns that {@link SpawnPolicy} blocks. */
final class SpawnListener implements Listener {

    private final Supplier<Settings> settings;
    private final WorldLink worldLink;
    private final DoubleSupplier random;

    /** {@code random} supplies values from 0 (inclusive) to 1 (exclusive). */
    SpawnListener(Supplier<Settings> settings, WorldLink worldLink, DoubleSupplier random) {
        this.settings = settings;
        this.worldLink = worldLink;
        this.random = random;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCreatureSpawn(CreatureSpawnEvent event) {
        if (event.getSpawnReason()
                != CreatureSpawnEvent.SpawnReason.NATURAL) {
            return;
        }
        LivingEntity entity = event.getEntity();
        if (entity.getSpawnCategory() != SpawnCategory.MONSTER) {
            return;
        }

        Entity mount = entity.getVehicle();
        if (mount != null && isSpawnedWithAllowedMount(mount)) {
            return;
        }

        Settings current = settings.get();
        if (current.exemptMobs().contains(event.getEntityType())) {
            return;
        }

        if (SpawnPolicy.evaluate(event.getLocation().getBlock(), current, worldLink)
                .blocked()
                && random.getAsDouble() >= current.exposedSpawnChance()) {
            if (mount != null) {
                detachFromMount(entity, mount);
            }
            event.setCancelled(true);
        }
    }

    /**
     * The server spawns a zombie horse or spider before its rider, so a mount
     * that spawned naturally in this tick was allowed. Blocking its rider would
     * make the server remove the mount too.
     */
    private static boolean isSpawnedWithAllowedMount(Entity mount) {
        return mount.getTicksLived() == 0
                && mount.getEntitySpawnReason()
                == CreatureSpawnEvent.SpawnReason.NATURAL;
    }

    /**
     * The server removes the vehicle of a cancelled spawn, but not the
     * vehicle's other passengers. A mount created for this spawn has not
     * ticked yet: it is left for the server, and its other riders (the parched
     * behind a husk on a camel husk) are removed here. A baby zombie may
     * instead ride a chicken that was already nearby; dismounting first keeps
     * that chicken.
     */
    private static void detachFromMount(LivingEntity rider, Entity mount) {
        if (mount.getTicksLived() == 0) {
            for (Entity passenger : mount.getPassengers()) {
                if (!passenger.equals(rider)) {
                    passenger.remove();
                }
            }
            return;
        }
        rider.leaveVehicle();
        if (mount instanceof Chicken chicken) {
            // The server marked it as a jockey's mount, which makes it
            // despawn and stop laying eggs. Only undo that if it wasn't
            // spawned as one.
            chicken.setIsChickenJockey(chicken.getEntitySpawnReason()
                    == CreatureSpawnEvent.SpawnReason.MOUNT);
        }
    }
}
