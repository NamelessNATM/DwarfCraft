package com.dwarfcraft.sim.history;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.actor.ActorCategories;
import com.dwarfcraft.sim.actor.ActorRoster;
import com.dwarfcraft.sim.ethics.Cultures;
import com.dwarfcraft.sim.figure.DraftBook;
import com.dwarfcraft.sim.figure.FigureBook;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.figure.RelationBook;
import com.dwarfcraft.sim.figure.Relations;
import com.dwarfcraft.sim.gene.Genome;
import com.dwarfcraft.sim.harness.TestRaces;
import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.legends.Legends;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.race.Races;
import com.dwarfcraft.sim.random.RandomScope;
import com.dwarfcraft.sim.region.CatchUpSpan;
import com.dwarfcraft.sim.region.RegionState;
import com.dwarfcraft.sim.stage.AnnualCycle;
import com.dwarfcraft.sim.stage.Stage;
import com.dwarfcraft.sim.stage.StageMachine;
import com.dwarfcraft.sim.time.WorldAge;
import com.dwarfcraft.sim.work.Library;
import com.dwarfcraft.sim.worklist.WorkListScope;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * §A9: how long the world had been going when the player arrived, and where those years came from.
 *
 * <p><b>Done criterion.</b> Year zero is a valid choice that produces an honestly empty legends
 * record rather than an error, and a five-hundred-year world runs its pre-history through the
 * shipped annual machine — the one that runs during play — rather than through a worldgen path of
 * its own.
 */
class PreHistoryTest {
	private static final long SEED = 0x1234_5678_9ABC_DEF0L;
	private static final RegionId REGION = RegionId.of(SEED, 3, -2);
	private static final CivId MOUNTAINHOME = CivId.of(SEED, 0);

	private static final Identifier DWARF = Identifier.fromNamespaceAndPath("dwarfcraft", "dwarf");
	private static final Identifier MASON = Identifier.withDefaultNamespace("mason");

	private static final Name NAME = new Name(
			Identifier.fromNamespaceAndPath("dwarfcraft", "dwarvish"),
			Identifier.fromNamespaceAndPath("dwarfcraft", "person"),
			List.of(new Name.Part(Identifier.fromNamespaceAndPath("dwarfcraft", "iron"),
					Identifier.fromNamespaceAndPath("dwarfcraft", "noun"))));

	private static final int LONG_WORLD = 500;

	/**
	 * <b>Done criterion, first half.</b> Nothing runs, nothing throws, and what the world knows
	 * about its own past is an empty record rather than a missing one.
	 */
	@Test
	void yearZeroRunsNoYearsAndProducesAnHonestlyEmptyLegendsRecord() {
		Fixture world = new Fixture();

		PreHistory.Report report = assertDoesNotThrow(() -> world.run(WorldAge.NONE));

		assertTrue(report.isEmpty());
		assertEquals(0, report.passes().size(), "a world with no pre-history ran a year anyway");
		assertEquals(WorldAge.FIRST_YEAR, report.startYear());

		Legends legends = world.legends();

		assertTrue(legends.isEmpty(), "nothing happened, but the legends are not empty");
		assertEquals(List.of(), legends.bonds());
		assertEquals(List.of(), legends.works());
		assertEquals(List.of(), legends.cultures());
	}

	/**
	 * <b>Done criterion, second half.</b> Five hundred years, one pass each, through
	 * {@link AnnualCycle#machine()} — every stage of the shipped cycle, in the shipped order, in
	 * every year. There is no second implementation for a world's founding to have used.
	 */
	@Test
	void aFiveHundredYearWorldRunsFiveHundredPassesOfTheShippedMachine() {
		Fixture world = new Fixture();

		PreHistory.Report report = world.run(new WorldAge(LONG_WORLD));

		assertEquals(LONG_WORLD, report.passes().size());
		assertEquals(LONG_WORLD, report.startYear(), "play does not begin at the end of pre-history");

		List<String> shipped = AnnualCycle.machine().stages().stream().map(Stage::name).toList();
		List<Integer> years = new ArrayList<>();

		for (StageMachine.PassReport pass : report.passes()) {
			years.add(pass.year());
			assertEquals("global", pass.scope());
			assertEquals(shipped, pass.ran(),
				"year " + pass.year() + " did not run the shipped cycle");
		}

		// Oldest first, one per year, none skipped and none run twice — the same loop a region's
		// catch-up runs, which is what makes the two agree about what happened (§S7.1).
		assertEquals(range(1, LONG_WORLD), years);
	}

	/**
	 * And those years are years: a world that ran five hundred of them has history in it, where the
	 * same world that ran none does not. Without this the test above would pass over a loop that
	 * called the machine and threw the result away.
	 */
	@Test
	void fiveHundredYearsLeaveHistoryBehindAndZeroYearsDoNot() {
		Fixture lived = new Fixture();
		lived.run(new WorldAge(LONG_WORLD));

		Fixture fresh = new Fixture();
		fresh.run(WorldAge.NONE);

		assertFalse(lived.legends().isEmpty(), "five centuries produced no history at all");
		assertFalse(lived.legends().bonds().isEmpty(), "nobody met anybody in five hundred years");
		assertTrue(fresh.legends().isEmpty());
		assertNotEquals(lived.legends().bonds(), fresh.legends().bonds());
	}

