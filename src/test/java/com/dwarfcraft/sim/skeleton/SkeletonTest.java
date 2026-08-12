package com.dwarfcraft.sim.skeleton;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.sizing.CivDensity;
import com.dwarfcraft.sim.sizing.WorldShape;
import com.dwarfcraft.sim.sizing.WorldSize;
import com.dwarfcraft.sim.sizing.WorldSizing;
import com.mojang.serialization.DataResult;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

class SkeletonTest {
	private static final long SEED = 0x1234_5678_9ABC_DEF0L;

	private static final RegionPos ORIGIN = new RegionPos(0, 0);

	/** The dials a world is created with when nobody touches one. */
	private static final WorldSizing SIZING = WorldShape.DEFAULT.over(300);

	@Test
	void generationIsAPureFunctionOfTheWorldSeedAndTheChosenSizing() {
		assertEquals(SkeletonGenerator.generate(SEED, SIZING), SkeletonGenerator.generate(SEED, SIZING));
		assertNotEquals(SkeletonGenerator.generate(SEED, SIZING),
				SkeletonGenerator.generate(SEED + 1, SIZING));
		assertNotEquals(SkeletonGenerator.generate(SEED, SIZING),
				SkeletonGenerator.generate(SEED, new WorldShape(WorldSize.SMALL, CivDensity.NORMAL).over(300)));
	}

	@Test
	void generatingOneRegionsMembershipDoesNotDisturbAnother() {
		// Each region draws from a stream addressed by its own coordinates (§S5.3), so the whole
		// extent is reproducible no matter what order or how many draws anything else took.
		Skeleton first = SkeletonGenerator.generate(SEED, SIZING);

		for (int i = 0; i < 5; i++) {
			SkeletonGenerator.generate(SEED + 1 + i, SIZING);
		}

		assertEquals(first, SkeletonGenerator.generate(SEED, SIZING));
	}

	@Test
	void everyWorldIsCivilizedAtTheOriginAndBoundedAtTheFrontier() {
		for (long seed = 0; seed < 40; seed++) {
			Skeleton skeleton = SkeletonGenerator.generate(seed, SIZING);
			CivilizedExtent extent = skeleton.extent();

			assertTrue(skeleton.isCivilized(ORIGIN), "world spawn must sit inside history");
			assertEquals(SIZING.size().radiusRegions(), extent.radiusRegions());
			assertTrue(extent.radiusRegions() <= CivilizedExtent.MAX_RADIUS_REGIONS);

			for (RegionPos region : extent.civilized()) {
				assertTrue(region.distanceTo(ORIGIN) <= extent.radiusRegions(),
						region + " lies beyond the declared radius " + extent.radiusRegions());
			}

			assertTrue(extent.size() > 1, "a civilized world of one region is not a world");
			int span = 2 * extent.radiusRegions() + 1;
			assertTrue(extent.size() <= span * span);
		}
	}

	@Test
	void regionsOutsideTheExtentAreOrdinaryMinecraft() {
		Skeleton skeleton = SkeletonGenerator.generate(SEED, SIZING);
		int beyond = CivilizedExtent.MAX_RADIUS_REGIONS + 1;

		assertTrue(!skeleton.isCivilized(new RegionPos(beyond, 0)));
		assertTrue(!skeleton.isCivilized(new RegionPos(0, -beyond)));
	}

	@Test
	void survivesASaveAndReloadUnchanged() {
		Skeleton skeleton = SkeletonGenerator.generate(SEED, SIZING);
		CompoundTag onDisk = save(skeleton);

		assertEquals(Skeleton.DATA_VERSION, onDisk.getIntOr("dataVersion", -1));
		assertEquals(skeleton, load(onDisk));
		// Re-encoding an unchanged Skeleton must produce identical bytes, or every save rewrites
		// the file and a diff of two saves says the world changed when it did not.
		assertEquals(onDisk, save(load(onDisk)));
	}

