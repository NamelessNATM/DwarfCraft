package com.dwarfcraft.sim.region;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.core.BlockPos;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * §S4.2's trigger: history is asked for because somebody approached, once per approach.
 *
 * <p>The two failure modes this is written against are opposite. A trigger that fires too late
 * makes the player wait at a border for history that should already be building. One that fires too
 * often — the shape a chunk-load hook has — turns generation cost into a function of how much
 * terrain streamed rather than of where anyone went.
 */
class RegionApproachTest {
	private static final int REGION = RegionPos.SIZE_BLOCKS;
	private static final int MARGIN = RegionApproach.MARGIN_BLOCKS;

	@Test
	void standingWellInsideARegionApproachesOnlyIt() {
		assertEquals(List.of(new RegionPos(0, 0)), RegionApproach.from(REGION / 2, REGION / 2));
	}

	/**
	 * The whole point of the word "approach": the region across the border is asked for while the
	 * viewer is still on this side of it, so its history is being built before they arrive.
	 */
	@Test
	void nearingABorderApproachesWhatIsAcrossItBeforeCrossing() {
		int justOutsideTheMargin = REGION - MARGIN - 1;
		int justInsideIt = REGION - MARGIN;

		assertEquals(List.of(new RegionPos(0, 0)), RegionApproach.from(justOutsideTheMargin, REGION / 2));
		assertEquals(List.of(new RegionPos(0, 0), new RegionPos(1, 0)),
				RegionApproach.from(justInsideIt, REGION / 2));

		// And symmetrically on the low side, where the neighbour is behind rather than ahead.
		assertEquals(List.of(new RegionPos(0, 0), new RegionPos(-1, 0)),
				RegionApproach.from(MARGIN - 1, REGION / 2));
	}

	/** A corner is the worst case, and it is four regions rather than nine. */
	@Test
	void aCornerApproachesItsThreeNeighbours() {
		List<RegionPos> approached = RegionApproach.from(REGION + 3, REGION + 3);

		assertEquals(List.of(new RegionPos(1, 1), new RegionPos(0, 1), new RegionPos(1, 0),
				new RegionPos(0, 0)), approached);
	}

	/**
	 * Swept rather than spot-checked: over a couple of regions' worth of positions, every viewer
	 * approaches the region they are standing in, and never more than the bound the margin implies.
	 */
	@Test
	void everyPositionApproachesItsOwnRegionAndNoMoreThanFour() {
		for (int x = -REGION; x < REGION * 2; x += 7) {
			for (int z = -REGION; z < REGION * 2; z += 7) {
				List<RegionPos> approached = RegionApproach.from(x, z);

				assertEquals(RegionPos.ofBlock(x, z), approached.getFirst(),
						"a viewer at " + x + "," + z + " did not approach the region they are in");
				assertTrue(approached.size() <= RegionApproach.MAX_PER_VIEWER,
						"a viewer at " + x + "," + z + " approached " + approached.size() + " regions");
				assertEquals(approached.size(), Set.copyOf(approached).size(),
						"a viewer at " + x + "," + z + " approached the same region twice");
			}
		}
	}

	/**
	 * The trigger is an edge. Somebody who walks the length of a region asks for it once, not once
	 * per step — which is the difference between this and hanging generation off chunk load.
	 */
	@Test
	void walkingAcrossARegionRequestsEachRegionOnce() {
		RegionApproachTracker tracker = new RegionApproachTracker();
		List<RegionPos> requested = new ArrayList<>();

		// Two regions' worth of walking, a scan every sixteen blocks — far finer than a real player
		// covers in the scan interval.
		for (int x = MARGIN * 2; x < REGION * 2; x += 16) {
			requested.addAll(tracker.scan(List.of(new BlockPos(x, 64, REGION / 2))));
		}

		assertEquals(Set.copyOf(requested).size(), requested.size(),
				"a region was requested more than once during one continuous approach");
		assertTrue(requested.contains(new RegionPos(0, 0)) && requested.contains(new RegionPos(1, 0)),
				"walking from one region into the next requested neither of them");
		assertEquals(requested.size(), tracker.counts().requests());
		assertEquals(0, tracker.counts().dropped());
	}

	/** Standing still costs nothing at all after the first scan. */
	@Test
	void standingStillRequestsNothingFurther() {
		RegionApproachTracker tracker = new RegionApproachTracker();
		List<BlockPos> viewer = List.of(new BlockPos(REGION / 2, 64, REGION / 2));

		assertEquals(List.of(new RegionPos(0, 0)), tracker.scan(viewer));

		for (int scan = 0; scan < 100; scan++) {
			assertEquals(List.of(), tracker.scan(viewer));
		}

		assertEquals(1, tracker.counts().requests());
	}

