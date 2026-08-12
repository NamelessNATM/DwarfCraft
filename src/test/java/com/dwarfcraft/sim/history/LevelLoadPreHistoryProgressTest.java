package com.dwarfcraft.sim.history;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.progress.LevelLoadListener;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * §A10, the loading-screen half: what the founding pass says to the listener the world is already
 * loading against, and what the bar does as a result.
 */
class LevelLoadPreHistoryProgressTest {
	private static final int CHUNKS = 441;
	private static final int YEARS = 500;

	/**
	 * <b>The done criterion, on the channel the client is watching.</b> A five-hundred-year founding
	 * opens the segment it reserved, advances it every year and closes it — so the bar moves for the
	 * whole pass instead of standing still through it.
	 *
	 * <p>It opens with an {@code update}, not a {@code start}: the years were claimed before the
	 * world began loading, and starting the stage a second time would claim them twice.
	 */
	@Test
	void aFoundingOpensAdvancesAndClosesTheStageItReserved() {
		Recorder listener = new Recorder();
		PreHistoryProgress progress = new LevelLoadPreHistoryProgress(listener);

		progress.begin(YEARS);

		for (int year = 1; year <= YEARS; year++) {
			progress.year(year, YEARS);
		}

		progress.end(YEARS, 1_000L);

		assertEquals("update START_SERVER 0/" + YEARS, listener.calls.getFirst());
		assertEquals("finish START_SERVER", listener.calls.getLast());
		assertEquals(YEARS + 2, listener.calls.size(), "a year passed without moving the bar");
		assertEquals("update START_SERVER 1/" + YEARS, listener.calls.get(1));
		assertEquals("update START_SERVER " + YEARS + "/" + YEARS, listener.calls.get(YEARS));
	}

	/** The reservation and, for a world that turns out to be founded already, its release. */
	@Test
	void theRoomIsClaimedBeforeLoadingAndGivenBackIfNothingIsFounded() {
		Recorder listener = new Recorder();

		LevelLoadPreHistoryProgress.reserve(listener, YEARS);
		LevelLoadPreHistoryProgress.release(listener);

		assertEquals(List.of("start START_SERVER " + YEARS, "finish START_SERVER"), listener.calls);
	}

	/**
	 * A world with no pre-history claims nothing, opens nothing, and therefore closes nothing.
	 * Finishing a stage it never started would finalise a segment belonging to whatever the loader
	 * was actually doing.
	 */
	@Test
	void aWorldWithNoPreHistoryTouchesTheLoadingScreenNotAtAll() {
		Recorder listener = new Recorder();
		PreHistoryProgress progress = new LevelLoadPreHistoryProgress(listener);

		LevelLoadPreHistoryProgress.reserve(listener, 0);
		progress.begin(0);
		progress.end(0, 0L);

		assertEquals(List.of(), listener.calls);
	}

	/**
	 * <b>The done criterion, on the bar itself.</b> A model of vanilla's segment arithmetic, read
	 * from 26.2's {@code LevelLoadProgressTracker} bytecode and extended exactly as the mixin
	 * extends it: the bar climbs from 0 to 100% across the chunk load and the founding together, and
	 * never goes backwards at the boundary between them.
	 *
	 * <p>This is what the reservation buys. Appending the founding's weight when the founding opened
	 * — the shape this replaced — moved finished chunk-load work to a smaller fraction of a larger
	 * whole, so the bar stepped down at the phase boundary. That was one unseen frame at 35 ms and is
	 * the standard hang signature at the minutes a large configuration takes.
	 *
	 * <p>It models rather than drives the real tracker because the mixin that makes
	 * {@code START_SERVER} weigh anything is not applied in a plain JUnit run — the tracker here does
	 * what the merged bytecode does, and the numbers are vanilla's own. What it catches is the
	 * mistake that matters: a bar that leaves 0..1, moves backwards anywhere, or never reaches the
	 * end.
	 */
	@Test
	void theBarClimbsFromZeroToOneWithoutEverGoingBackwards() {
		ModelTracker tracker = new ModelTracker();
		List<Float> readings = new ArrayList<>();

		// Ours, before anything is loading: the years are claimed in the denominator and the bar
		// does not move, because there is nothing in the numerator yet to move.
		tracker.reserveFounding(YEARS);
		readings.add(tracker.progress());

		// Vanilla: the initial chunk load assigns the total and runs to completion. The reservation
		// survives that assignment, which is the whole trick.
		tracker.startChunks(CHUNKS);
		readings.add(tracker.progress());

		for (int chunk = 1; chunk <= CHUNKS; chunk++) {
			tracker.updateSegment(chunk, CHUNKS);
			readings.add(tracker.progress());
		}

		tracker.finishSegment();
		readings.add(tracker.progress());

		int boundary = readings.size() - 1;

		// Ours again: the reserved segment opens where the chunk load left the bar and runs on.
		for (int year = 0; year <= YEARS; year++) {
			tracker.updateFounding(year, YEARS);
			readings.add(tracker.progress());
		}

		tracker.finishFounding();
		readings.add(tracker.progress());

		assertMonotonic(readings);
		assertEquals(1.0F, readings.getLast(), 1.0e-6F, "the bar did not reach the end");

		// And the founding is most of what is left to watch, which is the point of weighing it:
		// the player spends the pass looking at a bar that has somewhere to go.
		assertTrue(readings.get(boundary) < 0.5F,
			"the founding barely registers on the bar: " + readings.get(boundary));
	}

