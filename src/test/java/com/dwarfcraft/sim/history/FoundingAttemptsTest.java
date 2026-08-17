package com.dwarfcraft.sim.history;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.history.FoundingAttempts.Founded;
import com.dwarfcraft.sim.history.FoundingAttempts.Placed;
import com.dwarfcraft.sim.history.FoundingAttempts.Years;
import com.dwarfcraft.sim.history.PlacementPool.Placement;
import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.race.CivTemplates;
import com.dwarfcraft.sim.race.ShippedCivTemplates;
import com.dwarfcraft.sim.race.ShippedRaces;
import com.dwarfcraft.sim.sizing.CivilizationCount;
import com.dwarfcraft.sim.region.RegionPos;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * T2.6, T2.6c: §S3.2.4's failure handling — the three reasons a founding can be rejected for, the
 * derived re-roll that a Reject means, and the seam it is decided at.
 *
 * <p>Three halves now, tested apart: which reasons a finished placement raises (the bridge from
 * §S3.2.3's report), what the policy then does about them (the attempt loop), and that the years of
 * a rejected attempt never run at all (T2.6c). Nothing here mints — §S3.3's founder does not exist
 * yet — so the loop is driven by supplied placements, which is also the only way to test a reason
 * whose only source is deferred. {@link FoundingRerollTest} drives it over a real placement instead.
 */
class FoundingAttemptsTest {
	private static final long SEED = 0xF0DDED;

	// --- which reasons a finished placement raises -------------------------------------------

	@Test
	void aFoundingThatSeatedItsDialRaisesNothing() {
		PlacementPool pool = shipped();

		assertEquals(Set.of(), RejectReason.raisedBy(pool, place(CivilizationCount.CAP, pool, true)));
	}

	/** A dial of zero succeeded at having no civilizations, so it is not a reason to reject a world. */
	@Test
	void aDialOfZeroRaisesNothing() {
		PlacementPool pool = shipped();

		assertEquals(Set.of(), RejectReason.raisedBy(pool, place(CivilizationCount.NONE, pool, true)));
	}

	/** Pairs to deal and nowhere to seat them: the terrain's answer, and the seed's to re-roll. */
	@Test
	void aStallWithPairsLeftIsNoPlacementLocations() {
		PlacementPool pool = shipped();

		assertFalse(pool.candidates().isEmpty(), "the premise: there were people to place");
		assertEquals(Set.of(RejectReason.NO_PLACEMENT_LOCATIONS),
				RejectReason.raisedBy(pool, place(9, pool, false)));
	}

	/**
	 * The same stall from inside the loop, and a different reason — because the pool is what tells
	 * "nowhere to put them" from "nobody to put there", and only the first is worth another attempt.
	 */
	@Test
	void aPoolWithNoPairsIsNoEntityDefinitions() {
		PlacementPool pool = PlacementPool.of(ShippedRaces.load(), CivTemplates.of(Map.of()));

		assertTrue(pool.candidates().isEmpty(), "the premise: a pack that ships no templates");
		assertEquals(Set.of(RejectReason.NO_ENTITY_DEFINITIONS),
				RejectReason.raisedBy(pool, place(9, pool, false)));
	}

	/**
	 * The third reason's slot is built and nothing can raise it: player figure binding is deferred
	 * (§S3, Deferred), so no founding demands a civilization a player could be bound to. Everything
	 * downstream of the reason handles it anyway — {@link #anIgnoredReasonKeepsTheWorld} and
	 * {@link #aRejectNoAttemptCouldSatisfyIsRefused} both drive it directly.
	 */
	@Test
	void theControllableReasonHasNoSourceYet() {
		PlacementPool shipped = shipped();
		PlacementPool empty = PlacementPool.of(ShippedRaces.load(), CivTemplates.of(Map.of()));

		List<Set<RejectReason>> raised = List.of(
				RejectReason.raisedBy(shipped, place(CivilizationCount.CAP, shipped, true)),
				RejectReason.raisedBy(shipped(), place(9, shipped(), false)),
				RejectReason.raisedBy(empty, place(9, empty, false)));

		for (Set<RejectReason> reasons : raised) {
			assertFalse(reasons.contains(RejectReason.NO_CONTROLLABLE_ENTITY),
					"something raised the reason whose demand does not exist yet");
		}
	}

	// --- what the policy does about them -----------------------------------------------------

	@Test
	void aWorldNobodyRejectsIsTheFirstOne() {
		List<Integer> attempted = new ArrayList<>();
		Founded<String> founded = FoundingAttempts.found(SEED, RejectPolicy.DEFAULT,
				(stream, attempt) -> {
					attempted.add(attempt);
					return Placed.clean("world " + attempt);
				}, Years.none());

		assertEquals(List.of(0), attempted, "a clean world was founded more than once");
		assertEquals("world 0", founded.world());
		assertEquals(0, founded.attemptIndex());
		assertEquals(1, founded.attempts());
		assertFalse(founded.fellShort());
		assertEquals(0L, founded.rejectedNanos(), "nothing was discarded, so nothing was wasted");
	}

	/** Reject means regenerate: the world is thrown away whole and the next derived attempt runs. */
	@Test
	void aRejectedWorldIsDiscardedAndTheNextAttemptRun() {
		Founded<String> founded = FoundingAttempts.found(SEED, RejectPolicy.DEFAULT,
				(stream, attempt) -> attempt < 3
						? new Placed<>("short " + attempt, Set.of(RejectReason.NO_PLACEMENT_LOCATIONS))
						: Placed.clean("world " + attempt), Years.none());

		assertEquals("world 3", founded.world(), "a discarded world was kept");
		assertEquals(3, founded.attemptIndex());
		assertEquals(4, founded.attempts());
		assertTrue(founded.ignored().isEmpty(), "a rejected reason was recorded as ignored");
	}

	/**
	 * The measurement §S3.2.4 asks for rather than the assumption it warns against: what the
	 * discarded placements cost is carried out of the loop, so what an unbounded re-roll is spending
	 * is checkable against a number instead of believed.
	 */
	@Test
	void whatTheDiscardedPlacementsCostIsCarriedOut() {
		Founded<String> founded = FoundingAttempts.found(SEED, RejectPolicy.DEFAULT,
				(stream, attempt) -> {
					// Enough work that a rejected attempt is not free, which is the point being made.
					stream.random().nextInt();
					return attempt < 2
							? new Placed<>("short", Set.of(RejectReason.NO_PLACEMENT_LOCATIONS))
							: Placed.clean("world");
				}, Years.none());

		assertTrue(founded.rejectedNanos() > 0, "two discarded placements cost nothing at all");
		assertTrue(founded.acceptedNanos() > 0);
		assertEquals(founded.acceptedNanos() + founded.rejectedNanos(), founded.totalNanos());
	}

	/**
	 * Ignore falls short and keeps the world — and the shortfall comes out with it, because a
	 * founding that quietly seats fewer civilizations than the readout promised is the failure this
	 * project has recorded twice (§S3.8).
	 */
	@Test
	void anIgnoredReasonKeepsTheWorld() {
		for (RejectReason reason : RejectReason.values()) {
			List<Integer> attempted = new ArrayList<>();
			Founded<String> founded = FoundingAttempts.found(SEED, RejectPolicy.ignoring(reason),
					(stream, attempt) -> {
						attempted.add(attempt);
						return new Placed<>("short world", Set.of(reason));
					}, Years.none());

			assertEquals(List.of(0), attempted, reason + " was ignored and the world re-rolled anyway");
			assertEquals("short world", founded.world());
			assertEquals(EnumSet.of(reason), founded.ignored());
			assertTrue(founded.fellShort());
		}
	}

	/** One toggle at a time: an ignored reason does not carry the world past a rejected one. */
	@Test
	void aRejectedReasonRerollsEvenBesideAnIgnoredOne() {
		RejectPolicy policy = RejectPolicy.ignoring(RejectReason.NO_ENTITY_DEFINITIONS);
		Founded<String> founded = FoundingAttempts.found(SEED, policy, (stream, attempt) ->
				attempt == 0
						? new Placed<>("short", EnumSet.of(RejectReason.NO_ENTITY_DEFINITIONS,
								RejectReason.NO_PLACEMENT_LOCATIONS))
						: new Placed<>("world", Set.of(RejectReason.NO_ENTITY_DEFINITIONS)),
				Years.none());

		assertEquals(1, founded.attemptIndex(), "the rejected reason did not re-roll");
		assertEquals(EnumSet.of(RejectReason.NO_ENTITY_DEFINITIONS), founded.ignored());
	}

	/**
	 * The loop refuses to re-roll against a reason no attempt could stop raising. Without this it is
	 * not a re-roll but a session spent founding worlds to discard, behind a loading screen with no
	 * abort — and the fix is the toggle or the packs, never the seed.
	 */
	@Test
	void aRejectNoAttemptCouldSatisfyIsRefused() {
		for (RejectReason reason : RejectReason.values()) {
			if (reason.rerollable()) {
				continue;
			}

			int[] attempts = {0};
			IllegalStateException thrown = assertThrows(IllegalStateException.class, () ->
					FoundingAttempts.found(SEED, RejectPolicy.DEFAULT, (stream, attempt) -> {
						attempts[0]++;
						return new Placed<>("world", Set.of(reason));
					}, Years.none()));

			assertEquals(1, attempts[0], reason + " was re-rolled against; every attempt raises it");
			assertTrue(thrown.getMessage().contains(reason.name()), "the message does not name the "
					+ "reason whoever reads it has to act on: " + thrown.getMessage());
		}
	}

	// --- the seam: place, decide, then run the years (T2.6c) ---------------------------------

	/**
	 * The whole of T2.6c. DF rejects before history runs, so a rejected attempt costs a placement and
	 * the three hundred years never happen — and the discard is free because there is nothing written
	 * to discard.
	 */
	@Test
	void theYearsOfARejectedAttemptNeverRun() {
		List<String> yearsRunFor = new ArrayList<>();

		Founded<String> founded = FoundingAttempts.found(SEED, RejectPolicy.DEFAULT,
				(stream, attempt) -> attempt < 3
						? new Placed<>("short " + attempt, Set.of(RejectReason.NO_PLACEMENT_LOCATIONS))
						: Placed.clean("world " + attempt),
				(placement, attempt) -> {
					yearsRunFor.add(placement);
					return placement + ", aged";
				});

		assertEquals(List.of("world 3"), yearsRunFor,
				"a discarded world ran its years; that is the founding T2.6 could not throw away");
		assertEquals("world 3, aged", founded.world());
		assertEquals(3, founded.attemptIndex());
	}

	/** And a refusal is reached at the verdict too, so a founding nobody can accept costs no years. */
	@Test
	void aRefusedRejectNeverReachesTheYears() {
		int[] years = {0};

		assertThrows(IllegalStateException.class, () ->
				FoundingAttempts.found(SEED, RejectPolicy.DEFAULT,
						(stream, attempt) ->
								new Placed<>("world", Set.of(RejectReason.NO_ENTITY_DEFINITIONS)),
						(placement, attempt) -> {
							years[0]++;
							return placement;
						}));

		assertEquals(0, years[0], "the years ran on a world the loop was about to refuse");
	}

	/**
	 * The attempt's stream is closed before the years begin, which is what says the two derivations
	 * are separate. The years are the world tier's and each region's, rooted at the world seed and
	 * unmoved by which attempt reached them — only the placement is re-rolled.
	 */
	@Test
	void theYearsRunOutsideTheAttemptsStream() {
		Founded<Boolean> founded = FoundingAttempts.found(SEED, RejectPolicy.DEFAULT,
				(stream, attempt) -> attempt < 1
						? new Placed<>(stream, Set.of(RejectReason.NO_PLACEMENT_LOCATIONS))
						: Placed.clean(stream),
				(stream, attempt) -> stream.isClosed());

		assertTrue(founded.world(), "the years drew from the attempt's own stream, so an attempt index "
				+ "that reached them would re-roll the world tier");
	}

	/**
	 * §S3.2.4's arithmetic, corrected. T2.6 charged a rejected attempt with a whole founding because
	 * the verdict came after one; what a discard costs now is the placement it threw away.
	 */
	@Test
	void aDiscardedAttemptIsNotChargedForYearsItDidNotRun() {
		long years = TimeUnit.MILLISECONDS.toNanos(50);

		Founded<String> founded = FoundingAttempts.found(SEED, RejectPolicy.DEFAULT,
				(stream, attempt) -> attempt < 3
						? new Placed<>("short", Set.of(RejectReason.NO_PLACEMENT_LOCATIONS))
						: Placed.clean("world"),
				(placement, attempt) -> {
					long until = System.nanoTime() + years;

					while (System.nanoTime() < until) {
						Thread.onSpinWait();
					}

					return placement;
				});

		assertTrue(founded.acceptedNanos() >= years, "the kept attempt is charged for its years");
		assertTrue(founded.rejectedNanos() < years, "three discarded placements cost more than a "
				+ "founding's years, so they are being charged for years they never ran: "
				+ founded.rejectedNanos() + "ns");
	}

	// --- the derivation ----------------------------------------------------------------------

	/**
	 * The whole reason Reject ports to Minecraft: one seed yields one accepted world. Attempt
	 * <em>N</em>'s stream is a named child of the world seed's tree, so the same seed re-founds the
	 * same sequence of attempts and accepts the same one.
	 */
	@Test
	void oneSeedYieldsOneAcceptedWorld() {
		assertEquals(rolls(SEED), rolls(SEED), "one seed founded two different worlds");
		assertNotEquals(rolls(SEED), rolls(SEED + 1), "two seeds founded the same world; the attempt "
				+ "streams are not derived from the seed");
	}

	/** And attempt <em>N</em> is a different world from attempt <em>N-1</em>, or nothing re-rolls. */
	@Test
	void eachAttemptIsADifferentWorld() {
		List<Integer> drawn = rolls(SEED);

		assertEquals(4, drawn.size(), "the premise: four attempts were run");
		assertEquals(4, Set.copyOf(drawn).size(), "two attempts of one seed drew the same numbers; a "
				+ "re-roll that re-rolls nothing would reject the same world forever");
	}

	/** The attempt index lives in the provenance path, where anything downstream can see it. */
	@Test
	void theAttemptIsNamedInTheStreamPath() {
		List<String> paths = new ArrayList<>();

		FoundingAttempts.found(SEED, RejectPolicy.DEFAULT, (stream, attempt) -> {
			paths.add(stream.path());
			return attempt < 1
					? new Placed<>("short", Set.of(RejectReason.NO_PLACEMENT_LOCATIONS))
					: Placed.clean("world");
		}, Years.none());

		assertEquals(List.of(FoundingAttempts.ROOT_TAG + "/attempt:0",
				FoundingAttempts.ROOT_TAG + "/attempt:1"), paths);
	}

	/** The first draw of each of four attempts at {@code seed}. */
	private static List<Integer> rolls(long seed) {
		List<Integer> drawn = new ArrayList<>();

		FoundingAttempts.found(seed, RejectPolicy.DEFAULT, (stream, attempt) -> {
			drawn.add(stream.random().nextInt());
			return attempt < 3
					? new Placed<>("short", Set.of(RejectReason.NO_PLACEMENT_LOCATIONS))
					: Placed.clean("world");
		}, Years.none());

		return drawn;
	}

	/**
	 * A whole placement, seated or stalled. {@code seats} false is §S3.3's mint failing everywhere,
	 * which is the only way to reach a stall without touching the pool's data.
	 */
	private static CivPlacement.Report place(int asked, PlacementPool pool, boolean seats) {
		return CivPlacement.place(asked, pool, RandomSource.create(SEED), (placement, ordinal) ->
				seats ? Optional.of(civ(placement, ordinal)) : Optional.empty());
	}

	private static Civilization civ(Placement placement, int ordinal) {
		return Civilization.founded(CivId.of(SEED, ordinal), placement.template().id(),
				placement.people().id(), new Name(placement.people().language(), id("civilization"),
						List.of(new Name.Part(id("iron"), id("noun")))), new RegionPos(ordinal, 0), 1);
	}

	private static PlacementPool shipped() {
		return PlacementPool.of(ShippedRaces.load(), ShippedCivTemplates.load());
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}
}
