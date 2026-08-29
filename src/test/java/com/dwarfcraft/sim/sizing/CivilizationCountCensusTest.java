package com.dwarfcraft.sim.sizing;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.DwarfCraft;
import com.dwarfcraft.sim.actor.ActorRoster;
import com.dwarfcraft.sim.figure.DraftBook;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.harness.CivCensusRecord;
import com.dwarfcraft.sim.history.Chronicle;
import com.dwarfcraft.sim.history.CivFounder;
import com.dwarfcraft.sim.history.CivFounding;
import com.dwarfcraft.sim.history.FoundingAbort;
import com.dwarfcraft.sim.history.FoundingAttempts;
import com.dwarfcraft.sim.history.FoundingWatch;
import com.dwarfcraft.sim.history.PlacementPool;
import com.dwarfcraft.sim.history.PreHistory;
import com.dwarfcraft.sim.history.RejectPolicy;
import com.dwarfcraft.sim.history.WorldHistory;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.lexicon.ShippedLexicon;
import com.dwarfcraft.sim.name.ShippedNameTypes;
import com.dwarfcraft.sim.race.CivTemplates;
import com.dwarfcraft.sim.race.ShippedCivTemplates;
import com.dwarfcraft.sim.race.ShippedRaces;
import com.dwarfcraft.sim.random.RandomScope;
import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.region.RegionScratch;
import com.dwarfcraft.sim.region.RegionSites;
import com.dwarfcraft.sim.region.RegionSurvey;
import com.dwarfcraft.sim.region.TestGround;
import com.dwarfcraft.sim.region.RegionTables;
import com.dwarfcraft.sim.seed.RegionSeeds;
import com.dwarfcraft.sim.skeleton.Skeleton;
import com.dwarfcraft.sim.skeleton.SkeletonGenerator;
import com.dwarfcraft.sim.stage.AnnualCycle;
import com.dwarfcraft.sim.stage.StageMachine;
import com.dwarfcraft.sim.territory.Frontier;
import com.dwarfcraft.sim.territory.Territory;
import com.dwarfcraft.sim.territory.TerritoryStamp;
import com.dwarfcraft.sim.worklist.WorkListScope;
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
 *
 * <h2>What a founding produces, and not only what it has room for (T5.1)</h2>
 *
 * <p>The census began as a measurement of <em>how much world there is</em> — regions and settlements
 * — because that was all there was to measure. It now runs the founding itself, so it reports what
 * the founding does with that room: the civilizations seated and the rulers on them, the attempts
 * the reject loop spent getting there, the regions those civilizations claim and the edge of what
 * they claim, and — after the three centuries the dial asks for — how many of them are still
 * standing.
 *
 * <p><b>The pass is still not the whole founding, and the boundary moved rather than dissolved.</b>
 * The region tier's years are not run: this founds every settlement of about 26,000 regions and then
 * stops, because settlements are what bounds the civilization count and stepping them for three
 * centuries would be days of work rather than minutes. What <em>is</em> run for three centuries is
 * the world tier — one figure per civilization — which is what the dissolution column needs and is
 * two orders of magnitude cheaper than the region tier it sits beside.
 *
 * <p><b>Two of the columns are zero and are reported anyway.</b> Site governments are unbuilt
 * (§S3.5) and no settlement on this ladder is governed; that zero is the state of the system, and a
 * census that omitted the column would read as one that never asked.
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

	/**
	 * The pre-history dial's default. Irrelevant to site count, and the span the dissolution column
	 * below is read at — a world is founded through three centuries and what is left standing at the
	 * end of them is what a player would open.
	 */
	private static final int FOUNDED_THROUGH = 300;

	/** Loaded once. The placement asks for it per attempt, and a census re-reading a file per world
	 * would be timing the disk. */
	private static final CivTemplates TEMPLATES = ShippedCivTemplates.load();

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
		long rulers = 0;
		long attempts = 0;
		long claimed = 0;
		long overlap = 0;
		long frontier = 0;
		long dissolved = 0;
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

			Founding founding = place(seed, shape, skeleton, tables);

			civilized += extent.size();
			sites += seedSites;
			civilizations += founding.civilizations();
			rulers += founding.rulers();
			attempts += founding.attempts();
			claimed += founding.claimedRegions();
			overlap += founding.overlappingClaims();
			frontier += founding.frontierRegions();
			dissolved += founding.dissolved();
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
				(int) rulers, (int) attempts,
				(int) Math.round(claimed / (double) SEEDS.length),
				(int) Math.round(overlap / (double) SEEDS.length),
				(int) Math.round(frontier / (double) SEEDS.length),
				(int) dissolved,
				fewestCivilized, mostCivilized, fewestSites, mostSites);
	}

	/**
	 * One world's founding, run the way production runs it (§S3.2.4, §S3.3): the reject-and-re-roll
	 * loop, the real placement inside it, and then the three centuries of world-tier years the
	 * accepted attempt is given.
	 *
	 * <p><b>The loop rather than a bare attempt, because the retries are one of the numbers.</b> T3.1
	 * measured a single {@code attempt:0} and could not have reported a re-roll if one had happened;
	 * this goes through {@link FoundingAttempts#found} under the shipped {@link RejectPolicy#DEFAULT},
	 * so a rung whose worlds are re-rolled says so in the census instead of looking like a rung whose
	 * worlds are cheap.
	 *
	 * <p>Nothing is written to a save and nothing could be: the placement is handed tables, an extent
	 * and a stream, and the years below run over an in-memory chronicle and a book of the drafts the
	 * placement produced.
	 */
	private static Founding place(long seed, WorldShape shape, Skeleton skeleton,
			RegionTables tables) {
		int asked = CivilizationCount.defaultFor(shape);

		FoundingAttempts.Founded<CivFounding.Roster> world = FoundingAttempts.found(seed,
				RejectPolicy.DEFAULT, FoundingAbort.never(), FoundingWatch.none(),
				(stream, attempt) -> CivFounding.place(seed, 0, asked, tables, TEMPLATES,
						ShippedRegistries.values(), skeleton.extent(), RegionSurvey.UNSURVEYED, TestGround.EVERYWHERE, stream),
				FoundingAttempts.Years.none());

		CivFounding.Roster roster = world.world();
		Territory territory = Territory.EMPTY;
		Set<FigureId> rulers = new HashSet<>();
		int stamped = 0;

		for (CivFounder.Founding founding : roster.founded()) {
			territory = territory.with(founding.civilization().id(), founding.claim());
			rulers.add(founding.ruler().id());
			stamped += founding.claim().influence().size();
		}

		int frontier = 0;

		for (Territory.Holding holding : territory.holdings()) {
			frontier += Frontier.of(territory, holding.civ()).size();
		}

		// Claims overlap freely and nothing resolves it (§S3.4), so the two readings differ and the
		// difference is the overlap rather than a defect: what every civilization claims between them,
		// against the ground at least one of them claims.
		return new Founding(roster.size(), rulers.size(), world.attempts(),
				territory.influencedRegions(), stamped - territory.influencedRegions(), frontier,
				dissolved(seed, roster, tables));
	}

	/**
	 * How many of {@code roster}'s civilizations are gone by the end of the pre-history — the
	 * dissolution predicate (§S3.6.1) run the way the annual pass runs it, over the whole ladder
	 * rather than over the one world T4.1b measured.
	 *
	 * <p><b>The book is the founding's own drafts and not a ledger, which is the one substitution
	 * here and it is a substitution of the store rather than of the people.</b> {@code LedgerBook}
	 * needs a {@code FigureLedger}, and minting into one goes through a package-private door the
	 * commit owns; the drafts are the same rulers, carry the same birth years and the same peoples,
	 * and liveness comes off the book either way — so the aging pass ages the same men and the
	 * predicate asks about the same ids. What is not exercised is the ledger's own resolve, which is
	 * {@code RulersDieOfAgeTest}'s and not a census's.
	 *
	 * <p>Cheap next to the rest of the run: the world tier holds one figure per civilization, so this
	 * is at most nine people stepped three hundred times, against the two thousand regions above.
	 */
	private static int dissolved(long seed, CivFounding.Roster roster, RegionTables tables) {
		if (roster.founded().isEmpty()) {
			return 0;
		}

		Chronicle chronicle = Chronicle.inMemory(WorldHistory.EMPTY);
		List<FigureDraft> rulers = new ArrayList<>();

		for (CivFounder.Founding founding : roster.founded()) {
			chronicle.record(founding.civilization());
			chronicle.record(founding.reign());
			chronicle.record(founding.office());
			rulers.add(founding.ruler());
		}

		StageMachine machine = AnnualCycle.machine();
		WorkListScope scope = PreHistory.worldScope(chronicle, ActorRoster.EMPTY,
				new DraftBook(rulers), tables.races());

		try (RandomScope world = RandomScope.root(seed, "global")) {
			for (int year = CivFounding.FOUNDING_YEAR; year <= FOUNDED_THROUGH; year++) {
				PreHistory.runYear(machine, scope, year, world);
			}
		}

		return roster.size() - chronicle.state().civilizationsIn(FOUNDED_THROUGH).size();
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

		lines.add("");
		lines.add("what the founding seated, and what was left of it three centuries later (T5.1). "
				+ "rulers, attempts and dissolved are totals over all " + SEEDS.length + " seeds, "
				+ "against the seats those seeds offered; the rest are means:");
		lines.add(String.format(Locale.ROOT, "%-16s %8s %12s %9s %9s %14s",
				"shape", "founded", "rulers", "attempts", "re-rolls", "dissolved"));

		for (Rung rung : ladder) {
			int seats = rung.civilizations * SEEDS.length;

			lines.add(String.format(Locale.ROOT, "%-16s %8d %7d of %2d %9d %9d %7d of %2d",
					rung.shape, rung.civilizations, rung.rulers, seats, rung.attempts,
					rung.attempts - SEEDS.length, rung.dissolved, seats));
		}

		lines.add("");
		lines.add("re-rolls over the whole ladder: " + retries(ladder) + " rejected attempts across "
				+ (ladder.size() * SEEDS.length) + " founded worlds");

		lines.add("");
		lines.add("what a radius of " + TerritoryStamp.RADIUS_REGIONS + " regions actually claims — "
				+ "an unclipped claim is " + square(TerritoryStamp.RADIUS_REGIONS) + " regions with "
				+ "a frontier ring of " + ring(TerritoryStamp.RADIUS_REGIONS) + ", and what follows "
				+ "is what the civilized extent leaves of that. 'rows' counts claimed regions once "
				+ "per claimant, 'union' counts ground claimed by anybody once:");
		lines.add(String.format(Locale.ROOT, "%-16s %6s %8s %8s %9s %9s %10s %9s",
				"shape", "union", "overlap", "rows", "per claim", "of 169", "frontier", "of rows"));

		for (Rung rung : ladder) {
			int rows = rung.claimedRegions + rung.overlappingClaims;
			double perClaim = rows / (double) Math.max(1, rung.civilizations);

			lines.add(String.format(Locale.ROOT,
					"%-16s %6d %8d %8d %9.1f %8.0f%% %10d %8.0f%%",
					rung.shape, rung.claimedRegions, rung.overlappingClaims, rows, perClaim,
					100.0 * perClaim / square(TerritoryStamp.RADIUS_REGIONS), rung.frontierRegions,
					100.0 * rung.frontierRegions / Math.max(1, rows)));
		}

		lines.add("");
		lines.add("and what share of the civilized world that union is:");

		for (Rung rung : ladder) {
			lines.add(String.format(Locale.ROOT, "%-16s %6d of %6d civilized regions = %5.1f%%",
					rung.shape, rung.claimedRegions, rung.civilizedRegions,
					100.0 * rung.claimedRegions / rung.civilizedRegions));
		}

		lines.add("");
		lines.add("site governments (§S3.5): 0 minted, all " + sites(ladder) + " settlements "
				+ "ungoverned. The zero is structural rather than a sample: a government takes a site "
				+ "as its object and is minted atomically with founding one, CivFounder.Founding "
				+ "carries a civilization, a ruler, a reign, an office and a claim and no sixth "
				+ "thing, and no pass founds a civ-owned site. Reported rather than omitted, because "
				+ "an absent column reads as a column nobody ran.");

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

	/** Attempts beyond the kept one, over the whole ladder: the rejections §S3.2.4's loop threw away. */
	private static int retries(List<Rung> ladder) {
		int rejected = 0;

		for (Rung rung : ladder) {
			rejected += rung.attempts - SEEDS.length;
		}

		return rejected;
	}

	/** Settlements founded across the ladder, over every seed — the denominator of the line above. */
	private static long sites(List<Rung> ladder) {
		long total = 0;

		for (Rung rung : ladder) {
			total += (long) rung.sites * SEEDS.length;
		}

		return total;
	}

	/** Regions in an unclipped claim of {@code radius} under the metric the stamp is measured in. */
	private static int square(int radius) {
		return (2 * radius + 1) * (2 * radius + 1);
	}

	/** Regions on its outer ring, which is its frontier where the extent has clipped nothing. */
	private static int ring(int radius) {
		return square(radius) - square(radius - 1);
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

	/**
	 * One shape's measurement: the mean over the seeds, and the spread they came in at.
	 *
	 * <p>{@code rulers}, {@code attempts} and {@code dissolved} are totals across the seeds rather
	 * than means, because what is being read off them is whether they are zero or whether they equal
	 * something else — a mean of four would hide one world in four having been re-rolled.
	 */
	private record Rung(WorldShape shape, int civilizedRegions, int sites, int civilizations,
			int rulers, int attempts, int claimedRegions, int overlappingClaims, int frontierRegions,
			int dissolved, int fewestCivilized, int mostCivilized, int fewestSites, int mostSites) {
	}

	/**
	 * One founded world, at the instant the founding ends and again at the end of its pre-history.
	 *
	 * @param civilizations what the placement seated
	 * @param rulers distinct figures seated on them — equal to the above unless one man holds two
	 *        thrones, which nothing can produce and which the census would rather report than assume
	 * @param attempts worlds placed, the kept one included: {@code 1} is a world accepted first time
	 * @param claimedRegions civilized regions claimed by at least one civilization
	 * @param overlappingClaims claimed-region rows beyond that union — ground claimed twice or more,
	 *        which §S3.4 says is an ordinary answer and not a contest to resolve
	 * @param frontierRegions claimed regions with an unclaimed neighbour, summed over the claims —
	 *        each claim's own edge, since there is no world-level frontier (§S3.4)
	 * @param dissolved civilizations with a closed span at year {@link #FOUNDED_THROUGH}
	 */
	private record Founding(int civilizations, int rulers, int attempts, int claimedRegions,
			int overlappingClaims, int frontierRegions, int dissolved) {
	}
}