	@Test
	void aSaveThatContradictsItselfIsRefusedRatherThanLoaded() {
		Skeleton skeleton = SkeletonGenerator.generate(SEED, SIZING);
		int radius = skeleton.extent().radiusRegions();

		CompoundTag beyondRadius = save(skeleton);
		ListTag members = membersOf(beyondRadius);
		members.add(regionTag(radius + 1, 0));
		putMembers(beyondRadius, members);

		assertTrue(parse(beyondRadius).isError(), "a member beyond the radius makes the radius a lie");

		CompoundTag withoutOrigin = save(skeleton);
		ListTag kept = new ListTag();

		for (Tag member : membersOf(withoutOrigin)) {
			CompoundTag region = (CompoundTag) member;

			if (region.getIntOr("x", 0) != 0 || region.getIntOr("z", 0) != 0) {
				kept.add(member);
			}
		}

		putMembers(withoutOrigin, kept);

		assertTrue(parse(withoutOrigin).isError(),
				"an extent excluding the origin puts world spawn outside history");

		CompoundTag hugeRadius = save(skeleton);
		CompoundTag extent = hugeRadius.getCompound("extent").orElseThrow();
		extent.putInt("radiusRegions", CivilizedExtent.MAX_RADIUS_REGIONS + 1);
		hugeRadius.put("extent", extent);

		assertTrue(parse(hugeRadius).isError(),
				"a radius past the bound would grow the save without limit");
	}

	@Test
	void aSaveListingARegionTwiceIsRefused() {
		CompoundTag duplicated = save(SkeletonGenerator.generate(SEED, SIZING));
		ListTag members = membersOf(duplicated);
		members.add(members.getFirst());
		putMembers(duplicated, members);

		assertTrue(parse(duplicated).isError(), "the set would have swallowed the duplicate silently");
	}

	@Test
	void aVersionThisBuildCannotReadIsRefused() {
		CompoundTag fromTheFuture = save(SkeletonGenerator.generate(SEED, SIZING));
		fromTheFuture.putInt("dataVersion", Skeleton.DATA_VERSION + 1);

		assertTrue(parse(fromTheFuture).isError(), "a newer layout must not load as if it were ours");
	}

	@Test
	void anExtentCannotBeMutatedThroughTheSetItWasBuiltFrom() {
		Set<RegionPos> members = new HashSet<>(Set.of(ORIGIN, new RegionPos(1, 0)));
		CivilizedExtent extent = new CivilizedExtent(4, members);

		members.add(new RegionPos(2, 0));

		assertEquals(2, extent.size());
		assertTrue(!extent.contains(new RegionPos(2, 0)));
		assertThrows(UnsupportedOperationException.class,
				() -> extent.civilized().add(new RegionPos(3, 0)));
		assertThrows(UnsupportedOperationException.class,
				() -> extent.ordered().add(new RegionPos(3, 0)));
	}

	private static ListTag membersOf(CompoundTag save) {
		return save.getCompound("extent").orElseThrow().getList("civilized").orElseThrow();
	}

	private static void putMembers(CompoundTag save, ListTag members) {
		CompoundTag extent = save.getCompound("extent").orElseThrow();
		extent.put("civilized", members);
		save.put("extent", extent);
	}

	private static CompoundTag regionTag(int x, int z) {
		CompoundTag region = new CompoundTag();
		region.putInt("x", x);
		region.putInt("z", z);
		return region;
	}

	private static CompoundTag save(Skeleton skeleton) {
		return (CompoundTag) Skeleton.CODEC.encodeStart(NbtOps.INSTANCE, skeleton).getOrThrow();
	}

	private static DataResult<Skeleton> parse(CompoundTag tag) {
		return Skeleton.CODEC.parse(NbtOps.INSTANCE, tag);
	}

	private static Skeleton load(CompoundTag tag) {
		return parse(tag).getOrThrow();
	}
}
