package com.dwarfcraft.sim.territory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.harness.SourceScan;
import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.region.RegionNeighbourhood;
import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.skeleton.CivilizedExtent;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * F2.7's guard: <b>the stamp radius is one named constant</b> (§59.11's test bill).
 *
 * <p>DF hardcodes 16 at all seventeen stamp sites, and the entry's finding is that the number is
 * doing two jobs: it is how far influence reaches, and — because a region's claim state is written
 * by sites outside it — it is also the distance a region generated on demand has to look before it
 * can say anything true about itself. <b>The defect the bill names is that number appearing in two
 * places.</b> Two constants that agree today are not the same property as one constant: raising the
 * radius alone leaves regions silently missing the claims that reach into them, and nothing on
 * either side reports it.
 *
 * <p>So this asserts the identity three ways — the values are equal, the source says why they are
 * equal rather than repeating the literal, and the distance actually bounds what can reach a region.
 * The last one is what makes the first two worth having: a shared constant that was the wrong size
 * would pass both of the others.
 */
class TheStampRadiusIsOneNumberTest {
	private static final long SEED = 0x3C1F_0008L;

	private static final CivId ONE = CivId.of(SEED, 0);

	/** One number, read from both sides. */
	@Test
	void theLoadDistanceIsTheInfluenceRadius() {
		assertEquals(TerritoryStamp.RADIUS_REGIONS, RegionNeighbourhood.LOAD_DISTANCE_REGIONS);
	}

	/**
	 * And it is one number rather than two that agree. Written as a source scan because equality of
	 * values is exactly what a second literal would also satisfy.
	 */
	@Test
	void theLoadDistanceIsDefinedAsTheRadiusRatherThanRepeatingIt() {
		String code = SourceScan.code(read(
				Path.of("src/main/java/com/dwarfcraft/sim/region/RegionNeighbourhood.java")));

		assertTrue(code.contains("TerritoryStamp.RADIUS_REGIONS"),
				"the neighbourhood-load distance no longer reads the influence radius; whatever it "
						+ "reads instead is a second number that can drift from it (§59.11)");
		assertFalse(Pattern.compile("=\\s*\\d+\\s*;").matcher(code).find(),
				"the neighbourhood-load distance is written as a literal. It is the influence "
						+ "radius, and the two must be unable to disagree");

		assertEquals(Set.of("TerritoryStamp.java"),
				SourceScan.filesMatching(Pattern.compile("\\bRADIUS_REGIONS\\s*=")),
				"the influence radius is declared in more than one file");
	}

	/**
	 * What the distance is for. A site further out than the load distance cannot touch a region, and
	 * one exactly at it can — so a neighbourhood of this size is both sufficient and not slack.
	 */
	@Test
	void aSiteJustInsideTheDistanceReachesAndOneJustOutsideDoesNot() {
		int reach = RegionNeighbourhood.LOAD_DISTANCE_REGIONS;
		RegionPos region = new RegionPos(0, 0);
		CivilizedExtent extent = extent(reach + 4);

		RegionPos inside = new RegionPos(reach, 0);
		RegionPos outside = new RegionPos(reach + 1, 0);

		assertTrue(RegionNeighbourhood.around(region).contains(inside));
		assertFalse(RegionNeighbourhood.around(region).contains(outside));

		assertEquals(List.of(ONE),
				Territory.EMPTY.with(ONE, TerritoryStamp.of(inside, extent)).influencers(region),
				"a site at exactly the load distance does not reach the region, so the "
						+ "neighbourhood is larger than it needs to be");
		assertEquals(List.of(),
				Territory.EMPTY.with(ONE, TerritoryStamp.of(outside, extent)).influencers(region),
				"a site outside the load distance reaches the region anyway, so a region that "
						+ "loaded its neighbourhood would still be missing a claim");
	}

	/**
	 * The same statement made against the rebuild rather than against the geometry: a world whose
	 * sites are all further out than the load distance rebuilds this region as claimed by nobody, and
	 * that is the correct answer rather than a truncated one.
	 */
	@Test
	void aRegionRebuiltFromItsNeighbourhoodMissesNothingThatCanReachIt() {
		int reach = RegionNeighbourhood.LOAD_DISTANCE_REGIONS;
		RegionPos region = new RegionPos(0, 0);
		CivilizedExtent extent = extent(reach * 3);

		Map<CivId, List<RegionPos>> far = Map.of(ONE, List.of(new RegionPos(reach + 1, reach + 1)));
		Map<CivId, List<RegionPos>> near = Map.of(ONE, List.of(new RegionPos(reach, 0)));

		assertEquals(TerritoryStamp.rebuild(far, extent).influencers(region),
				TerritoryStamp.rebuildAround(region, far, extent).influencers(region));
		assertEquals(TerritoryStamp.rebuild(near, extent).influencers(region),
				TerritoryStamp.rebuildAround(region, near, extent).influencers(region));
		assertEquals(List.of(ONE), TerritoryStamp.rebuildAround(region, near, extent)
				.influencers(region), "the near site should reach this region");
	}

	private static String read(Path path) {
		try {
			return Files.readString(path);
		} catch (IOException failure) {
			throw new UncheckedIOException("cannot read " + path.toAbsolutePath(), failure);
		}
	}

	/** A square civilized world of the given radius in regions, every region inside it civilized. */
	private static CivilizedExtent extent(int radius) {
		Set<RegionPos> regions = new HashSet<>();

		for (int x = -radius; x <= radius; x++) {
			for (int z = -radius; z <= radius; z++) {
				regions.add(new RegionPos(x, z));
			}
		}

		return new CivilizedExtent(radius, regions);
	}
}
