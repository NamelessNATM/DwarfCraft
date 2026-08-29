package com.dwarfcraft.sim.territory;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.DwarfCraft;
import com.dwarfcraft.sim.harness.CivCensusRecord;
import com.dwarfcraft.sim.harness.TerritoryRadiusDerivation;
import com.dwarfcraft.sim.history.CivFounder;
import com.dwarfcraft.sim.history.CivFounding;
import com.dwarfcraft.sim.lexicon.ShippedLexicon;
import com.dwarfcraft.sim.name.ShippedNameTypes;
import com.dwarfcraft.sim.race.ShippedCivTemplates;
import com.dwarfcraft.sim.race.ShippedRaces;
import com.dwarfcraft.sim.random.RandomScope;
import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.region.RegionSurvey;
import com.dwarfcraft.sim.region.TestGround;
import com.dwarfcraft.sim.region.RegionTables;
import com.dwarfcraft.sim.sizing.CivDensity;
import com.dwarfcraft.sim.sizing.CivilizationCount;
import com.dwarfcraft.sim.sizing.WorldShape;
import com.dwarfcraft.sim.sizing.WorldSize;
import com.dwarfcraft.sim.skeleton.CivilizedExtent;
import com.dwarfcraft.sim.skeleton.Skeleton;
import com.dwarfcraft.sim.skeleton.SkeletonGenerator;
import com.dwarfcraft.sim.ethics.ShippedRegistries;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * AR15: <b>what a territory radius actually claims</b>, reported rather than asserted — the
 * measurement §S3.4 asked for and the ladder {@link TerritoryStamp#RADIUS_REGIONS} is read off.
 *
 * <p>Not a test of behaviour. Nothing here fails on a number. It founds every shape on the sizing
 * menu at four seeds, stamps every candidate radius around the seats the real placement dealt, and
 * reports what each one covers — because the two things a radius decides are how much of a world is
 * claimed at all and how hard the claims overlap, and neither is legible from the constant.
 *
 * <p><b>The derivation is unclipped and this census is not</b>, and the gap between them is the
 * point of running it. {@link TerritoryRadiusDerivation} matches the ladders on claim area, which is
 * a property of the radius alone; the numbers below are what a founded world actually stamps, after
 * the civilized extent has clipped every seat near the frontier. The first is what the constant is
 * chosen by; the second is what a player gets.
 *
 * <p><b>Off unless asked for</b>, in the shape {@code CivilizationCountCensusTest} uses — Gradle
 * inherits the environment into the test JVM and does not forward {@code -D}:
 *
 * <pre>DWARFCRAFT_TERRITORY_CENSUS=1 DWARFCRAFT_TERRITORY_CENSUS_OUT=/tmp/territory.txt \
 *     ./gradlew test --tests '*TerritoryRadiusCensusTest' --rerun</pre>
 *
 * <p>Cheaper than the civilization census by the whole region tier: this needs the Skeleton and the
 * placement, and no settlement is founded, because a claim is stamped around a seat and a seat is
 * dealt before any region exists (§S3.3).
 */
class TerritoryRadiusCensusTest {
	private static final Logger LOGGER = LoggerFactory.getLogger(DwarfCraft.MOD_ID);

	/** The census's own seeds, which are {@code CivilizationCountCensusTest}'s. */
	private static final long[] SEEDS = {
			0x5EED_0F_DEC1_5105L, 0x1234_5678_9ABC_DEF0L, 0x0DDB_A11_C0FFEEL, -0x4321_0FED_CBA9_8765L};

	/** The pre-history dial's default. Irrelevant to seats and claims, and pinned so the run is stated. */
	private static final int FOUNDED_THROUGH = 300;

	/** Radii worth reporting: the shipped one with room either side of it. */
	private static final int[] CANDIDATES = {2, 3, 4, 5, 6, 7, 8};

	@Test
	@EnabledIfEnvironmentVariable(named = "DWARFCRAFT_TERRITORY_CENSUS", matches = "1")
	void report() throws IOException {
		RegionTables tables = RegionTables.of(
				ShippedLexicon.load(), ShippedNameTypes.load(), ShippedRaces.load());
		List<Rung> ladder = new ArrayList<>();
		long started = System.nanoTime();

		for (WorldSize size : WorldSize.values()) {
			for (CivDensity density : CivDensity.values()) {
				ladder.add(measure(new WorldShape(size, density), tables));
			}
		}

		ladder.sort((left, right) -> Integer.compare(left.civilizedRegions, right.civilizedRegions));
		report(ladder, (System.nanoTime() - started) / 1_000_000L);
	}

	/** One shape, founded at every seed, at every candidate radius. */
	private static Rung measure(WorldShape shape, RegionTables tables) {
		long civilized = 0;
		long civilizations = 0;
		double[] covered = new double[CANDIDATES.length];
		double[] claimed = new double[CANDIDATES.length];

		for (long seed : SEEDS) {
			Skeleton skeleton = SkeletonGenerator.generate(seed, shape.over(FOUNDED_THROUGH));
			CivilizedExtent extent = skeleton.extent();
			List<RegionPos> seats = seats(seed, shape, extent, tables);

			assertFalse(extent.civilized().isEmpty(), shape + " civilized nothing");
			assertTrue(!seats.isEmpty(), shape + " seated no civilization; there is no claim to census");

			civilized += extent.size();
			civilizations += seats.size();

			for (int i = 0; i < CANDIDATES.length; i++) {
				Set<RegionPos> union = new HashSet<>();
				long stamped = 0;

				for (RegionPos seat : seats) {
					Set<RegionPos> claim = TerritoryStamp.disc(seat, CANDIDATES[i], extent);
					stamped += claim.size();
					union.addAll(claim);
				}

				covered[i] += union.size() / (double) extent.size();
				claimed[i] += stamped / (double) extent.size();
			}
		}

		for (int i = 0; i < CANDIDATES.length; i++) {
			covered[i] /= SEEDS.length;
			claimed[i] /= SEEDS.length;
		}

		return new Rung(shape, (int) Math.round(civilized / (double) SEEDS.length),
				(int) Math.round(civilizations / (double) SEEDS.length), covered, claimed);
	}

	/** Where this world's civilizations were seated, by the placement production uses (§S3.3). */
	private static List<RegionPos> seats(long seed, WorldShape shape, CivilizedExtent extent,
			RegionTables tables) {
		int asked = CivilizationCount.defaultFor(shape);
		List<RegionPos> seats = new ArrayList<>();

		try (RandomScope attempts = RandomScope.root(seed, "founding");
				RandomScope stream = attempts.push("attempt:0")) {
			CivFounding.Roster roster = CivFounding.place(seed, 0, asked, tables,
					ShippedCivTemplates.load(), ShippedRegistries.values(), extent, RegionSurvey.UNSURVEYED, TestGround.EVERYWHERE, stream).placement();

			for (CivFounder.Founding founding : roster.founded()) {
				seats.add(founding.site().position());
			}
		}

		return seats;
	}

	private static void report(List<Rung> ladder, long millis) throws IOException {
		CivCensusRecord census = CivCensusRecord.load();
		List<String> lines = new ArrayList<>();

		lines.add("territory-radius census — " + SEEDS.length + " seeds per shape, " + millis + " ms");
		lines.add("");
		lines.add("DF's ladder, for the quantity the radius is derived from — a founding");
		lines.add("civilization's claim over the map area per civilization (above 1.00 means the");
		lines.add("world's claims overlap):");

		double[] df = TerritoryRadiusDerivation.dfRatios();
		String[] sizes = {"pocket", "smaller", "small", "medium", "large"};

		for (int i = 0; i < df.length; i++) {
			lines.add(String.format(Locale.ROOT, "  %-8s %6d tiles / %2d civilizations   ratio %6.2f",
					sizes[i], TerritoryRadiusDerivation.DF_MAP_TILES[i],
					TerritoryRadiusDerivation.DF_CIVILIZATIONS[i], df[i]));
		}

		lines.add("");
		lines.add(String.format(Locale.ROOT, "the middle of that ladder is %.2f, and the middle of "
				+ "ours is %s", TerritoryRadiusDerivation.dfMiddleRatio(),
				TerritoryRadiusDerivation.middleRung(census).shape()));
		lines.add("the derivation picks radius " + TerritoryRadiusDerivation.pick(census)
				+ " regions; this build stamps " + TerritoryStamp.RADIUS_REGIONS);
		lines.add("");
		lines.add("what each radius actually claims, after the extent clips it:");
		lines.add("");

		StringBuilder header = new StringBuilder(String.format(Locale.ROOT, "%-16s %9s %5s",
				"shape", "civilized", "civs"));

		for (int candidate : CANDIDATES) {
			header.append(String.format(Locale.ROOT, " %11s", "r=" + candidate));
		}

		lines.add(header + "     (covered / stamped)");

		for (Rung rung : ladder) {
			StringBuilder row = new StringBuilder(String.format(Locale.ROOT, "%-16s %9d %5d",
					rung.shape, rung.civilizedRegions, rung.civilizations));

			for (int i = 0; i < CANDIDATES.length; i++) {
				row.append(String.format(Locale.ROOT, " %4.0f%%/%5.2f",
						100.0 * rung.covered[i], rung.claimed[i]));
			}

			lines.add(row.toString());
		}

		lines.add("");
		lines.add("covered: the share of the civilized world claimed by somebody.");
		lines.add("stamped: claims summed over civilizations, over the civilized world — the same");
		lines.add("         quantity as DF's ladder above, measured after clipping.");

		for (String line : lines) {
			LOGGER.info("{}", line);
		}

		String out = System.getenv("DWARFCRAFT_TERRITORY_CENSUS_OUT");

		if (out != null) {
			Files.writeString(Path.of(out), String.join("\n", lines) + "\n", StandardCharsets.UTF_8);
			LOGGER.info("wrote {}", out);
		}
	}

	/** One shape's measurement, averaged over the census's seeds. */
	private record Rung(WorldShape shape, int civilizedRegions, int civilizations, double[] covered,
			double[] claimed) {
	}
}
