package com.dwarfcraft.sim.history;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.history.PlacementPool.Placement;
import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.race.CivTemplate;
import com.dwarfcraft.sim.race.CivTemplates;
import com.dwarfcraft.sim.race.ShippedCivTemplates;
import com.dwarfcraft.sim.race.ShippedRaces;
import com.dwarfcraft.sim.sizing.CivilizationCount;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * F2.4: §15's D18 — the founding as a resumable state machine rather than a loop. Every call places
 * at most one civilization and returns; the countdown it returns with is the progress counter, the
 * resume cursor and the only way to give up.
 *
 * <p>{@link CivPlacementTest} covers what a founding <em>places</em>, driven through
 * {@link CivPlacement#place}. This covers the machine underneath it: what one step is allowed to do,
 * what a step that placed nothing is allowed to leave behind, and that the two endings are one
 * ending.
 */
class PlacementPassTest {
	private static final long SEED = 0xC1F5;

	private static final Identifier DWARF = id("dwarf");
	private static final Identifier GOBLIN = id("goblin");

	/**
	 * The whole of D18's shape, counted: nine civilizations out of a three-pair pool take nine steps
	 * that place one and a handful that place none, and not one step that places two.
	 */
	@Test
	void everyStepPlacesAtMostOneCivilizationAndReturns() {
		PlacementPass pass = pass(CivilizationCount.CAP, shipped());
		int steps = 0;

		while (!pass.isFinished()) {
			int before = pass.placedCount();
			pass.step();
			steps++;

			assertTrue(pass.placedCount() - before <= 1,
					"a step placed " + (pass.placedCount() - before) + " civilizations; a call places "
							+ "at most one and returns (§15)");
		}

		assertEquals(CivilizationCount.CAP, pass.placedCount());
		assertTrue(steps > CivilizationCount.CAP, "a founding of nine took " + steps + " steps: the "
				+ "cycles it dealt are steps of their own, and the completion is one more");
		assertEquals(CivilizationCount.CAP, pass.report().placed().size());
	}

	/**
	 * The cursor advances only on committed work, which is what makes retry and resume one code path:
	 * a step whose mint failed leaves the countdown, the ordinal and the quota exactly as it found
	 * them, so the next step is the same civilization again.
	 */
	@Test
	void aStepThatPlacedNothingLeavesTheCursorWhereItWas() {
		PlacementPool pool = shipped();
		List<Integer> ordinals = new ArrayList<>();

		PlacementPass pass = PlacementPass.over(4, pool, RandomSource.create(SEED),
				(placement, ordinal) -> {
					ordinals.add(ordinal);
					return placement.people().id().equals(GOBLIN)
							? Optional.empty()
							: Optional.of(civ(placement, ordinal));
				});

		while (pass.phase() != PlacementPass.Phase.PLACING) {
			pass.step();
		}

		int refusals = 0;

		while (!pass.isFinished()) {
			int placedBefore = pass.placedCount();
			int leftBefore = pass.left();
			int offered = ordinals.size();

			pass.step();

			if (ordinals.size() > offered && pass.placedCount() == placedBefore) {
				refusals++;

				assertEquals(leftBefore, pass.left(),
						"a mint that failed spent a slot of the countdown");
				assertEquals(placedBefore, pass.placedCount(),
						"a mint that failed left a civilization behind it");
				assertEquals(placedBefore, ordinals.getLast().intValue(),
						"a mint that failed advanced the ordinal, which is what a CivId is derived "
								+ "from; the retry has to be the same civilization");
			}
		}

		assertTrue(refusals > 0, "the goblins were never offered, so this proves nothing");
		assertEquals(4, pass.placedCount(), "the founding still seated its dial");
		assertEquals(refusals, pass.report().unseated());
	}

	/**
	 * Re-entry skips what is finished, and it does it by reading the state rather than by remembering
	 * anything: the step after a deal finds a pool with pairs in it and mints out of that cycle
	 * instead of dealing a second one.
	 */
	@Test
	void reEnteringDoesNotRedoAFinishedPhase() {
		PlacementPool pool = shipped();
		PlacementPass pass = pass(CivilizationCount.CAP, pool);

		assertEquals(PlacementPass.Phase.DEALING, pass.phase(), "the founding opens with no cycle");
		assertEquals(0, pass.refills());

		pass.step();

		assertEquals(1, pass.refills(), "one step deals one cycle");
		assertEquals(PlacementPass.Phase.PLACING, pass.phase());
		assertEquals(pool.candidates().size(), pool.size(), "the cycle it dealt");

		pass.step();

		assertEquals(1, pass.refills(), "re-entering dealt a second cycle over the first");
		assertEquals(1, pass.placedCount(), "the step after a deal is a placement, not another deal");
		assertEquals(pool.candidates().size() - 1, pool.size());
	}

	/**
	 * Giving up is a positive act. The stall zeroes the countdown and stops there; the founding ends
	 * on the next step, through the same completion a founding that seated its whole dial takes.
	 */
	@Test
	void abandoningIsAZeroingAndTheNextStepIsTheOrdinaryEnding() {
		PlacementPass pass = PlacementPass.over(CivilizationCount.MAX, shipped(),
				RandomSource.create(SEED), (placement, ordinal) -> Optional.empty());

		while (pass.phase() != PlacementPass.Phase.COMPLETING) {
			assertFalse(pass.isFinished());
			pass.step();
		}

		assertEquals(0, pass.left(), "the founding gave up without spending its countdown");
		assertFalse(pass.isFinished(), "the zeroing ended the founding by itself; it converts the "
				+ "next re-entry into a completion, and that is the difference (§15)");

		assertFalse(pass.step(), "the completion is the only exit and it did not take it");
		assertTrue(pass.isFinished());
		assertEquals(ShortfallCause.NOWHERE_TO_STAND, pass.report().cause());
		assertEquals(CivilizationCount.MAX, pass.report().shortfall());
	}

	/** The completion is reachable at a spent countdown and nowhere else. */
	@Test
	void aFoundingEndsOnlyAtASpentCountdown() {
		PlacementPass pass = pass(3, shipped());

		while (!pass.isFinished()) {
			int leftBefore = pass.left();

			if (!pass.step()) {
				assertEquals(0, leftBefore, "a founding ended with " + leftBefore + " of its dial "
						+ "unplaced; the only exit is a spent countdown (§15)");
			}
		}

		assertEquals(0, pass.left());
		assertEquals(3, pass.placedCount());
		assertEquals(ShortfallCause.SEATED_IN_FULL, pass.report().cause());
	}

	/**
	 * The retry bound, which needs a pack big enough for it: sixty pairs in a cycle and a world that
	 * will take none of them. The founding gives up at the fiftieth failed mint rather than at the
	 * barren cycle sixty would have reached.
	 */
	@Test
	void oneCivilizationIsRetriedFiftyTimesAndThenTheWorldProceedsShort() {
		PlacementPool pool = manyPairs(60);
		List<Placement> attempts = new ArrayList<>();

		PlacementPass pass = PlacementPass.over(CivilizationCount.MAX, pool,
				RandomSource.create(SEED), (placement, ordinal) -> {
					attempts.add(placement);
					return Optional.empty();
				});

		CivPlacement.Report report = pass.run();

		assertEquals(PlacementPass.RETRIES_PER_CIV, attempts.size(),
				"the mint was called past the bound, or the cycle ended it first");
		assertEquals(1, report.refills(), "the founding gave up inside its first cycle");
		assertTrue(report.placed().isEmpty());
		assertEquals(ShortfallCause.NOWHERE_TO_STAND, report.cause(),
				"fifty mints were offered a pair and seated none of them; that is the ground");
		assertEquals(PlacementPass.RETRIES_PER_CIV, report.unseated());
	}

	/** The bound is per civilization: a placement that lands hands the next slot the whole fifty. */
	@Test
	void aPlacementThatLandsResetsTheRetries() {
		PlacementPool pool = manyPairs(60);
		int[] offered = {0};

		PlacementPass pass = PlacementPass.over(2, pool, RandomSource.create(SEED),
				(placement, ordinal) -> ++offered[0] == PlacementPass.RETRIES_PER_CIV
						? Optional.of(civ(placement, ordinal))
						: Optional.empty());

		while (pass.placedCount() == 0) {
			pass.step();
		}

		assertEquals(PlacementPass.RETRIES_PER_CIV - 1, pass.unseated(),
				"the forty-nine failures before it");
		assertEquals(0, pass.retries(), "the slot was filled and its retries were not forgotten");
	}

	/** A report is what a finished founding has; an unspent countdown is a cursor, not a shortfall. */
	@Test
	void theReportOfARunningFoundingIsRefused() {
		PlacementPass pass = pass(3, shipped());

		assertThrows(IllegalStateException.class, pass::report);
		pass.step();
		assertThrows(IllegalStateException.class, pass::report);
	}

	/** The dial's bottom opens finished-in-all-but-name and never touches the pool or the stream. */
	@Test
	void aDialOfNoneOpensAtItsCompletion() {
		PlacementPool pool = shipped();
		PlacementPass pass = pass(CivilizationCount.NONE, pool);

		assertEquals(PlacementPass.Phase.COMPLETING, pass.phase());
		assertFalse(pass.step(), "a founding with nothing to place ran a step of something");
		assertEquals(PlacementPass.Phase.FINISHED, pass.phase());
		assertEquals(0, pass.report().refills(), "a dial of zero dealt a cycle");
		assertTrue(pool.isEmpty(), "nor its stream: the pool was never dealt");
	}

	/** A finished founding stays finished, however many times it is driven. */
	@Test
	void steppingAFinishedFoundingDoesNothing() {
		PlacementPass pass = pass(3, shipped());
		CivPlacement.Report report = pass.run();

		assertFalse(pass.step());
		assertFalse(pass.step());
		assertEquals(report, pass.report(), "a finished founding was re-run into a second report");
		assertEquals(3, pass.placedCount());
	}

	@Test
	void aNegativeCountIsRefused() {
		assertThrows(IllegalArgumentException.class, () -> PlacementPass.over(-1, shipped(),
				RandomSource.create(SEED), PlacementPassTest::founds));
	}

	private static PlacementPass pass(int asked, PlacementPool pool) {
		return PlacementPass.over(asked, pool, RandomSource.create(SEED), PlacementPassTest::founds);
	}

	private static Optional<Civilization> founds(Placement placement, int ordinal) {
		return Optional.of(civ(placement, ordinal));
	}

	private static Civilization civ(Placement placement, int ordinal) {
		return Civilization.founded(CivId.of(SEED, ordinal), placement.template().id(),
				placement.people().id(), new Name(placement.people().language(), id("civilization"),
						List.of(new Name.Part(id("iron"), id("noun")))), 1);
	}

	/** A pack of {@code pairs} one-people templates, which is a cycle longer than the retry bound. */
	private static PlacementPool manyPairs(int pairs) {
		CivTemplate shipped = ShippedCivTemplates.load().get(id("mountain")).orElseThrow();
		Map<Identifier, CivTemplate> byId = new LinkedHashMap<>();

		for (int i = 0; i < pairs; i++) {
			byId.put(id("mountain_" + i), new CivTemplate(id("mountain_" + i),
					shipped.defaultSiteType(), shipped.siteShaping(), shipped.ethics(),
					shipped.values(), shipped.positions(), List.of(DWARF), shipped.evil()));
		}

		return PlacementPool.of(ShippedRaces.load(), CivTemplates.of(byId));
	}

	private static PlacementPool shipped() {
		return PlacementPool.of(ShippedRaces.load(), ShippedCivTemplates.load());
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}
}
