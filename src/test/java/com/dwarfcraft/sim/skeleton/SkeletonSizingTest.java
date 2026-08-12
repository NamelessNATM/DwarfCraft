package com.dwarfcraft.sim.skeleton;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.sizing.CivDensity;
import com.dwarfcraft.sim.sizing.SizingEstimate;
import com.dwarfcraft.sim.sizing.WorldShape;
import com.dwarfcraft.sim.sizing.WorldSize;
import com.dwarfcraft.sim.sizing.WorldSizing;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;

import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;

/**
 * The Skeleton is built from the dials the player set (§S7.1b), and from nothing else.
 *
 * <p>The failure this is really guarding against is a world that quietly ignores the menu. There
 * used to be a seed-derived radius here, and a generator that keeps one of those behind a player's
 * choice produces the least debuggable bug in the feature: a Large world that came out small, with
 * a menu that swears it asked for Large and a save that agrees with neither.
 */
class SkeletonSizingTest {
	private static final Logger LOG = LoggerFactory.getLogger("dwarfcraft-sizing");

	private static final int YEARS = 300;

	/**
	 * The radius is the dial. Not influenced by the seed, not drawn, not clamped on the way through
	 * — every seed produces exactly the radius the size asked for.
	 */
	@Test
	void theRadiusIsTheDialAndNotTheSeed() {
		for (WorldSize size : WorldSize.values()) {
			for (long seed = 0; seed < 20; seed++) {
				Skeleton skeleton = SkeletonGenerator.generate(seed,
						new WorldShape(size, CivDensity.NORMAL).over(YEARS));

				assertEquals(size.radiusRegions(), skeleton.extent().radiusRegions(),
						() -> "a " + size.getSerializedName() + " world came out at radius "
								+ skeleton.extent().radiusRegions());
			}
		}
	}

	/**
	 * Density is the other dial and it moves a different thing: the same radius, more of it
	 * civilized. Boundary and density are orthogonal, and this is what that means concretely.
	 */
	@Test
	void densityFillsTheSameBoundaryRatherThanMovingIt() {
		int sparse = civilized(CivDensity.SPARSE);
		int normal = civilized(CivDensity.NORMAL);
		int crowded = civilized(CivDensity.CROWDED);

		LOG.info("medium world: {} civilized regions sparse, {} normal, {} crowded",
				sparse, normal, crowded);

		assertTrue(sparse < normal, () -> sparse + " sparse regions is not fewer than " + normal);
		assertTrue(normal < crowded, () -> normal + " normal regions is not fewer than " + crowded);

		for (CivDensity density : CivDensity.values()) {
			assertEquals(WorldSize.MEDIUM.radiusRegions(),
					SkeletonGenerator.generate(1L, new WorldShape(WorldSize.MEDIUM, density).over(YEARS))
							.extent().radiusRegions(),
					"density moved the boundary, which is the one thing it must not do");
		}
	}

	/**
	 * The menu's estimate and the generator's result have to describe the same world. Membership is
	 * a per-region draw, so they never match exactly — but a systematic gap means the two have come
	 * apart, and every number the player was shown is then wrong by that factor.
	 */
	@Test
	void theEstimateAgreesWithTheWorldItPredicted() {
		for (WorldSize size : WorldSize.values()) {
			for (CivDensity density : CivDensity.values()) {
				WorldSizing sizing = new WorldShape(size, density).over(YEARS);
				SizingEstimate estimate = sizing.estimate();
				long total = 0;
				int seeds = 8;

				for (long seed = 0; seed < seeds; seed++) {
					total += SkeletonGenerator.generate(seed, sizing).extent().size();
				}

				double actual = (double) total / seeds;
				double drift = Math.abs(actual - estimate.civilizedRegions()) / estimate.civilizedRegions();

				LOG.info("{}/{}: estimated {} civilized regions, generated {} on average ({}% out)",
						size.getSerializedName(), density.getSerializedName(),
						estimate.civilizedRegions(), Math.round(actual), Math.round(drift * 100));

				assertTrue(drift < 0.10,
						() -> "the menu estimated " + estimate.civilizedRegions() + " civilized regions "
								+ "and the generator produced about " + Math.round(actual)
								+ "; the estimate and the generator have come apart");
			}
		}
	}

