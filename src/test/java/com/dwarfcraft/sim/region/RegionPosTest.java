package com.dwarfcraft.sim.region;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.id.RegionId;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;

import org.junit.jupiter.api.Test;

class RegionPosTest {
	private static final long SEED = 0x1234_5678_9ABC_DEF0L;

	private static final int SIZE = RegionPos.SIZE_BLOCKS;

	@Test
	void blockZeroIsTheOriginRegionAndTheLastBlockOfARegionIsStillInIt() {
		assertEquals(new RegionPos(0, 0), RegionPos.ofBlock(0, 0));
		assertEquals(new RegionPos(0, 0), RegionPos.ofBlock(SIZE - 1, SIZE - 1));
		assertEquals(new RegionPos(1, 1), RegionPos.ofBlock(SIZE, SIZE));
	}

	@Test
	void negativeCoordinatesFloorRatherThanTruncateTowardsZero() {
		// -1 must land in region -1, not region 0. Truncating division would collapse the two
		// regions either side of the origin into one, which is the classic chunk-maths bug.
		assertEquals(new RegionPos(-1, -1), RegionPos.ofBlock(-1, -1));
		assertEquals(new RegionPos(-1, -1), RegionPos.ofBlock(-SIZE, -SIZE));
		assertEquals(new RegionPos(-2, -2), RegionPos.ofBlock(-SIZE - 1, -SIZE - 1));
	}

	@Test
	void everyBlockInARegionMapsBackToItAndBoundsAreExactlyOneRegionWide() {
		for (int rx = -3; rx <= 3; rx++) {
			for (int rz = -3; rz <= 3; rz++) {
				RegionPos region = new RegionPos(rx, rz);

				assertEquals(SIZE, region.maxBlockX() - region.minBlockX() + 1);
				assertEquals(SIZE, region.maxBlockZ() - region.minBlockZ() + 1);

				for (int block : new int[] {0, 1, SIZE / 2, SIZE - 2, SIZE - 1}) {
					int x = region.minBlockX() + block;
					int z = region.minBlockZ() + block;

					assertEquals(region, RegionPos.ofBlock(x, z));
					assertTrue(region.containsBlock(x, z));
				}

				assertFalse(region.containsBlock(region.minBlockX() - 1, region.minBlockZ()));
				assertFalse(region.containsBlock(region.maxBlockX() + 1, region.minBlockZ()));
				assertTrue(region.containsBlock(region.centerBlockX(), region.centerBlockZ()));
			}
		}
	}

	@Test
	void chunkAndBlockConversionsAgree() {
		for (int rx = -2; rx <= 2; rx++) {
			RegionPos region = new RegionPos(rx, -rx);

			assertEquals(RegionPos.SIZE_CHUNKS, region.maxChunkX() - region.minChunkX() + 1);
			assertEquals(region.minBlockX(), region.minChunkX() * 16);
			assertEquals(region.maxBlockX(), region.maxChunkX() * 16 + 15);

			for (int chunk : new int[] {0, 1, RegionPos.SIZE_CHUNKS - 1}) {
				int chunkX = region.minChunkX() + chunk;
				int chunkZ = region.minChunkZ() + chunk;

				assertEquals(region, RegionPos.ofChunk(chunkX, chunkZ));
				assertTrue(region.containsChunk(chunkX, chunkZ));
				// A chunk is never split between regions: every block in it agrees with the chunk.
				assertEquals(region, RegionPos.ofBlock(chunkX * 16, chunkZ * 16));
				assertEquals(region, RegionPos.ofBlock(chunkX * 16 + 15, chunkZ * 16 + 15));
			}
		}
	}

	@Test
	void mcCoordinateTypesResolveToTheSameRegionAsTheirRawCoordinates() {
		BlockPos block = new BlockPos(-517, 64, 1023);
		ChunkPos chunk = ChunkPos.containing(block);

		assertEquals(RegionPos.ofBlock(-517, 1023), RegionPos.of(block));
		assertEquals(RegionPos.of(block), RegionPos.of(chunk));
		assertTrue(RegionPos.of(block).contains(block));
		assertTrue(RegionPos.of(block).contains(chunk));
	}

	@Test
	void idIsDerivedFromCoordinatesAndSeedAlone() {
		RegionPos region = RegionPos.ofBlock(-517, 1023);

		assertEquals(RegionId.of(SEED, region.x(), region.z()), region.id(SEED));
		// Any other block in the same region names the same id.
		assertEquals(region.id(SEED), RegionPos.ofBlock(-600, 700).id(SEED));
	}

	@Test
	void offsetAndDistanceCountRegions() {
		RegionPos region = new RegionPos(4, -7);

		assertEquals(new RegionPos(5, -9), region.offset(1, -2));
		assertEquals(2, region.distanceTo(region.offset(1, -2)));
		assertEquals(0, region.distanceTo(region));
	}
}
