package com.dwarfcraft.sim.history;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.actor.ActorRoster;
import com.dwarfcraft.sim.history.FoundingAttempts.Founded;
import com.dwarfcraft.sim.history.FoundingAttempts.Placed;
import com.dwarfcraft.sim.history.PlacementPool.Placement;
import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.race.CivTemplates;
import com.dwarfcraft.sim.race.Races;
import com.dwarfcraft.sim.race.ShippedCivTemplates;
import com.dwarfcraft.sim.race.ShippedRaces;
import com.dwarfcraft.sim.random.RandomScope;
import com.dwarfcraft.sim.sizing.CivilizationCount;
import com.dwarfcraft.sim.stage.AnnualCycle;
import com.dwarfcraft.sim.time.WorldAge;
import com.dwarfcraft.sim.region.RegionPos;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * T2.6c: the claim §S3.2.4 rests on, run against a real founding — <b>one seed yields one accepted
 * world, and yields the same one on re-creation.</b>
 *
 * <p>T2.6 asserted it over supplied attempts, which could only ever prove that the loop hands out
 * different streams. What it could not reach is whether a real placement <em>uses</em> them, and that
 * is precisely where the defect was: the world tier's stream is rooted at the world seed rather than
 * passed down, so at T2.6's seam {@code founding/attempt:N} reached nothing and attempt 1 drew
 * attempt 0's numbers. So this drives the whole chain — {@link PlacementPool} of the shipped packs,
 * {@link CivPlacement}'s countdown and stall detector, {@link RejectReason#raisedBy}'s verdict, and
 * {@link PreHistory} over the world tier — and asks the same seed for two worlds.
 *
 * <p><b>The mint is the one thing still supplied</b> (§S3.3 is deferred), and it stands in for the
 * only part of a placement the seed decides: whether there is a site to seat this pair at. It draws
 * from a scope under the attempt's, so a broken derivation shows up as attempts that seat identical
 * civilizations — which is also what would make the loop never terminate, since a rejected placement
 * would be rejected identically forever.
 */
class FoundingRerollTest {
	/** A seed whose first three placements stall, so the accepted world is a re-roll and not a first try. */
	private static final long SEED = 0x2C6C;

	/** Loaded once, as a pack is. The pool is rebuilt per attempt because its tally is per world. */
	private static final Races RACES = ShippedRaces.load();
	private static final CivTemplates TEMPLATES = ShippedCivTemplates.load();

	/** Long enough that the years are a real pass over the machine, short enough to run in a suite. */
	private static final int YEARS = 20;

	/** What a founding produced: the civilizations that stood at the end of it, and when that was. */
	private record World(List<Civilization> civilizations, int startYear) {
	}

	/**
	 * <b>The property.</b> Two foundings of one seed, each from a fresh pool over freshly loaded
	 * packs: the same attempt is accepted, and the world it founded is the same world.
	 */
	@Test
	void oneSeedYieldsOneAcceptedWorldAndYieldsItAgainOnReCreation() {
		Run first = Run.of(SEED);
		Run again = Run.of(SEED);

		assertEquals(first.founded.attemptIndex(), again.founded.attemptIndex(),
				"one seed accepted a different attempt the second time it was created");
		assertEquals(first.traces, again.traces,
				"one seed placed different worlds on the way; the attempt streams are not a function "
						+ "of the seed alone");
		assertEquals(first.founded.world(), again.founded.world(),
				"one seed founded two different worlds");
	}

	/** And it is the seed doing it: another seed accepts elsewhere and founds somebody else. */
	@Test
	void anotherSeedYieldsAnotherWorld() {
		assertNotEquals(Run.of(SEED).founded.world(), Run.of(SEED + 1).founded.world(),
				"two seeds founded the same world; the placement is not reading the attempt's stream");
	}

	/**
	 * <b>The defect, pinned.</b> Every attempt of one seed places a different world. If the attempt
	 * index did not reach the placement's derivation, every attempt would draw the same numbers, place
	 * the same civilizations, be rejected for the same reason, and the loop would re-roll until the
	 * player stopped it — which is what T2.6's seam would have done had anything called it.
	 */
	@Test
	void everyAttemptOfOneSeedIsADifferentPlacement() {
		Run run = Run.of(SEED);

		assertEquals(3, run.founded.attemptIndex(), "the premise: this seed placed four worlds and "
				+ "discarded three of them, so there are four placements to tell apart");
		assertEquals(run.traces.size(), Set.copyOf(run.traces).size(),
				"two attempts of one seed dealt the same pairs to the same answers; a re-roll that "
						+ "re-rolls nothing rejects the same world forever");
	}