	/**
	 * A world created before the sizing menu existed still loads, keeps the exact extent it was
	 * founded with, and gains a shape that describes it (§S6.5).
	 */
	@Test
	void aVersionOneSaveLoadsWithItsShapeReconstructed() {
		// The v1 layout, written by hand: it is what is already on players' disks, and a fixture
		// that produced it through the current writer would not be testing the old bytes at all.
		Skeleton current = SkeletonGenerator.generate(7L,
				new WorldShape(WorldSize.SMALL, CivDensity.NORMAL).over(YEARS));
		CompoundTag v1 = new CompoundTag();
		v1.putInt("dataVersion", 1);
		v1.putLong("worldSeed", current.worldSeed());
		v1.put("extent", CivilizedExtent.CODEC.encodeStart(NbtOps.INSTANCE, current.extent()).getOrThrow());

		Skeleton loaded = Skeleton.CODEC.parse(NbtOps.INSTANCE, v1).getOrThrow();

		assertEquals(current.extent(), loaded.extent(), "an old world must keep its own civilization");
		assertEquals(current.worldSeed(), loaded.worldSeed());
		assertEquals(new WorldShape(WorldSize.SMALL, CivDensity.NORMAL), loaded.shape());

		// And it is written back in the current layout, so the old format disappears as worlds are
		// re-saved rather than being carried in the writer (§S6.5).
		CompoundTag rewritten = (CompoundTag) Skeleton.CODEC.encodeStart(NbtOps.INSTANCE, loaded).getOrThrow();
		assertEquals(Skeleton.DATA_VERSION, rewritten.getIntOr("dataVersion", -1));
		assertNotEquals(1, rewritten.getIntOr("dataVersion", -1));
	}

	/**
	 * The extent stays a bounded thing in the save at the largest world the menu offers.
	 *
	 * <p>{@link CivilizedExtent#MAX_RADIUS_REGIONS} went from 8 to 31 to carry §S7.1b's 200-player
	 * reference point, which is roughly fourteen times the coordinates. The bound exists so the extent
	 * does not grow with the world border; this is the check that it is still doing that job at the
	 * new number rather than merely at the old one.
	 */
	@Test
	void theLargestExtentIsStillSmallOnDisk() {
		Skeleton largest = SkeletonGenerator.generate(0L,
				new WorldShape(WorldSize.LARGE, CivDensity.CROWDED).over(YEARS));
		int bytes = gzipped(largest);

		LOG.info("largest offered world: radius {}, {} civilized regions, {} B on disk",
				largest.extent().radiusRegions(), largest.extent().size(), bytes);

		assertEquals(CivilizedExtent.MAX_RADIUS_REGIONS, largest.extent().radiusRegions(),
				"the largest world the menu offers must be the largest the extent can encode");

		// Generous on purpose: this catches the extent becoming a per-region record, not a few
		// hundred bytes of drift. For scale, one witnessed region's figures cost 8 kB on their own.
		assertTrue(bytes < 64 * 1024,
				() -> "the whole Skeleton costs " + bytes + " B on disk, which is no longer the "
						+ "bounded coordinate list §S4 assumes");
	}

	private static int civilized(CivDensity density) {
		return SkeletonGenerator.generate(1L, new WorldShape(WorldSize.MEDIUM, density).over(YEARS))
				.extent().size();
	}

	/** The Skeleton as {@code SavedDataStorage} writes it: its codec's output, gzipped. */
	private static int gzipped(Skeleton skeleton) {
		CompoundTag tag = (CompoundTag) Skeleton.CODEC.encodeStart(NbtOps.INSTANCE, skeleton).getOrThrow();
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();

		try (DataOutputStream out = new DataOutputStream(
				new java.util.zip.GZIPOutputStream(bytes))) {
			NbtIo.write(tag, out);
		} catch (IOException failed) {
			throw new UncheckedIOException(failed);
		}

		return bytes.size();
	}
}
