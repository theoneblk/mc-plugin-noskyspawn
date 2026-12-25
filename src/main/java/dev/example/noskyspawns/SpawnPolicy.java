package dev.example.noskyspawns;

import dev.example.noskyspawns.worldcore.WorldLink;
import java.util.Set;
import org.bukkit.HeightMap;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockSupport;
import org.bukkit.block.data.BlockData;
import org.bukkit.generator.structure.GeneratedStructure;
import org.bukkit.generator.structure.Structure;
import org.bukkit.util.BoundingBox;

/** Decides whether a block is too exposed to the sky for hostile spawns. */
final class SpawnPolicy {

    /** Outcome for one position, with the reason behind it. */
    enum Verdict {
        WORLD_WITHOUT_SKY(false, "this world has no sky light"),
        WORLD_IGNORED(false, "this world is listed in ignored-worlds"),
        THE_END(false, "restrict-the-end is off"),
        EXEMPT_STRUCTURE(false,
                "this is inside a structure listed in exempt-structures"),
        EXEMPT_REGION(false, "this region is tagged noskyspawns:exempt"),
        COVERED(false, "no sky light and a solid block overhead"),
        SKY_LIGHT(true, "sky light reaches this block"),
        OPEN_COLUMN(true, "no solid block between here and the sky");

        private final boolean blocked;
        private final String reason;

        Verdict(boolean blocked, String reason) {
            this.blocked = blocked;
            this.reason = reason;
        }

        boolean blocked() {
            return blocked;
        }

        String reason() {
            return reason;
        }
    }

    private SpawnPolicy() {
    }

    /**
     * The column is only scanned when the cheaper checks don't decide. Region
     * tags are asked for only when the block is exposed, before the structure
     * lookup.
     */
    static Verdict evaluate(Block block, Settings settings, WorldLink links) {
        World world = block.getWorld();

        if (!world.hasSkyLight()) {
            return Verdict.WORLD_WITHOUT_SKY;
        }
        if (settings.ignoredWorlds().contains(world.getName())) {
            return Verdict.WORLD_IGNORED;
        }
        if (world.getEnvironment() == World.Environment.THE_END
                && !settings.restrictTheEnd()) {
            return Verdict.THE_END;
        }

        Verdict exposure = exposure(block);
        if (!exposure.blocked()) {
            return exposure;
        }
        WorldLink.Tag tag = links.tagAt(block);
        if (tag == WorldLink.Tag.EXEMPT) {
            return Verdict.EXEMPT_REGION;
        }
        if (tag == WorldLink.Tag.NONE
                && isInStructure(block, settings.exemptStructures())) {
            return Verdict.EXEMPT_STRUCTURE;
        }
        return exposure;
    }

    private static Verdict exposure(Block block) {
        if (block.getLightFromSky() > 0) {
            return Verdict.SKY_LIGHT;
        }
        return hasSolidBlockAbove(block)
                ? Verdict.COVERED
                : Verdict.OPEN_COLUMN;
    }

    /**
     * Uses the structure's whole bounding box, as vanilla does for outpost
     * and monument spawns. World.hasStructureAt() only matches its pieces and
     * would miss the ground between an outpost's buildings.
     */
    private static boolean isInStructure(
            Block block, Set<Structure> structures) {
        for (Structure structure : structures) {
            for (GeneratedStructure generated : block.getWorld().getStructures(
                    block.getX() >> 4, block.getZ() >> 4, structure)) {
                if (contains(generated.getBoundingBox(), block)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Structure boxes hold the coordinates of their last block, which
     * BoundingBox.contains() would treat as outside.
     */
    private static boolean contains(BoundingBox box, Block block) {
        return block.getX() >= box.getMinX() && block.getX() <= box.getMaxX()
                && block.getY() >= box.getMinY()
                && block.getY() <= box.getMaxY()
                && block.getZ() >= box.getMinZ()
                && block.getZ() <= box.getMaxZ();
    }

    private static boolean hasSolidBlockAbove(Block block) {
        World world = block.getWorld();
        int x = block.getX();
        int z = block.getZ();

        // Everything above the WORLD_SURFACE height is air.
        int top = world.getHighestBlockYAt(x, z, HeightMap.WORLD_SURFACE);

        for (int y = block.getY() + 1; y <= top; y++) {
            Block above = world.getBlockAt(x, y, z);
            // getBlockData() makes a copy, and most of a cave column is air.
            if (!above.isEmpty() && isSolid(above.getBlockData())) {
                return true;
            }
        }
        return false;
    }

    /**
     * Material.isOccluding() only knows a block's default state and reports
     * false for double slabs, glowstone, sea lanterns and similar full cubes,
     * so those are recognised by their shape. BlockData.isOccluding() alone
     * is too broad: it is also true for stairs and single slabs.
     */
    private static boolean isSolid(BlockData data) {
        return data.getMaterial().isOccluding()
                || (data.isOccluding()
                && data.isFaceSturdy(BlockFace.UP, BlockSupport.FULL)
                && data.isFaceSturdy(BlockFace.DOWN, BlockSupport.FULL));
    }
}
