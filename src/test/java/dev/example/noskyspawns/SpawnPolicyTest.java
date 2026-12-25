package dev.example.noskyspawns;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import dev.example.noskyspawns.SpawnPolicy.Verdict;
import dev.example.noskyspawns.worldcore.WorldLink;
import java.util.List;
import java.util.Set;
import org.bukkit.HeightMap;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockSupport;
import org.bukkit.block.data.BlockData;
import org.bukkit.generator.structure.GeneratedStructure;
import org.bukkit.generator.structure.Structure;
import org.bukkit.util.BoundingBox;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SpawnPolicyTest {

    private static final int X = 3;
    private static final int Y = 60;
    private static final int Z = -7;
    /** A structure that contains the spawn block. */
    private static final BoundingBox AROUND =
            new BoundingBox(X - 5, Y - 5, Z - 5, X + 5, Y + 5, Z + 5);
    /** A structure in the same chunk that does not contain the spawn block. */
    private static final BoundingBox BESIDE =
            new BoundingBox(X - 5, Y - 5, Z - 5, X, Y - 1, Z);

    private final World world = mock(World.class);
    private final Block block = mock(Block.class);
    private final BlockData air = data(false, false, false, false);
    private final Settings settings =
            new Settings(Set.of("ignored"), false, Set.of(), Set.of(), 0);

    @BeforeEach
    void setUp() {
        when(world.getName()).thenReturn("world");
        when(world.hasSkyLight()).thenReturn(true);
        when(block.getWorld()).thenReturn(world);
        when(block.getX()).thenReturn(X);
        when(block.getY()).thenReturn(Y);
        when(block.getZ()).thenReturn(Z);
    }

    @Test
    void skyLightBlocksWithoutScanningTheColumn() {
        when(block.getLightFromSky()).thenReturn((byte) 1);

        assertEquals(Verdict.SKY_LIGHT, evaluate());
        verify(world, never()).getBlockAt(anyInt(), anyInt(), anyInt());
    }

    @Test
    void darkColumnWithoutASolidBlockIsBlocked() {
        column(air, air);

        assertEquals(Verdict.OPEN_COLUMN, evaluate());
    }

    @Test
    void airIsSkippedWithoutCopyingItsData() {
        column(air, data(true, true, true, true));
        Block above = world.getBlockAt(X, Y + 1, Z);
        when(above.isEmpty()).thenReturn(true);

        assertEquals(Verdict.COVERED, evaluate());
        verify(above, never()).getBlockData();
    }

    @Test
    void ordinarySolidBlockCovers() {
        column(air, data(true, true, true, true));

        assertEquals(Verdict.COVERED, evaluate());
    }

    @Test
    void highestBlockInTheColumnIsIncluded() {
        column(air, air, air, data(true, true, true, true));

        assertEquals(Verdict.COVERED, evaluate());
    }

    @Test
    void fullCubeThatMaterialReportsAsOpenCovers() {
        // Double slabs, glowstone, sea lanterns...
        column(data(false, true, true, true));

        assertEquals(Verdict.COVERED, evaluate());
    }

    @Test
    void partialBlocksDoNotCover() {
        column(
                data(false, true, true, false),  // top slab
                data(false, true, false, true),  // bottom slab
                data(false, false, true, true)); // glass

        assertEquals(Verdict.OPEN_COLUMN, evaluate());
    }

    @Test
    void worldWithoutSkyLightIsNotRestricted() {
        when(world.hasSkyLight()).thenReturn(false);

        assertEquals(Verdict.WORLD_WITHOUT_SKY, evaluate());
    }

    @Test
    void ignoredWorldIsNotRestricted() {
        when(world.getName()).thenReturn("ignored");
        when(block.getLightFromSky()).thenReturn((byte) 15);

        assertEquals(Verdict.WORLD_IGNORED, evaluate());
    }

    @Test
    void theEndIsOnlyRestrictedWhenConfigured() {
        when(world.getEnvironment()).thenReturn(World.Environment.THE_END);
        when(block.getLightFromSky()).thenReturn((byte) 15);

        assertEquals(Verdict.THE_END, evaluate());
        assertEquals(Verdict.SKY_LIGHT, SpawnPolicy.evaluate(
                block, new Settings(Set.of(), true, Set.of(), Set.of(), 0),
                linksTagging(WorldLink.Tag.NONE)));
    }

    @Test
    void exemptStructureIsNotRestrictedUpToItsLastBlock() {
        when(block.getLightFromSky()).thenReturn((byte) 15);

        // Ends exactly at the spawn block, in both directions.
        assertEquals(Verdict.EXEMPT_STRUCTURE, evaluateInStructure(
                new BoundingBox(X - 5, Y - 5, Z - 5, X, Y, Z)));
        assertEquals(Verdict.EXEMPT_STRUCTURE, evaluateInStructure(
                new BoundingBox(X, Y, Z, X + 5, Y + 5, Z + 5)));
    }

    @Test
    void sameChunkButOutsideTheStructureIsStillBlocked() {
        when(block.getLightFromSky()).thenReturn((byte) 15);

        assertEquals(Verdict.SKY_LIGHT, evaluateInStructure(
                new BoundingBox(X - 5, Y - 5, Z - 5, X, Y - 1, Z)));
    }

    @Test
    void untaggedRegionKeepsTheStructureExemption() {
        when(block.getLightFromSky()).thenReturn((byte) 15);
        WorldLink links = linksTagging(WorldLink.Tag.NONE);

        assertEquals(Verdict.EXEMPT_STRUCTURE, evaluateTagged(links, AROUND));
        assertEquals(Verdict.SKY_LIGHT, evaluateTagged(links, BESIDE));
    }

    @Test
    void exemptRegionIsNotRestrictedInsideOrOutsideAStructure() {
        when(block.getLightFromSky()).thenReturn((byte) 15);
        WorldLink links = linksTagging(WorldLink.Tag.EXEMPT);

        assertEquals(Verdict.EXEMPT_REGION, evaluateTagged(links, AROUND));
        assertEquals(Verdict.EXEMPT_REGION, evaluateTagged(links, BESIDE));
    }

    @Test
    void forceRegionIsRestrictedInsideAndOutsideAStructure() {
        when(block.getLightFromSky()).thenReturn((byte) 15);
        WorldLink links = linksTagging(WorldLink.Tag.FORCE);

        assertEquals(Verdict.SKY_LIGHT, evaluateTagged(links, AROUND));
        assertEquals(Verdict.SKY_LIGHT, evaluateTagged(links, BESIDE));
    }

    @Test
    void forceRegionStillReportsAnOpenColumn() {
        column(air, air);
        WorldLink links = linksTagging(WorldLink.Tag.FORCE);

        assertEquals(Verdict.OPEN_COLUMN, SpawnPolicy.evaluate(block, settings, links));
    }

    @Test
    void coveredBlockDoesNotAskForTags() {
        column(air, data(true, true, true, true));
        WorldLink links = linksTagging(WorldLink.Tag.EXEMPT);

        assertEquals(Verdict.COVERED, SpawnPolicy.evaluate(block, settings, links));
        verify(links, never()).tagAt(any());
    }

    @Test
    void ignoredWorldDoesNotAskForTags() {
        when(world.getName()).thenReturn("ignored");
        when(block.getLightFromSky()).thenReturn((byte) 15);
        WorldLink links = linksTagging(WorldLink.Tag.FORCE);

        assertEquals(Verdict.WORLD_IGNORED, SpawnPolicy.evaluate(block, settings, links));
        verify(links, never()).tagAt(any());
    }

    @Test
    void theEndIsUnaffectedByTags() {
        when(world.getEnvironment()).thenReturn(World.Environment.THE_END);
        when(block.getLightFromSky()).thenReturn((byte) 15);
        WorldLink links = linksTagging(WorldLink.Tag.FORCE);

        assertEquals(Verdict.THE_END, SpawnPolicy.evaluate(block, settings, links));
        verify(links, never()).tagAt(any());
    }

    @Test
    void worldWithoutSkyLightIsUnaffectedByTags() {
        when(world.hasSkyLight()).thenReturn(false);
        WorldLink links = linksTagging(WorldLink.Tag.FORCE);

        assertEquals(Verdict.WORLD_WITHOUT_SKY, SpawnPolicy.evaluate(block, settings, links));
        verify(links, never()).tagAt(any());
    }

    private Verdict evaluateTagged(WorldLink links, BoundingBox structureBox) {
        Structure structure = TestStructures.create();
        GeneratedStructure generated = mock(GeneratedStructure.class);
        when(generated.getBoundingBox()).thenReturn(structureBox);
        when(world.getStructures(0, -1, structure))
                .thenReturn(List.of(generated));

        return SpawnPolicy.evaluate(block, new Settings(
                Set.of(), false, Set.of(), Set.of(structure), 0), links);
    }

    private static WorldLink linksTagging(WorldLink.Tag tag) {
        WorldLink links = mock(WorldLink.class);
        when(links.tagAt(any())).thenReturn(tag);
        return links;
    }

    private Verdict evaluateInStructure(BoundingBox box) {
        Structure structure = TestStructures.create();
        GeneratedStructure generated = mock(GeneratedStructure.class);
        when(generated.getBoundingBox()).thenReturn(box);
        // Block 3, -7 is in chunk 0, -1.
        when(world.getStructures(0, -1, structure))
                .thenReturn(List.of(generated));

        return SpawnPolicy.evaluate(block, new Settings(
                Set.of(), false, Set.of(), Set.of(structure), 0),
                linksTagging(WorldLink.Tag.NONE));
    }

    private Verdict evaluate() {
        return SpawnPolicy.evaluate(block, settings, linksTagging(WorldLink.Tag.NONE));
    }

    /** Places blocks directly above the spawn block, lowest first. */
    private void column(BlockData... blocks) {
        when(world.getHighestBlockYAt(X, Z, HeightMap.WORLD_SURFACE))
                .thenReturn(Y + blocks.length);
        for (int i = 0; i < blocks.length; i++) {
            Block above = mock(Block.class);
            when(above.getBlockData()).thenReturn(blocks[i]);
            when(world.getBlockAt(X, Y + 1 + i, Z)).thenReturn(above);
        }
    }

    private static BlockData data(
            boolean materialOccludes,
            boolean stateOccludes,
            boolean fullTop,
            boolean fullBottom
    ) {
        Material material = mock(Material.class);
        when(material.isOccluding()).thenReturn(materialOccludes);

        BlockData data = mock(BlockData.class);
        when(data.getMaterial()).thenReturn(material);
        when(data.isOccluding()).thenReturn(stateOccludes);
        when(data.isFaceSturdy(any(), any())).thenReturn(false);
        when(data.isFaceSturdy(BlockFace.UP, BlockSupport.FULL))
                .thenReturn(fullTop);
        when(data.isFaceSturdy(BlockFace.DOWN, BlockSupport.FULL))
                .thenReturn(fullBottom);
        return data;
    }
}
