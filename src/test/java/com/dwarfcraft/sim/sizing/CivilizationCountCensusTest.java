package com.dwarfcraft.sim.sizing;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.DwarfCraft;
import com.dwarfcraft.sim.harness.CivCensusRecord;
import com.dwarfcraft.sim.history.CivFounding;
import com.dwarfcraft.sim.history.PlacementPool;
import com.dwarfcraft.sim.lexicon.ShippedLexicon;
import com.dwarfcraft.sim.name.ShippedNameTypes;
import com.dwarfcraft.sim.race.ShippedCivTemplates;
import com.dwarfcraft.sim.race.ShippedRaces;
import com.dwarfcraft.sim.random.RandomScope;
import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.region.RegionScratch;
import com.dwarfcraft.sim.region.RegionSites;
import com.dwarfcraft.sim.region.RegionTables;
import com.dwarfcraft.sim.seed.RegionSeeds;
import com.dwarfcraft.sim.skeleton.Skeleton;
import com.dwarfcraft.sim.skeleton.SkeletonGenerator;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * AR15: <b>a census of how much world there is to put civilizations in</b>, reported rather than
 * asserted — the measurement {@link CivilizationCount}'s constants are derived from (§S3.2.1).
 *
 * <p>Not a test of behaviour. Nothing here fails on a number, because the point is to read the
 * ladder our own world sizes make: how many regions each of the nine shapes on the menu actually
 * civilizes, and how many settlements it actually founds in them. What it does assert is only that
 * the run happened and that every shape founded something — a census over an empty extent reports
 * zeroes that look like findings.
 *
 * <p><b>Why this census exists at all.</b> DF's civilization count is {@code min(40, 160 * tiles /
 * 66049)}, a linear term in <em>world tiles</em> under a cap. Neither number ports: a world tile is
 * not a region, so its 412.8 tiles per civilization is a density in a unit we do not have, and its
 * 40 is a saturation point measured against a ladder of world sizes that is not ours. What ports is
 * the shape. Where the shape lands has to be measured here.
 *
 * <p><b>Off unless asked for.</b> Nine shapes at four seeds founds every settlement of about 26,000
 * regions, and {@code build} must stay a build, so it is gated on an environment variable — Gradle
 * inherits the environment into the test JVM and does not forward {@code -D}:
 *
 * <pre>DWARFCRAFT_CIV_CENSUS=1 DWARFCRAFT_CIV_CENSUS_OUT=/tmp/civilizations.txt \
 *     ./gradlew test --tests '*CivilizationCountCensusTest' --rerun</pre>
 *
 * <p>{@code --rerun} because an environment variable is not a task input: a second census is
 * otherwise reported UP-TO-DATE and the previous run's numbers stay on disk looking current.
 *
 * <p><b>Sites, not history.</b> The pass here is {@link SkeletonGenerator} and then {@link
 * RegionSites} — the two stages that decide how much world there is — and stops before the annual
 * pass. That is not a shortcut: a civilization is placed at a founding site before year 1's first
 * history stage runs (§S3.3), so what a founding has to seat civilizations in is exactly what
 * exists at this point and nothing that happens afterwards adds to it.
 *
 * <p>Every run rewrites {@link CivCensusRecord}, which is what {@code CivilizationCountTest} reads
 * the shipped constants against. The record rather than any number in this class is the thing two
 * builds are compared on.
 */
class CivilizationCountCensusTest {
	private static final Logger LOGGER = LoggerFactory.getLogger(DwarfCraft.MOD_ID);

	/**
	 * Four worlds per shape, because one is a sample.
	 *
	 * <p>The first is the seed every other census in the tree founds at, so this run and {@code
	 * FoundingCensusTest} are reading the same world where they overlap. The other three are
	 * arbitrary and fixed — what varies between them is which regions the frontier keeps, which is
	 * the whole of the spread this census reports.
	 */
	private static final long[] SEEDS = {
			0x5EED_0F_DEC1_5105L, 0x1234_5678_9ABC_DEF0L, 0x0DDB_A11_C0FFEEL, -0x4321_0FED_CBA9_8765L};

	/** The pre-history dial's default. Irrelevant to site count, and pinned so the run is stated. */
	private static final int FOUNDED_THROUGH = 300;

	@Test
	@EnabledIfEnvironmentVariable(named = "DWARFCRAFT_CIV_CENSUS", matches = "1")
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

		// The ladder is what the derivation reads, and it is a ladder only if it is ordered by how
		// much civilized world each rung has. Sorted here rather than by the enum loops above,
		// because size and density both move it and neither ordering alone is the ladder.
		ladder.sort((left, right) -> Integer.compare(left.civilizedRegions, right.civilizedRegions));