	/**
	 * <b>Not a parallel path, demonstrated rather than asserted.</b> The pre-history of a world is
	 * indistinguishable — bond for bond, year for year — from the same machine driven by hand over
	 * the same span. The runner is the loop and nothing else, so there is nothing in it that could
	 * drift from what runs during play.
	 */
	@Test
	void preHistoryIsExactlyTheMachineRunYearByYear() {
		Fixture viaRunner = new Fixture();
		viaRunner.run(new WorldAge(LONG_WORLD));

		Fixture byHand = new Fixture();

		try (RandomScope worldStream = RandomScope.root(SEED, "global")) {
			for (int year = 1; year <= LONG_WORLD; year++) {
				try (RandomScope yearStream = worldStream.push("year:" + year)) {
					AnnualCycle.machine().runYear(byHand.scope(), year, yearStream);
				}
			}
		}

		assertEquals(viaRunner.bonds.all(), byHand.bonds.all(),
			"the founding pass and the live machine produced different histories");
		assertEquals(viaRunner.legends(), byHand.legends());
	}

	/**
	 * The dial and the region tier agree without being introduced: a region that has never been
	 * simulated owes exactly the years pre-history ran, so its founding pass covers the same span
	 * the world's did and runs it through the same machine (§S7.1, §A9).
	 */
	@Test
	void anUnfoundedRegionOwesTheYearsPreHistoryRan() {
		WorldAge age = new WorldAge(LONG_WORLD);
		PreHistory.Report report = new Fixture().run(age);

		CatchUpSpan owed = new RegionState().owed(age.currentYear(0));

		assertEquals(report.passes().size(), owed.years());
		assertEquals(report.passes().getFirst().year(), owed.fromYear() + 1);
		assertEquals(report.passes().getLast().year(), owed.toYear());
	}

	/** The world tier declares itself even while it is empty: a global scope, not a region one. */
	@Test
	void theWorldScopeIsGlobalAndEmptyWhereTheWorldHasNothingYet() {
		WorkListScope global = PreHistory.worldScope(Chronicle.none(), ActorRoster.EMPTY);

		assertEquals("global", global.name());
		assertEquals(List.of(), List.copyOf(global.figures()));
		assertEquals(List.of(), List.copyOf(global.sites()));

		assertDoesNotThrow(() -> PreHistory.run(AnnualCycle.machine(), global, new WorldAge(LONG_WORLD),
			RandomScope.root(SEED, "global")),
			"five hundred years over an empty world tier is not a failure; it is an empty tier");
	}

	private static List<Integer> range(int from, int to) {
		List<Integer> years = new ArrayList<>(to - from + 1);

		for (int year = from; year <= to; year++) {
			years.add(year);
		}

		return years;
	}

	/**
	 * <b>§A13: the years a founding runs are the same years however they are driven.</b> A founding
	 * started from a command runs a slice of years per tick rather than all of them in one call, so
	 * it steps the loop itself — through {@link PreHistory#runYear}, which is why that seam exists.
	 * A world founded from a console must be the world that seed and those dials would have produced
	 * on a loading screen, and the thing that would break it silently is the year numbering or the
	 * stream nesting drifting between the two loops.
	 */
	@Test
	void yearsRunOneAtATimeAreTheYearsTheWholePassRuns() {
		WorldAge age = new WorldAge(24);

		Fixture whole = new Fixture();
		List<StageMachine.PassReport> inOneCall = whole.run(age).passes();

		Fixture stepped = new Fixture();
		List<StageMachine.PassReport> oneAtATime = new ArrayList<>();

		try (RandomScope worldStream = RandomScope.root(SEED, "global")) {
			for (int year = WorldAge.FIRST_YEAR + 1; year <= age.preHistoryYears(); year++) {
				oneAtATime.add(PreHistory.runYear(AnnualCycle.machine(), stepped.scope(), year,
						worldStream));
			}
		}

		assertEquals(inOneCall, oneAtATime,
			"a founding stepped a year at a time ran different years than the whole pass");
	}

	/**
	 * A small world with people in it: enough for the actor step to have somebody to step, so that
	 * "five hundred years ran" and "five hundred years happened" are separable claims.
	 *
	 * <p>It stands in for global scope, which holds no population yet — the point under test is the
	 * loop and the machine, and both are the same whichever scope is handed to them (§A1).
	 */
	private static final class Fixture {
		private final DraftBook people = new DraftBook();
		private final RelationBook bonds = new RelationBook();
		// The cultural tier needs a datapack behind it (§E3); bonds are what this fixture is for.
		private final Cultures cultures = Cultures.none();
		private final ActorRoster roster;

		Fixture() {
			ActorRoster actors = ActorRoster.EMPTY;

			for (int ordinal = 0; ordinal < 6; ordinal++) {
				FigureId figure = FigureId.of(REGION, ordinal);
				people.add(FigureDraft.living(figure, NAME, DWARF, 0, MASON, Optional.empty(), Genome.EMPTY));
				actors = actors.with(figure, ActorCategories.CIV_ACTOR, 0);
			}

			this.roster = actors;
		}

		PreHistory.Report run(WorldAge age) {
			try (RandomScope worldStream = RandomScope.root(SEED, "global")) {
				return PreHistory.run(AnnualCycle.machine(), scope(), age, worldStream);
			}
		}

		Legends legends() {
			return Legends.of(Library.none(), bonds, cultures, List.of(MOUNTAINHOME));
		}

		WorkListScope scope() {
			return new WorkListScope() {
				@Override
				public String name() {
					return "global";
				}

				@Override
				public Collection<FigureId> figures() {
					return people.figures();
				}

				@Override
				public Collection<SiteId> sites() {
					return List.of();
				}

				@Override
				public ActorRoster actors() {
					return roster;
				}

				@Override
				public FigureBook book() {
					return people;
				}

				@Override
				public Races races() {
					return TestRaces.PEOPLES;
				}

				@Override
				public Relations relations() {
					return bonds;
				}

				@Override
				public Cultures cultures() {
					return cultures;
				}
			};
		}
	}
}