	/**
	 * <b>Nothing is written before the verdict</b>, which is what makes the discard free. The
	 * chronicle is the saved state of a real founding, and it holds the accepted attempt's
	 * civilizations and no others — no undo ran, because there was nothing to undo.
	 */
	@Test
	void aDiscardedAttemptLeavesNothingBehind() {
		Run run = Run.of(SEED);
		List<Civilization> written = run.chronicle.state().civilizations();

		assertTrue(run.founded.attemptIndex() > 0, "the premise: worlds were discarded before this one");
		assertEquals(run.founded.world().civilizations(), written,
				"a discarded attempt committed its civilizations; the verdict is behind the write");

		for (int ordinal = 0; ordinal < written.size(); ordinal++) {
			assertEquals(CivId.of(SEED, ordinal), written.get(ordinal).id(), "a discarded attempt "
					+ "spent an ordinal, so the kept world's civilizations are not numbered densely");
		}
	}

	/** One whole founding, kept with what it said on the way. */
	private record Run(Founded<World> founded, List<String> traces, Chronicle chronicle) {
		static Run of(long seed) {
			List<String> traces = new ArrayList<>();
			Chronicle chronicle = Chronicle.inMemory(WorldHistory.EMPTY);

			Founded<World> founded = FoundingAttempts.found(seed, RejectPolicy.DEFAULT,
					FoundingAbort.never(), FoundingWatch.none(),
					(stream, attempt) -> place(seed, stream, traces),
					(placed, attempt) -> years(seed, placed, chronicle));

			return new Run(founded, traces, chronicle);
		}
	}

	/**
	 * §S3.2.3's placement loop over the shipped packs, under this attempt's stream.
	 *
	 * <p>The trace is every pair the loop dealt and whether it was seated — the placement's whole
	 * interaction with its stream, which two attempts share only if they share a stream.
	 */
	private static Placed<List<Civilization>> place(long seed, RandomScope stream,
			List<String> traces) {
		PlacementPool pool = PlacementPool.of(RACES, TEMPLATES);
		StringBuilder trace = new StringBuilder();
		CivPlacement.Report report;

		try (RandomScope terrain = stream.push("sites")) {
			RandomSource sites = terrain.random();

			report = CivPlacement.place(CivilizationCount.CAP, pool, stream.random(),
					(placement, ordinal) -> {
						// §S3.3's mint, reduced to the half the seed decides: is there a site here.
						boolean seated = sites.nextBoolean();

						trace.append(placement).append(seated ? "+ " : "- ");

						return seated ? Optional.of(civ(seed, placement, ordinal)) : Optional.empty();
					});
		}

		traces.add(trace.toString());

		return new Placed<>(report.placed(), RejectReason.raisedBy(pool, report));
	}

	/**
	 * The years, exactly as {@code WorldFounding} runs them: the accepted civilizations recorded at
	 * year 1, then the annual machine over global scope under the world's own stream — which is rooted
	 * at the world seed and knows nothing about which attempt reached it.
	 */
	private static World years(long seed, List<Civilization> placed, Chronicle chronicle) {
		for (Civilization civilization : placed) {
			chronicle.record(civilization);

			// And its ruler, which is the half of the mint that is not stubbed here — because it is
			// the seated ruler that keeps a civilization from dissolving in the year it was founded
			// (§S3.6.1). A world recorded without one has an empty roster, which the predicate reads
			// as a civilization that has run out of people, correctly and in year 1.
			chronicle.record(Reign.acceded(civilization.id(),
					FigureId.of(RegionId.of(seed, civilization.seat().x(), civilization.seat().z()), 0),
					civilization.span().from()));
		}

		try (RandomScope worldStream = RandomScope.root(seed, "global")) {
			PreHistory.Report report = PreHistory.run(AnnualCycle.machine(),
					PreHistory.worldScope(chronicle, ActorRoster.EMPTY), new WorldAge(YEARS),
					worldStream);

			return new World(chronicle.state().civilizationsIn(report.startYear()),
					report.startYear());
		}
	}

	private static Civilization civ(long seed, Placement placement, int ordinal) {
		return Civilization.founded(CivId.of(seed, ordinal), placement.template().id(),
				placement.people().id(), new Name(placement.people().language(), id("civilization"),
						List.of(new Name.Part(id("iron"), id("noun")))), new RegionPos(ordinal, 0),
				WorldAge.FIRST_YEAR + 1);
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}
}