	/**
	 * Leaving forgets, so returning asks again — necessary because the region may well have been
	 * evicted while nobody was near it (§S6.3), and a request is how it comes back.
	 */
	@Test
	void leavingAndReturningRequestsAgain() {
		RegionApproachTracker tracker = new RegionApproachTracker();
		BlockPos home = new BlockPos(REGION / 2, 64, REGION / 2);
		BlockPos faraway = new BlockPos(REGION * 10, 64, REGION * 10);

		assertEquals(List.of(new RegionPos(0, 0)), tracker.scan(List.of(home)));
		tracker.scan(List.of(faraway));
		assertFalse(tracker.isApproached(new RegionPos(0, 0)));
		assertEquals(List.of(new RegionPos(0, 0)), tracker.scan(List.of(home)));
	}

	/** Two players in the same place want the same region, and it is asked for once. */
	@Test
	void severalViewersInOneRegionRequestItOnce() {
		RegionApproachTracker tracker = new RegionApproachTracker();

		List<RegionPos> requested = tracker.scan(List.of(
				new BlockPos(REGION / 2, 64, REGION / 2),
				new BlockPos(REGION / 2 + 20, 90, REGION / 2 - 20),
				new BlockPos(REGION / 2 - 5, 40, REGION / 2 + 5)));

		assertEquals(List.of(new RegionPos(0, 0)), requested);
	}

	/** Nobody online, nothing approached — history does not populate a world with no one in it. */
	@Test
	void anEmptyWorldRequestsNothing() {
		RegionApproachTracker tracker = new RegionApproachTracker();

		assertEquals(List.of(), tracker.scan(List.of()));
		assertEquals(0, tracker.approachedCount());
		assertEquals(0, tracker.pendingCount());
	}

	/** The scan is on an interval, checked before anyone's position is read. */
	@Test
	void scansHappenOnTheIntervalOnly() {
		int scanTicks = 0;

		for (long tick = 0; tick < RegionApproachTracker.SCAN_INTERVAL_TICKS * 5L; tick++) {
			if (RegionApproachTracker.isScanTick(tick)) {
				scanTicks++;
			}
		}

		assertEquals(5, scanTicks);
		assertTrue(RegionApproachTracker.isScanTick(0));
		assertFalse(RegionApproachTracker.isScanTick(1));
	}

	/** Requests are taken oldest first and in bounded bites — generation sets its own rate. */
	@Test
	void requestsAreTakenOldestFirstAndBounded() {
		RegionApproachTracker tracker = new RegionApproachTracker();

		tracker.scan(List.of(new BlockPos(REGION / 2, 64, REGION / 2)));
		tracker.scan(List.of(new BlockPos(REGION * 3 + REGION / 2, 64, REGION / 2)));

		assertEquals(2, tracker.pendingCount());
		assertEquals(List.of(new RegionPos(0, 0)), tracker.take(1));
		assertEquals(List.of(new RegionPos(3, 0)), tracker.take(4));
		assertEquals(List.of(), tracker.take(4));
		assertThrows(IllegalArgumentException.class, () -> tracker.take(0));
	}

	/**
	 * A request that will not fit is dropped and <em>not</em> remembered as made, so the next scan
	 * asks for it again. Remembering it would lose the region until somebody walked out of the
	 * neighbourhood and back in.
	 */
	@Test
	void aFullQueueDropsTheRequestRatherThanRememberingIt() {
		RegionApproachTracker tracker = new RegionApproachTracker();
		List<BlockPos> viewers = new ArrayList<>();

		// One viewer per region, far enough apart that each approaches only their own.
		for (int i = 0; i < RegionApproachTracker.MAX_PENDING + 4; i++) {
			viewers.add(new BlockPos(i * REGION + REGION / 2, 64, REGION / 2));
		}

		List<RegionPos> requested = tracker.scan(viewers);

		assertEquals(RegionApproachTracker.MAX_PENDING, requested.size());
		assertEquals(RegionApproachTracker.MAX_PENDING, tracker.pendingCount());
		assertEquals(4, tracker.counts().dropped());

		// The dropped four were not marked approached, so draining the queue lets them through.
		tracker.take(RegionApproachTracker.MAX_PENDING);
		assertEquals(4, tracker.scan(viewers).size());
	}

	/** Same players in the same places, same work in the same order — never hash iteration order. */
	@Test
	void theRequestOrderIsDeterministic() {
		List<BlockPos> viewers = new ArrayList<>();

		for (int i = 0; i < 20; i++) {
			viewers.add(new BlockPos(i * REGION * 2 + REGION / 2, 64, (19 - i) * REGION * 2));
		}

		List<RegionPos> first = new RegionApproachTracker().scan(viewers);
		List<RegionPos> second = new RegionApproachTracker().scan(viewers);

		assertEquals(first, second);
		assertEquals(new ArrayList<>(new HashSet<>(first)).size(), first.size());
	}
}