		report(ladder, tables, (System.nanoTime() - started) / 1_000_000L);
	}

	/**
	 * One shape, founded at every seed: the regions it civilizes, the settlements it puts there, and
	 * — since T3.1 — the civilizations it actually seats in them.
	 *
	 * <p><b>The third of those is what §S3.2.1a said this census could not pin.</b> Settlements per
	 * civilization was unmeasurable while nothing placed a civilization: the census had the ceiling
	 * and the band's shape and no occupancy. It has one now, and it is a measurement rather than the
	 * arithmetic it would otherwise be, because the placement below is the real one — the same loop,
	 * the same pool, the same seats — and a founding that fell short of its dial would show up here as
	 * a smaller number rather than as the number the dial promised.
	 */
	private static Rung measure(WorldShape shape, RegionTables tables) {
		long civilized = 0;
		long sites = 0;
		long civilizations = 0;
		int fewestCivilized = Integer.MAX_VALUE;
		int mostCivilized = 0;
		int fewestSites = Integer.MAX_VALUE;
		int mostSites = 0;

		for (long seed : SEEDS) {
			Skeleton skeleton = SkeletonGenerator.generate(seed, shape.over(FOUNDED_THROUGH));
			List<RegionPos> extent = skeleton.extent().ordered();
			int seedSites = 0;

			for (RegionPos pos : extent) {
				seedSites += found(pos, seed, skeleton, tables);
			}

			int seedCivs = place(seed, shape, skeleton, tables);

			civilized += extent.size();
			sites += seedSites;
			civilizations += seedCivs;
			fewestCivilized = Math.min(fewestCivilized, extent.size());
			mostCivilized = Math.max(mostCivilized, extent.size());
			fewestSites = Math.min(fewestSites, seedSites);
			mostSites = Math.max(mostSites, seedSites);

			assertFalse(extent.isEmpty(), shape + " civilized nothing; a census of it would report a "
					+ "world that was never founded");
		}

		assertTrue(sites > 0, shape + " founded no settlements at any seed; there would be nowhere "
				+ "to place a civilization and the census cannot say so from a zero");

		return new Rung(shape,
				(int) Math.round(civilized / (double) SEEDS.length),
				(int) Math.round(sites / (double) SEEDS.length),
				(int) Math.round(civilizations / (double) SEEDS.length),
				fewestCivilized, mostCivilized, fewestSites, mostSites);
	}

	/**
	 * One world's civilizations, placed the way production places them (§S3.3) — the whole loop, under
	 * the attempt scope a first attempt runs under.
	 *
	 * <p>Nothing is written and nothing could be: {@link CivFounding#place} is handed tables, an
	 * extent and a stream, and there is no ledger or chronicle in reach of it.
	 */
	private static int place(long seed, WorldShape shape, Skeleton skeleton, RegionTables tables) {
		int asked = CivilizationCount.defaultFor(shape);

		try (RandomScope attempts = RandomScope.root(seed, "founding");
				RandomScope stream = attempts.push("attempt:0")) {
			return CivFounding.place(seed, 0, asked, tables, ShippedCivTemplates.load(),
					skeleton.extent(), stream).placement().size();
		}
	}

	/**
	 * One region's settlements, founded the way production founds them.
	 *
	 * <p>The scratch buffer is read for its site ids and dropped: this census keeps counters and
	 * never a region, because the largest shape on the ladder holds two thousand of them and a run
	 * that retained them would be measuring the heap rather than the world.
	 */
	private static int found(RegionPos pos, long seed, Skeleton skeleton, RegionTables tables) {
		RegionScratch scratch = new RegionScratch(pos, pos.id(seed), skeleton.isCivilized(pos), tables);

		try (RandomScope region = RandomScope.root(RegionSeeds.derive(seed, pos.x(), pos.z()),
				pos.toString())) {
			try (RandomScope sites = region.push("sites")) {
				RegionSites.found(scratch, skeleton, sites.random());
			}
		}

		return scratch.siteIds().size();
	}

	private static void report(List<Rung> ladder, RegionTables tables, long millis) throws IOException {
		List<String> lines = new ArrayList<>();
		lines.add("civilization-count census — " + SEEDS.length + " seeds per shape, "
				+ FOUNDED_THROUGH + "-year dial, " + millis + " ms");
		lines.add("");
		lines.add(String.format(Locale.ROOT, "%-16s %9s %11s %11s %9s %7s",
				"shape", "in radius", "civilized", "settlements", "sites/reg", "menu"));

		for (Rung rung : ladder) {
			SizingEstimate menu = rung.shape.over(FOUNDED_THROUGH).estimate();

			lines.add(String.format(Locale.ROOT, "%-16s %9d %11s %11s %9.2f %7d",
					rung.shape,
					rung.shape.size().regionsInRadius(),
					rung.civilizedRegions + spread(rung.fewestCivilized, rung.mostCivilized),
					rung.sites + spread(rung.fewestSites, rung.mostSites),
					rung.sites / (double) rung.civilizedRegions,
					menu.civilizedRegions()));
		}

		lines.add("");
		lines.add("the ladder spans " + ladder.getFirst().civilizedRegions + " to "
				+ ladder.getLast().civilizedRegions + " civilized regions ("
				+ String.format(Locale.ROOT, "%.1fx",
						ladder.getLast().civilizedRegions / (double) ladder.getFirst().civilizedRegions)
				+ ") and " + ladder.getFirst().sites + " to "
				+ ladder.stream().mapToInt(rung -> rung.sites).max().orElse(0) + " settlements");
		lines.add("pairings that can found a civilization: " + foundingRaces(tables));
		lines.add("");

		// The band the shipped constants put on the measured ladder, beside the seating bound it
		// has to stay inside. Reported rather than asserted here — CivilizationCountTest is where
		// this fails a build — because a census whose job is to supply the numbers cannot also be
		// the thing that refuses them.
		lines.add("the band CivilizationCount puts on this ladder (cap " + CivilizationCount.CAP
				+ ", floor " + CivilizationCount.FLOOR + ", saturating at "
				+ CivilizationCount.SATURATION_REGIONS + " regions):");
		lines.add(String.format(Locale.ROOT, "%-16s %9s %9s %9s %11s %9s",
				"shape", "measured", "expected", "seated", "settlements", "capitals"));

		for (Rung rung : ladder) {
			int measured = CivilizationCount.defaultForCivilizedRegions(rung.civilizedRegions);

			// "seated" is the placement's own count and "expected" is the dial's. They agree on every
			// rung of this ladder, and the column exists because the day they stop agreeing is the day
			// the capitals column stops being a measurement (§S3.2.1a).
			lines.add(String.format(Locale.ROOT, "%-16s %9d %9d %9d %11d %9s",
					rung.shape, measured, CivilizationCount.defaultFor(rung.shape), rung.civilizations,
					rung.sites,
					String.format(Locale.ROOT, "1 in %.0f",
							rung.sites / (double) Math.max(1, rung.civilizations))));
		}

		lines.add("");
		lines.add("settlements per civilization — T3.1's measurement, the number §S3.2.1a could not "
				+ "pin because nothing placed a civilization:");

		for (Rung rung : ladder) {
			lines.add(String.format(Locale.ROOT, "%-16s %11d settlements / %2d civilizations = %7.1f",
					rung.shape, rung.sites, rung.civilizations,
					rung.sites / (double) Math.max(1, rung.civilizations)));
		}

		for (String line : lines) {
			LOGGER.info("{}", line);
		}

		CivCensusRecord record = new CivCensusRecord(SEEDS.length, FOUNDED_THROUGH,
				ladder.stream().map(rung -> new CivCensusRecord.Rung(
						rung.shape, rung.civilizedRegions, rung.sites, rung.civilizations)).toList());
		record.write();
		LOGGER.info("wrote {}", CivCensusRecord.PATH);

		String out = System.getenv("DWARFCRAFT_CIV_CENSUS_OUT");

		if (out != null) {
			Files.writeString(Path.of(out), String.join("\n", lines) + "\n", StandardCharsets.UTF_8);
			LOGGER.info("wrote {}", out);
		}
	}

	/**
	 * (Template, people) pairs a civilization can be founded from (§S3.2.2) — the placement pool's
	 * whole membership, and the reading that {@link CivilizationCount#FLOOR} agrees with.
	 */
	private static int foundingRaces(RegionTables tables) {
		return PlacementPool.of(tables.races(), ShippedCivTemplates.load()).candidates().size();
	}

	private static String spread(int fewest, int most) {
		return fewest == most ? "" : " (" + fewest + ".." + most + ")";
	}

	/** One shape's measurement: the mean over the seeds, and the spread they came in at. */
	private record Rung(WorldShape shape, int civilizedRegions, int sites, int civilizations,
			int fewestCivilized, int mostCivilized, int fewestSites, int mostSites) {
	}
}
