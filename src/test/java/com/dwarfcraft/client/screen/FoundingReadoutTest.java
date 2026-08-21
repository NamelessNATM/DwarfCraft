package com.dwarfcraft.client.screen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.history.FoundingInProgress;
import com.dwarfcraft.sim.history.RejectReason;

import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.TimeUnit;

/**
 * T2.6b: what the loading screen says about a founding it is waiting on.
 *
 * <p>Against the language file as it really ships, for the reason {@code SizingLangTest} gives: a
 * missing key does not fail, crash or log — it renders as {@code dwarfcraft.founding.whatever} in the
 * middle of the screen the player is stuck on, which is the one place in the game where they cannot
 * open a console to find out what happened.
 */
class FoundingReadoutTest {
	@BeforeAll
	static void installTheLanguage() {
		ShippedLanguage.install();
	}

	/** A world nobody is founding says nothing rather than saying it is on attempt zero of none. */
	@Test
	void anOrdinaryWorldLoadSaysNothing() {
		assertEquals(List.of(), FoundingReadout.lines(null));
	}

	/**
	 * The first attempt is not called "attempt 1". Almost every world ever created is founded on it,
	 * and naming it would tell a player who will never see a second one that a count exists and that
	 * theirs might climb.
	 */
	@Test
	void theFirstAttemptIsNotCalledAttemptOne() {
		List<String> lines = read(attempt(0, seconds(8), Set.of(), 0L));

		assertEquals(1, lines.size(), "a world on its first attempt said more than it had to");
		assertTrue(lines.getFirst().contains("8s"), lines::toString);
		assertTrue(!lines.getFirst().toLowerCase().contains("attempt"),
				() -> "the common case is described as a re-roll: " + lines);
	}

	/**
	 * And once there is a count, the count is on screen — which is the whole of what makes an
	 * unbounded re-roll something a player can reason about rather than a frozen screen.
	 */
	@Test
	void aReRolledFoundingSaysWhichAttemptAndWhatTheDiscardsCost() {
		List<String> lines = read(attempt(3, seconds(12),
				Set.of(RejectReason.NO_ENTITY_DEFINITIONS), TimeUnit.SECONDS.toNanos(41)));

		assertEquals(3, lines.size(), lines::toString);
		assertTrue(lines.get(0).contains("4") && lines.get(0).contains("12s"),
				() -> "the attempt and its clock are not both there: " + lines.get(0));
		assertTrue(lines.get(1).contains("3") && lines.get(1).contains("41s"),
				() -> "what the discarded worlds cost is not on screen: " + lines.get(1));
	}

	/**
	 * <b>The line that makes the abort a decision instead of a surrender.</b> "Attempt 4" is a number
	 * to endure; "nowhere in this world could seat a civilization" says which dial to move on the
	 * screen the abort returns to.
	 */
	@Test
	void whyTheLastOneWasThrownAwayIsOnScreen() {
		List<String> lines = read(attempt(1, seconds(3),
				Set.of(RejectReason.NO_ENTITY_DEFINITIONS), seconds(9)));

		assertTrue(lines.getLast().contains("no people and template a civilization could be founded from"),
				() -> "the reason is missing or untranslated: " + lines);
	}

	/**
	 * Every reason has a sentence, including the one nothing can raise yet. A fourth reason added to
	 * the enum without a string would ship as a raw key on the one screen that has no console.
	 */
	@Test
	void everyReasonHasASentenceAPlayerCanRead() {
		Set<String> missing = new TreeSet<>();

		for (RejectReason reason : RejectReason.values()) {
			String key = FoundingReadout.reasonKey(reason);

			if (!Language.getInstance().has(key)) {
				missing.add(key);
			}
		}

		assertTrue(missing.isEmpty(), () -> "reasons that would render as raw keys: " + missing);
	}

	/** The button and the message it becomes are both on the screen the player cannot leave. */
	@Test
	void theWayOutIsNamed() {
		for (String key : List.of("dwarfcraft.founding.abort", "dwarfcraft.founding.abandoning")) {
			assertTrue(Language.getInstance().has(key), () -> key + " is untranslated");
		}
	}

	/**
	 * Minutes, because a large founding takes them and four minutes is exactly the wait that reads as
	 * a hang without a clock on it.
	 */
	@Test
	void aWaitIsSaidTheWayAPersonWouldSayIt() {
		assertEquals("0s", FoundingReadout.duration(0L));
		assertEquals("0s", FoundingReadout.duration(-1L), "a clock ran backwards");
		assertEquals("8s", FoundingReadout.duration(8_400L));
		assertEquals("59s", FoundingReadout.duration(59_999L));
		assertEquals("1m 00s", FoundingReadout.duration(60_000L));
		assertEquals("1m 04s", FoundingReadout.duration(64_000L));
		assertEquals("12m 30s", FoundingReadout.duration(750_000L));
	}

	private static List<String> read(FoundingInProgress.Attempt attempt) {
		return FoundingReadout.lines(attempt).stream().map(Component::getString).toList();
	}

	/** An attempt that has been running for {@code elapsedNanos}. */
	private static FoundingInProgress.Attempt attempt(int index, long elapsedNanos,
			Set<RejectReason> lastDiscarded, long rejectedNanos) {
		return new FoundingInProgress.Attempt(index, System.nanoTime() - elapsedNanos, lastDiscarded,
				rejectedNanos);
	}

	private static long seconds(long seconds) {
		return TimeUnit.SECONDS.toNanos(seconds);
	}
}
