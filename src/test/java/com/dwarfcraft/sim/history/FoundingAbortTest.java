package com.dwarfcraft.sim.history;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.history.FoundingAttempts.Placed;
import com.dwarfcraft.sim.history.FoundingAttempts.Years;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * T2.6b: the bound on the re-roll, which is the player rather than a number.
 *
 * <p>T2.6 left the re-rollable reason unbounded and refused to invent a cap, which was right. What
 * it also concluded was that nothing else went there, and that was wrong: DF's re-roll is unbounded
 * <em>and watched</em>, and the watching half — a count the player can see climbing and a key that
 * stops it — is a mechanic to copy rather than a number to guess. These are the tests for that half.
 *
 * <p>What is deliberately not here is a test that some number of attempts is too many. There is no
 * such number, and asserting one would be the guess §S3.2.3 refused.
 *
 * <h2>What F1.2 took out of reach</h2>
 *
 * <p><b>A second attempt is no longer reachable, so the tests that needed one are gone.</b> Every
 * reject reason is the loaded packs' rather than the seed's since the exclusive seat pool was
 * replaced by a crowding penalty ({@link CivSeats}), so a Reject is refused rather than re-rolled and
 * this loop runs exactly one attempt. What went with that: the player stopping a re-roll part-way,
 * the abort being asked between attempts rather than inside one, and fifty discarded worlds proving
 * the loop invents no cap of its own.
 *
 * <p>The abort itself is untouched and still tested at both of its remaining moments — before the
 * first attempt, and at every year boundary inside the accepted one, which is where the minutes are.
 * The rest comes back with a seed-decided reason; see {@link RejectReason}.
 */
class FoundingAbortTest {
	private static final long SEED = 0xAB0DED;

	@AfterEach
	void closeTheBoard() {
		FoundingInProgress.clear();
	}

	// --- the abort as a bound on the loop ----------------------------------------------------

	/** Stopped before anything was founded at all, which is a legal moment to stop. */
	@Test
	void anAbortBeforeTheFirstAttemptFoundsNothing() {
		int[] attempts = {0};

		FoundingAborted aborted = assertThrows(FoundingAborted.class, () ->
				FoundingAttempts.found(SEED, RejectPolicy.DEFAULT, () -> true, FoundingWatch.none(),
						(stream, attempt) -> {
							attempts[0]++;
							return Placed.clean("world");
						}, Years.none()));

		assertEquals(0, attempts[0], "a world was founded after the player had already left");
		assertEquals(0, aborted.attemptIndex());
	}

	/** A founding nobody stopped ends the way it always did. */
	@Test
	void anUnstoppedFoundingIsUnchanged() {
		FoundingAttempts.Founded<String> founded = FoundingAttempts.found(SEED, RejectPolicy.DEFAULT,
				FoundingAbort.never(), FoundingWatch.none(),
				(stream, attempt) -> Placed.clean("world " + attempt), Years.none());

		assertEquals("world 0", founded.world());
		assertEquals(0, founded.attemptIndex());
	}

	// --- the year boundary inside one attempt ------------------------------------------------

	/**
	 * A single founding is minutes long before any re-roll is involved, so the abort is also asked at
	 * every year — of the world tier and of every civilized region, because both report through the
	 * one progress sink {@code WorldFounding} composes.
	 */
	@Test
	void aFoundingIsAlsoStoppableAtAYearBoundary() {
		PreHistoryProgress checked = FoundingAbort.checkedEachYear(() -> true, 3);

		FoundingAborted aborted =
				assertThrows(FoundingAborted.class, () -> checked.year(17, 500));

		assertEquals(3, aborted.attemptIndex(), "the abort does not name the attempt it stopped");
	}

	/** Beginning and ending are not moments a founding is abandoned at; running is. */
	@Test
	void theYearCheckDoesNotRefuseAFoundingThatIsOverOrHasNotStarted() {
		PreHistoryProgress checked = FoundingAbort.checkedEachYear(() -> true, 0);

		checked.begin(500);
		checked.end(500, 1L);
	}

	@Test
	void aFoundingNobodyStoppedRunsEveryYear() {
		PreHistoryProgress checked = FoundingAbort.checkedEachYear(FoundingAbort.never(), 0);

		for (int year = 1; year <= 500; year++) {
			checked.year(year, 500);
		}
	}

	// --- the board the screen reads ----------------------------------------------------------

	@Test
	void nothingIsFoundingUntilSomethingIs() {
		assertFalse(FoundingInProgress.founding());
		assertNull(FoundingInProgress.current());
	}

	@Test
	void aFoundingOnTheBoardCarriesItsAttemptAndItsClock() throws InterruptedException {
		FoundingInProgress.begin();
		Thread.sleep(5L);

		FoundingInProgress.Attempt current = FoundingInProgress.current();

		assertNotNull(current);
		assertEquals(0, current.index());
		assertFalse(current.hasDiscarded(), "the first attempt is not a re-roll");
		assertTrue(current.elapsedNanos() > 0L, "the clock the player is watching does not run");
	}

