package com.dwarfcraft.sim.history;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.fail;

import com.dwarfcraft.DwarfCraft;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.harness.PlacementCensus;
import com.dwarfcraft.sim.lexicon.ShippedLexicon;
import com.dwarfcraft.sim.name.ShippedNameTypes;
import com.dwarfcraft.sim.race.CivTemplates;
import com.dwarfcraft.sim.race.ShippedCivTemplates;
import com.dwarfcraft.sim.race.ShippedRaces;
import com.dwarfcraft.sim.region.RegionSurvey;
import com.dwarfcraft.sim.region.RegionTables;
import com.dwarfcraft.sim.region.TestGround;
import com.dwarfcraft.sim.sizing.CivDensity;
import com.dwarfcraft.sim.sizing.CivilizationCount;
import com.dwarfcraft.sim.sizing.WorldShape;
import com.dwarfcraft.sim.sizing.WorldSize;
import com.dwarfcraft.sim.skeleton.Skeleton;
import com.dwarfcraft.sim.skeleton.SkeletonGenerator;
import com.dwarfcraft.sim.ethics.ShippedRegistries;

import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * F5.1: <b>the placement census</b> — what these worlds are founded as, written down, and compared
 * whole-run on every build (D2).
 *
 * <p>D2 adopted DF's shared RNG stream for placement rather than isolating per civilization: the
 * tile selector's draw count is terrain-dependent and unbounded, so every civilization sits behind a
 * variable-length prefix and a change under any one of them moves what every later one draws. The
 * bill for that decision is paid in test discipline, and this is the payment. <b>Pairings move
 * without counts moving</b>, so nothing here counts anything: it compares the whole run, entry by
 * entry, against {@link PlacementCensus}.
 *
 * <h2>A red census is a finding, not a fixture to refresh</h2>
 *
 * <p>This test failing means these worlds' histories changed. That is a legitimate thing for a
 * deliberate mechanic change to do and an illegitimate thing for anything else to do, and the two
 * are told apart by somebody writing down which mechanic moved. <b>Regenerating the census is a
 * changelog line</b>, so the refresh is behind an environment variable and never happens as a side
 * effect of a build:
 *
 * <pre>DWARFCRAFT_PLACEMENT_CENSUS=1 ./gradlew test --tests '*PlacementCensusTest' --rerun</pre>
 *
 * <p>{@code --rerun} because an environment variable is not a task input: a second census is
 * otherwise reported UP-TO-DATE and the previous run's numbers stay on disk looking current.
 *
 * <h2>The founding is the real one; the ground is a fixture</h2>
 *
 * <p>The path below is production's — {@link FoundingAttempts#found} under
 * {@link RejectPolicy#DEFAULT} over {@link CivFounding#place} — so a re-roll, a shortfall or a
 * changed reject policy all move the census. What is <em>not</em> production's is the world under
 * it: there is no Minecraft in a unit test, so the regions are surveyed as
 * {@link RegionSurvey#UNSURVEYED} and the tiles are {@link TestGround}. That bounds what this can
 * see — a change to the survey itself is invisible here — and it is what makes the census a
 * function of this repository rather than of a chunk generator, which is what a baseline has to be.
 *
 * <p><b>Cheap enough to be a build test</b>, which is the other half of being a baseline. The
 * skeleton is a few thousand hashes per world and the placement is the dial's worth of
 * civilizations; nothing founds a region's settlements, because a civilization is placed before
 * year 1's first history stage runs (§S3.3) and nothing that happens afterwards is being censused.
 */
class PlacementCensusTest {
	private static final Logger LOGGER = LoggerFactory.getLogger(DwarfCraft.MOD_ID);

	/** Set to {@code 1} to rewrite the census instead of comparing against it. */
	private static final String REGENERATE = "DWARFCRAFT_PLACEMENT_CENSUS";

	/**
	 * The pre-history dial, which the placement never reads and the skeleton does.
	 *
	 * <p>Placement is year 1 and nothing here runs a year, so this is in the census only because
	 * {@link WorldShape#over} needs one to make a sizing out of a shape.
	 */
	private static final int YEARS = 300;

	/**
	 * The worlds the census is taken over.
	 *
	 * <p>Four rather than one, because one world exercises one path through the seat scoring and the
	 * reject loop. The first is the seed every other census in this tree founds at, so a finding here
	 * and a finding there are findings about the same world. The rest are fixed and arbitrary, chosen
	 * to differ in the two dials a founding actually reads: how much world there is to be seated in,
	 * and how many civilizations are asked for.
	 *
	 * <p>The list is part of the census. Adding a world to it is a census run.
	 */
	private static final List<Censused> WORLDS = List.of(
			new Censused(new WorldShape(WorldSize.MEDIUM, CivDensity.NORMAL), 0x5EED_0F_DEC1_5105L),
			new Censused(new WorldShape(WorldSize.MEDIUM, CivDensity.SPARSE), 0x1234_5678_9ABC_DEF0L),
			new Censused(new WorldShape(WorldSize.SMALL, CivDensity.NORMAL), 0x0DDB_A11_C0FFEEL),
			new Censused(new WorldShape(WorldSize.SMALL, CivDensity.CROWDED),
					-0x4321_0FED_CBA9_8765L));

	/** Loaded once: a census re-reading the shipped files per world would be timing the disk. */
	private static final CivTemplates TEMPLATES = ShippedCivTemplates.load();

	/**
	 * The comparison. Every seating of every world, in order, against the one on disk.
	 *
	 * <p>Ordered and exhaustive rather than a set or a count, because the thing being caught is a
	 * world whose civilizations are the same civilizations in a different arrangement.
	 */
	@Test
	void everyWorldIsFoundedAsTheCensusSaysItWas() throws IOException {
		List<PlacementCensus.World> taken = new ArrayList<>();

		for (Censused world : WORLDS) {
			taken.add(census(world));
		}

		PlacementCensus census = new PlacementCensus(taken);

		if ("1".equals(System.getenv(REGENERATE))) {
			census.write();
			LOGGER.info("wrote {} — {}", PlacementCensus.PATH, census.describe());
			report(census);
			return;
		}

		PlacementCensus stored = PlacementCensus.load();

		for (PlacementCensus.World world : taken) {
			Optional<PlacementCensus.World> was = stored.world(world.shape(), world.seed());

			if (was.isEmpty()) {
				fail("the placement census has no row for " + world.key() + ", so this world has "
						+ "never been censused and there is nothing to compare its founding against. "
						+ PlacementCensus.REFRESH);
			}

			compare(was.get(), world);
		}

		assertEquals(taken.size(), stored.worlds().size(), "the placement census holds worlds this "
				+ "build no longer founds, so part of it is a record of nothing. "
				+ PlacementCensus.REFRESH);
	}

	/** One world's founding against its stored row, reported as the first thing that moved. */
	private static void compare(PlacementCensus.World was, PlacementCensus.World is) {
		int censused = Math.min(was.seatings().size(), is.seatings().size());

		for (int ordinal = 0; ordinal < censused; ordinal++) {
			PlacementCensus.Seating before = was.seatings().get(ordinal);
			PlacementCensus.Seating after = is.seatings().get(ordinal);

			if (!before.equals(after)) {
				fail(was.key() + " founded its civilization " + ordinal + " as "
						+ after.describe() + " and the census says " + before.describe()
						+ ". The world's history moved, which is a finding until somebody writes "
						+ "down which mechanic moved it: placement shares one stream (D2), so a "
						+ "change under any earlier civilization moves every later one. "
						+ PlacementCensus.REFRESH + "\n  census: " + before + "\n  founded: " + after);
			}
		}

		assertEquals(was.seatings().size(), is.seatings().size(), was.key() + " seated "
				+ is.seatings().size() + " civilizations and the census recorded "
				+ was.seatings().size() + ". " + PlacementCensus.REFRESH);
	}

	/**
	 * One world, founded the way production founds it, read into the five things the census records
	 * and the position that says where the founding put them.
	 *
	 * <p>Nothing is written anywhere and nothing could be: {@link CivFounding#place} is handed
	 * tables, an extent and a stream, and there is no ledger, chronicle or save in reach.
	 */
	private static PlacementCensus.World census(Censused world) {
		RegionTables tables = RegionTables.of(
				ShippedLexicon.load(), ShippedNameTypes.load(), ShippedRaces.load());
		Skeleton skeleton = SkeletonGenerator.generate(world.seed(), world.shape().over(YEARS));
		int asked = CivilizationCount.defaultFor(world.shape());

		FoundingAttempts.Founded<CivFounding.Roster> founded = FoundingAttempts.found(world.seed(),
				RejectPolicy.DEFAULT, FoundingAbort.never(), FoundingWatch.none(),
				(stream, attempt) -> CivFounding.place(world.seed(), 0, asked, tables, TEMPLATES,
						ShippedRegistries.values(), skeleton.extent(), RegionSurvey.UNSURVEYED,
						TestGround.EVERYWHERE, stream),
				FoundingAttempts.Years.none());

		CivFounding.Roster roster = founded.world();

		assertFalse(roster.founded().isEmpty(), world.shape() + " at seed "
				+ Long.toHexString(world.seed()) + " seated nothing, so its row would be a census of "
				+ "an empty world that looks like a census nobody ran");

		List<PlacementCensus.Seating> seatings = new ArrayList<>(roster.size());

		for (CivFounder.Founding founding : roster.founded()) {
			List<UUID> founders = new ArrayList<>();

			// Mint order, which is the mechanism: the officeholder is drawn before the cohort and is
			// charged against the ten rather than added to them (§59.6 before §59.7).
			for (FigureDraft founder : founding.roster()) {
				founders.add(founder.id().uuid());
			}

			seatings.add(new PlacementCensus.Seating(founding.civilization().template(),
					founding.civilization().race(), founding.site().id().uuid(),
					founding.site().type(), founding.site().position(), founders));
		}

		return new PlacementCensus.World(world.shape(), world.seed(), seatings);
	}

	/** What a regeneration says it wrote, so the changelog line beside it can be written from it. */
	private static void report(PlacementCensus census) {
		LOGGER.info("{}", census.describe());

		for (PlacementCensus.World world : census.worlds()) {
			LOGGER.info("  {} seated {} civilizations", world.key(), world.seatings().size());

			for (PlacementCensus.Seating seating : world.seatings()) {
				LOGGER.info("    {}", seating.describe());
			}
		}
	}

	/** A world the census is taken over: the two inputs a founding is a function of. */
	private record Censused(WorldShape shape, long seed) {
	}
}