	/**
	 * The other world: one that was founded on some earlier start. Its reservation is released
	 * instead of run, which moves the bar <em>forward</em> onto a smaller whole — and it still ends
	 * at the end, which an unreleased reservation would not.
	 */
	@Test
	void anAlreadyFoundedWorldGivesTheRoomBackAndStillReachesTheEnd() {
		ModelTracker tracker = new ModelTracker();
		List<Float> readings = new ArrayList<>();

		tracker.reserveFounding(YEARS);
		tracker.startChunks(CHUNKS);

		for (int chunk = 1; chunk <= CHUNKS; chunk++) {
			tracker.updateSegment(chunk, CHUNKS);
			readings.add(tracker.progress());
		}

		tracker.finishSegment();
		readings.add(tracker.progress());

		assertTrue(readings.getLast() < 1.0F,
			"the chunk load filled the bar on its own, so nothing was reserved for the founding");

		// Nothing to found. The room comes back.
		tracker.finishFounding();
		readings.add(tracker.progress());

		assertMonotonic(readings);
		assertEquals(1.0F, readings.getLast(), 1.0e-6F,
			"a world that was founded already never finished loading");
	}

	private static void assertMonotonic(List<Float> readings) {
		for (int index = 0; index < readings.size(); index++) {
			float reading = readings.get(index);

			assertTrue(reading >= 0.0F && reading <= 1.0F, "the bar left 0..1: " + reading);

			if (index > 0) {
				assertTrue(reading >= readings.get(index - 1),
					"the bar moved backwards at reading " + index + ": " + readings.get(index - 1)
							+ " to " + reading);
			}
		}
	}

	/** Vanilla's arithmetic, plus the reserved segment the mixin adds. */
	private static final class ModelTracker {
		private static final int PREPARE_SERVER_WEIGHT = 10;

		private int totalWeight;
		private int finalizedWeight;
		private int segmentWeight;
		private float segmentFraction;

		private int foundingWeight;
		private boolean foundingOpen;

		/** {@code start(START_SERVER, years)}: room in the denominator, no segment, no movement. */
		void reserveFounding(int years) {
			foundingWeight = years;
			totalWeight += years;
		}

		/**
		 * {@code start(LOAD_INITIAL_CHUNKS, n)}: total is <em>assigned</em>, then a 10-weight
		 * prelude closes — and the mixin adds the reservation back on the way out, because that
		 * assignment threw it away.
		 */
		void startChunks(int chunks) {
			totalWeight = PREPARE_SERVER_WEIGHT + chunks;
			finalizedWeight = PREPARE_SERVER_WEIGHT;
			segmentWeight = chunks;
			segmentFraction = 0.0F;
			totalWeight += foundingWeight;
		}

		void updateSegment(int done, int total) {
			segmentFraction = total == 0 ? 0.0F : (float) done / (float) total;
		}

		void finishSegment() {
			finalizedWeight += segmentWeight;
			segmentWeight = 0;
			segmentFraction = 0.0F;
		}

		/** {@code update(START_SERVER, ...)}: opens the reserved segment on its first call. */
		void updateFounding(int done, int total) {
			if (!foundingOpen) {
				segmentWeight = foundingWeight;
				foundingOpen = true;
			}

			updateSegment(done, total);
		}

		/** {@code finish(START_SERVER)}: finalise what ran, or give back what never did. */
		void finishFounding() {
			if (foundingOpen) {
				finishSegment();
				foundingOpen = false;
			} else {
				totalWeight -= foundingWeight;
			}

			foundingWeight = 0;
		}

		float progress() {
			return totalWeight == 0
					? 0.0F
					: (finalizedWeight + segmentWeight * segmentFraction) / totalWeight;
		}
	}

	/** Every listener call, as a readable line. */
	private static final class Recorder implements LevelLoadListener {
		private final List<String> calls = new ArrayList<>();

		@Override
		public void start(Stage stage, int total) {
			calls.add("start " + stage + " " + total);
		}

		@Override
		public void update(Stage stage, int done, int total) {
			calls.add("update " + stage + " " + done + "/" + total);
		}

		@Override
		public void finish(Stage stage) {
			calls.add("finish " + stage);
		}

		@Override
		public void updateFocus(ResourceKey<Level> level, ChunkPos chunk) {
			calls.add("focus " + chunk);
		}
	}
}