	/**
	 * The reason survives the attempt it belonged to. It is the fact that turns "attempt 4" from a
	 * number to endure into a sentence saying which dial to move, so it stays on screen through the
	 * next attempt rather than flashing between two.
	 */
	@Test
	void theReasonTheLastAttemptWasDiscardedIsCarriedIntoTheNext() {
		FoundingWatch watch = FoundingInProgress.watch();

		FoundingInProgress.begin();
		watch.begun(0);
		watch.discarded(0, Set.of(RejectReason.NO_ENTITY_DEFINITIONS), 800L, 800L);
		watch.begun(1);

		FoundingInProgress.Attempt current = FoundingInProgress.current();

		assertEquals(1, current.index());
		assertTrue(current.hasDiscarded());
		assertEquals(EnumSet.of(RejectReason.NO_ENTITY_DEFINITIONS), current.lastDiscarded());
		assertEquals(800L, current.rejectedNanos(), "what the discards cost was dropped on the way");
	}

	/** An accepted world is not a founding in progress, so the screen has nothing more to say. */
	@Test
	void anAcceptedWorldClosesTheBoard() {
		FoundingWatch watch = FoundingInProgress.watch();

		FoundingInProgress.begin();
		watch.begun(0);
		watch.accepted(0, Set.of(), 10L, 0L);

		assertFalse(FoundingInProgress.founding());
	}

	/**
	 * An abort belongs to the founding it was asked for. A player who abandons one world and creates
	 * another must not have the second abandoned out from under them by the first one's flag.
	 */
	@Test
	void anAbortIsNotInheritedByTheNextWorld() {
		FoundingInProgress.begin();
		FoundingInProgress.requestAbort();

		assertTrue(FoundingInProgress.abortRequested());

		FoundingInProgress.clear();
		FoundingInProgress.begin();

		assertFalse(FoundingInProgress.abortRequested(), "the next world inherited an abort");
	}

	@Test
	void theBoardsAbortIsWhatTheLoopAsks() {
		FoundingInProgress.begin();

		FoundingAbort abort = FoundingInProgress.abort();

		assertFalse(abort.requested());
		FoundingInProgress.requestAbort();
		assertTrue(abort.requested());
	}

	// --- the watch -----------------------------------------------------------------------------

	/**
	 * Every attempt announces itself. One of them, now — the discard half of this is asserted against
	 * the watch directly in {@link #theReasonTheLastAttemptWasDiscardedIsCarriedIntoTheNext}, since no run of
	 * the loop can reach a second attempt.
	 */
	@Test
	void theWatchIsToldWhatEveryAttemptCost() {
		List<String> said = new ArrayList<>();

		FoundingAttempts.found(SEED, RejectPolicy.DEFAULT, FoundingAbort.never(), new FoundingWatch() {
			@Override
			public void begun(int attemptIndex) {
				said.add("begun " + attemptIndex);
			}

			@Override
			public void discarded(int attemptIndex, Set<RejectReason> reasons, long attemptNanos,
					long rejectedNanos) {
				said.add("discarded " + attemptIndex + " " + reasons);
			}

			@Override
			public void accepted(int attemptIndex, Set<RejectReason> ignored, long acceptedNanos,
					long rejectedNanos) {
				said.add("accepted " + attemptIndex);
			}
		}, (stream, attempt) -> Placed.clean("world"), Years.none());

		assertEquals(List.of("begun 0", "accepted 0"), said);
	}

	/** The short call is still the log and still nobody watching, which is what a test founds with. */
	@Test
	void theUnwatchedCallSignatureStillFoundsAndStillCannotBeStopped() {
		FoundingAttempts.Founded<String> founded = FoundingAttempts.found(SEED, RejectPolicy.DEFAULT,
				(stream, attempt) -> Placed.clean("world"), Years.none());

		assertEquals(0, founded.attemptIndex());
	}

	/**
	 * The two ways out of the loop are different types, and must stay different. One is a defect in
	 * the toggles or the packs and belongs in a crash log; the other is a player deciding, and
	 * belongs on the world-creation screen.
	 */
	@Test
	void abandoningIsNotTheSameAsRefusing() {
		Throwable refused = assertThrows(IllegalStateException.class, () ->
				FoundingAttempts.found(SEED, RejectPolicy.DEFAULT, FoundingAbort.never(),
						FoundingWatch.none(), (stream, attempt) ->
								new Placed<>("world", Set.of(RejectReason.NO_ENTITY_DEFINITIONS)),
						Years.none()));

		assertFalse(refused instanceof FoundingAborted,
				"a data defect and a player leaving unwind the same way");
	}

}
