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
 * a rejected attempt never run at all (T2.6c). The loop is driven by supplied placements, which is
 * also the only way to test a reason whose only source is deferred.
 *
 * <h2>What F1.2 took out of reach, recorded rather than quietly dropped</h2>
 *
 * <p><b>The discard path is no longer reachable and the tests that drove it are gone.</b> Every
 * remaining reason is the loaded packs' rather than the seed's ({@link RejectReason}), so a Reject
 * is always refused and no run of this loop can reach a second attempt. What went with that:
 * a discarded world being replaced by the next attempt, the rejected-nanosecond accounting, the
 * charge split between a discard and the years it never ran, and one rejected reason re-rolling
 * beside an ignored one.
 *
 * <p>None of that machinery was deleted — it is built, handled, and waiting for a seed-decided
 * reason, the same posture {@link RejectReason#NO_CONTROLLABLE_ENTITY} has. These tests come back
 * with the reason that reaches them, and {@code RejectPolicyTest} is what notices when one arrives.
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

	/**
	 * A stall has two readings and only one of them is this reason.
	 *
	 * <p>F1.2 collapsed them into one — the exclusive seat pool went, so placement could not fail for
	 * want of a seat and a barren cycle had to be an empty one. F1.4 reopened it from the other end: a
	 * template declares the biomes its people found in, so a people this world has no ground for is
	 * refused by every region it is offered. That is the world's doing and there is no other world to
	 * go and get, so it raises nothing and the founding proceeds short (D19). The record of it is
	 * {@link FoundingOutcome}, and this asserts only that the Reject default is not put in front of
	 * a legal world it could not have fixed.
	 */
	@Test
	void aStallForWantOfGroundIsNotThePacksAndRaisesNothing() {
		PlacementPool pool = shipped();
		CivPlacement.Report report = place(9, pool, false);

		assertFalse(pool.candidates().isEmpty(), "the premise: there were people to place");
		assertEquals(ShortfallCause.NOWHERE_TO_STAND, report.cause());
		assertEquals(Set.of(), RejectReason.raisedBy(pool, report));
	}

	/** The reading that is the packs': a pack that ships no template to found anything. */
	@Test
	void aPoolWithNoPairsIsNoEntityDefinitions() {
		PlacementPool pool = PlacementPool.of(ShippedRaces.load(), CivTemplates.of(Map.of()));
		CivPlacement.Report report = place(9, pool, false);

		assertTrue(pool.candidates().isEmpty(), "the premise: a pack that ships no templates");
		assertEquals(ShortfallCause.NO_CANDIDATE_PEOPLES, report.cause());
		assertEquals(Set.of(RejectReason.NO_ENTITY_DEFINITIONS),
				RejectReason.raisedBy(pool, report));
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

	/**
	 * One toggle at a time: an ignored reason does not carry the world past a rejected one — and with
	 * every reason refusing rather than re-rolling, "past" is the refusal.
	 */
	@Test
	void aRejectedReasonStillDecidesBesideAnIgnoredOne() {
		RejectPolicy policy = RejectPolicy.ignoring(RejectReason.NO_ENTITY_DEFINITIONS);

		assertThrows(IllegalStateException.class, () ->
				FoundingAttempts.found(SEED, policy, (stream, attempt) ->
						new Placed<>("short", EnumSet.of(RejectReason.NO_ENTITY_DEFINITIONS,
								RejectReason.NO_CONTROLLABLE_ENTITY)),
						Years.none()));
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
	void theYearsRunOnceForTheAcceptedAttempt() {
		List<String> yearsRunFor = new ArrayList<>();

		Founded<String> founded = FoundingAttempts.found(SEED, RejectPolicy.DEFAULT,
				(stream, attempt) -> Placed.clean("world " + attempt),
				(placement, attempt) -> {
					yearsRunFor.add(placement);
					return placement + ", aged";
				});

		assertEquals(List.of("world 0"), yearsRunFor, "the years ran for something other than the "
				+ "world that was kept, or ran more than once");
		assertEquals("world 0, aged", founded.world());
		assertEquals(0, founded.attemptIndex());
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
				(stream, attempt) -> Placed.clean(stream),
				(stream, attempt) -> stream.isClosed());

		assertTrue(founded.world(), "the years drew from the attempt's own stream, so an attempt index "
				+ "that reached them would re-roll the world tier");
	}

	/**
	 * §S3.2.4's arithmetic, at the one attempt that is still reachable: the accepted attempt is
	 * charged for its years, and nothing is charged as a discard because nothing was discarded.
	 */
	@Test
	void theAcceptedAttemptIsChargedForItsYearsAndNothingElseIs() {
		long years = TimeUnit.MILLISECONDS.toNanos(50);

		Founded<String> founded = FoundingAttempts.found(SEED, RejectPolicy.DEFAULT,
				(stream, attempt) -> Placed.clean("world"),
				(placement, attempt) -> {
					long until = System.nanoTime() + years;

					while (System.nanoTime() < until) {
						Thread.onSpinWait();
					}

					return placement;
				});

		assertTrue(founded.acceptedNanos() >= years, "the kept attempt is charged for its years");
		assertEquals(0L, founded.rejectedNanos(), "nothing was discarded, so nothing was wasted");
		assertEquals(founded.acceptedNanos() + founded.rejectedNanos(), founded.totalNanos());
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

	/** The attempt index lives in the provenance path, where anything downstream can see it. */
	@Test
	void theAttemptIsNamedInTheStreamPath() {
		List<String> paths = new ArrayList<>();

		FoundingAttempts.found(SEED, RejectPolicy.DEFAULT, (stream, attempt) -> {
			paths.add(stream.path());
			return Placed.clean("world");
		}, Years.none());

		assertEquals(List.of(FoundingAttempts.ROOT_TAG + "/attempt:0"), paths);
	}

	/** The first draw of the accepted attempt at {@code seed}. */
	private static List<Integer> rolls(long seed) {
		List<Integer> drawn = new ArrayList<>();

		FoundingAttempts.found(seed, RejectPolicy.DEFAULT, (stream, attempt) -> {
			drawn.add(stream.random().nextInt());
			return Placed.clean("world");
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
						List.of(new Name.Part(id("iron"), id("noun")))), 1);
	}

	private static PlacementPool shipped() {
		return PlacementPool.of(ShippedRaces.load(), ShippedCivTemplates.load());
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}
}
