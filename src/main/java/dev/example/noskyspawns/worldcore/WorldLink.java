package dev.example.noskyspawns.worldcore;

import dev.example.worldcore.api.ApiVersion;
import dev.example.worldcore.api.FailureLog;
import dev.example.worldcore.api.Key;
import dev.example.worldcore.api.Region;
import dev.example.worldcore.api.WorldCore;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Logger;
import org.bukkit.block.Block;
import org.bukkit.plugin.Plugin;

/**
 * Reads region tags and place names from WorldCore. It only reads, so it
 * claims no namespace.
 *
 * <p>A WorldCore failure is logged once per kind and then treated as if the
 * region had no tag or name, so it never stops a spawn.
 */
public final class WorldLink {

    /** What a region's tags say about natural hostile spawns at a block. */
    public enum Tag {
        /** No tag applies; the plugin's own rules decide. */
        NONE,
        /** The region is tagged {@code noskyspawns:exempt}: spawns are not blocked. */
        EXEMPT,
        /** The region is tagged {@code noskyspawns:force}: exempt structures do not apply. */
        FORCE
    }

    private static final Key EXEMPT = new Key("noskyspawns", "exempt");
    private static final Key FORCE = new Key("noskyspawns", "force");

    private final WorldCore core;
    private final FailureLog failures;

    private WorldLink(WorldCore core, Logger logger) {
        this.core = core;
        this.failures = new FailureLog(logger);
    }

    /**
     * Connects to WorldCore, which {@code depend} in plugin.yml enables first.
     *
     * @param plugin this plugin
     * @return the link
     * @throws IllegalStateException if WorldCore did not start or its API
     *     version is incompatible
     */
    public static WorldLink connect(Plugin plugin) {
        WorldCore service = WorldCore.connect(plugin, ApiVersion.CURRENT);
        return new WorldLink(service, plugin.getLogger());
    }

    /**
     * Finds the tag that applies at a block. The overlays covering the block
     * are checked first, in WorldCore's order, then the base region; the first
     * one with a tag decides.
     *
     * @param block the block to check
     * @return the tag that applies, or {@link Tag#NONE}
     */
    public Tag tagAt(Block block) {
        return failures.get("read the region tags", () -> {
            for (Region region : core.regionsAt(
                    block.getWorld().getUID(), block.getX(), block.getY(), block.getZ())) {
                Tag tag = tagOf(region.id());
                if (tag != Tag.NONE) {
                    return tag;
                }
            }
            return Tag.NONE;
        }, Tag.NONE);
    }

    /**
     * Names the place at a block: the settlement, the base region, or both as
     * "settlement in base region".
     *
     * @param block the block to name
     * @return the name, if WorldCore knows one
     */
    public Optional<String> placeName(Block block) {
        return failures.get("read the place name", () -> core.placeName(
                    block.getWorld().getUID(), block.getX(), block.getY(), block.getZ()),
                Optional.empty());
    }

    /** FORCE wins when a region has both tags. */
    private Tag tagOf(UUID region) {
        Set<Key> tags = core.tags(region);
        if (tags.contains(FORCE)) {
            return Tag.FORCE;
        }
        return tags.contains(EXEMPT) ? Tag.EXEMPT : Tag.NONE;
    }
}
