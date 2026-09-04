package com.dwarfcraft.sim.region;

import com.dwarfcraft.sim.actor.ActorRosterData;
import com.dwarfcraft.sim.birth.ConceptionQueue;
import com.dwarfcraft.sim.birth.ConceptionQueueData;
import com.dwarfcraft.sim.birth.PregnancyQueue;
import com.dwarfcraft.sim.birth.PregnancyQueueData;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.artifact.ArtifactLedger;
import com.dwarfcraft.sim.history.Chronicle;
import com.dwarfcraft.sim.history.WorldHistory;
import com.dwarfcraft.sim.marriage.MarriageQueue;
import com.dwarfcraft.sim.marriage.MarriageQueueData;
import com.dwarfcraft.sim.artifact.ArtifactLedgerData;
import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.figure.FigureLedgerData;
import com.dwarfcraft.sim.figure.TombstoneLedgerData;
import com.dwarfcraft.sim.harness.PooledRegionStorage;
import com.dwarfcraft.sim.population.PopulationPoolData;
import com.dwarfcraft.sim.work.ContentLedger;
import com.dwarfcraft.sim.work.CopyLedger;
import com.dwarfcraft.sim.work.CopyLedgerData;
import com.dwarfcraft.sim.work.ContentLedgerData;
import com.dwarfcraft.sim.figure.RelationLedger;
import com.dwarfcraft.sim.figure.RelationLedgerData;
import com.dwarfcraft.sim.figure.Counters;
import com.dwarfcraft.sim.figure.ShippedCounters;

import net.minecraft.core.BlockPos;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;

/**
 * §S4.5, and the promise §S4.2 makes about it: generation runs on workers, installation runs here,
 * and the server thread never waits for the former.
 *
 * <p><b>Every test in this class is written so that a blocking driver hangs rather than fails.</b>
 * A pass is held open on a latch the test controls; if {@code tick} waited on the future, the test
 * thread would be waiting on a latch only the test thread can release, and the timeout would fire.
 * That is a stronger statement than measuring how long a tick took, which would only ever say "fast
 * today, on this machine".
 */
@Timeout(30)
class RegionDriverTest {
	/** The registry the notability cut reads (§S8.1). Loaded once: it asks per figure. */
	private static final Counters DECLARED = ShippedCounters.load();

	private static final long SEED = 0x1234_5678_9ABC_DEF0L;
	private static final int PRESENT_YEAR = 0;
	private static final RegionDriver.SeedSource SEEDS = pos -> SEED;

	@Test
	void aTickReturnsWhileAPassIsStillRunning() throws Exception {
		CountDownLatch held = new CountDownLatch(1);
		CountDownLatch started = new CountDownLatch(1);

		try (RegionGenerationPool pool = new RegionGenerationPool(1, (pos, seed, owed, tables) -> {
			started.countDown();
			await(held);
			return empty(pos);
		})) {
			RegionDriver driver = driver(pool);
			RegionApproachTracker tracker = approaching(new RegionPos(0, 0));

			assertEquals(1, driver.tick(PRESENT_YEAR, SEEDS, tracker).submitted());
			assertTrue(started.await(10, TimeUnit.SECONDS), "the pass never started");

			// The pass is wedged open. These ticks are the whole point: each one runs the full
			// collect-commit-submit loop against a region that will not finish, and each returns.
			for (int tick = 0; tick < 200; tick++) {
				RegionDriver.Report report = driver.tick(PRESENT_YEAR, SEEDS, tracker);
				assertEquals(0, report.committed(), "a region was installed before it finished");
				assertEquals(1, report.inFlight());
			}

			assertEquals(0, driver.residentCount());

			held.countDown();
			assertEquals(1, drive(driver, tracker), "the finished region never got installed");
			assertTrue(driver.residentOrder().contains(new RegionPos(0, 0)));
		}
	}

	/** Handing out is bounded per tick, however many regions somebody approached at once. */
	@Test
	void submissionIsBoundedPerTick() throws Exception {
		try (RegionGenerationPool pool = instant()) {
			RegionDriver driver = driver(pool);
			RegionApproachTracker tracker = approaching(grid(6));

			assertEquals(RegionDriver.SUBMIT_BUDGET,
					driver.tick(PRESENT_YEAR, SEEDS, tracker).submitted());
		}
	}

	/**
	 * And outstanding work is bounded overall. A player who outruns generation does not build up an
	 * unbounded backlog of passes — the tracker drops what will not fit and history populates
	 * behind them (§S4.2).
	 */
	@Test
	void outstandingPassesStayWithinTheBound() throws Exception {
		CountDownLatch held = new CountDownLatch(1);

		try (RegionGenerationPool pool = new RegionGenerationPool(1, (pos, seed, owed, tables) -> {
			await(held);
			return empty(pos);
		})) {
			RegionDriver driver = driver(pool);
			RegionApproachTracker tracker = approaching(grid(12));

			for (int tick = 0; tick < 100; tick++) {
				driver.tick(PRESENT_YEAR, SEEDS, tracker);
				assertTrue(driver.inFlightCount() <= RegionDriver.MAX_IN_FLIGHT,
						"outstanding passes reached " + driver.inFlightCount());
			}

			assertEquals(RegionDriver.MAX_IN_FLIGHT, driver.inFlightCount(),
					"the pipeline stopped short of the bound it is allowed to run at");
			held.countDown();
		}
	}

	/** Installing is bounded too: the serial half of §S4.5 takes a slice of a tick, not all of it. */
	@Test
	void installationIsBoundedPerTick() throws Exception {
		try (RegionGenerationPool pool = instant()) {
			RegionDriver driver = driver(pool);
			RegionApproachTracker tracker = approaching(grid(6));

			for (int tick = 0; tick < 200; tick++) {
				assertTrue(driver.tick(PRESENT_YEAR, SEEDS, tracker).committed()
						<= RegionDriver.COMMIT_BUDGET);
			}
		}
	}

	/** What comes back gets installed, and what is installed is not asked for again. */
	@Test
	void aFinishedRegionIsInstalledOnceAndNotResubmitted() throws Exception {
		AtomicInteger passes = new AtomicInteger();

		try (RegionGenerationPool pool = new RegionGenerationPool(1, (pos, seed, owed, tables) -> {
			passes.incrementAndGet();
			return empty(pos);
		})) {
			RegionDriver driver = driver(pool);
			RegionPos home = new RegionPos(0, 0);

			drive(driver, approaching(home));
			assertEquals(1, driver.residentCount());
			assertEquals(1, passes.get());

			// Walking out and back in re-requests it, and the driver recognises it is already here.
			drive(driver, approaching(home));
			assertEquals(1, passes.get(), "a resident region was generated a second time");
			assertEquals(1, driver.counts().submitted());
		}
	}

	/**
	 * A pass that throws is reported on the server thread, where the region's context is, and the
	 * pipeline carries on. One broken region must not stop every other region in the world.
	 */
	@Test
	void aFailedPassIsCountedAndTheRestCarryOn() throws Exception {
		RegionPos broken = new RegionPos(0, 0);

		try (RegionGenerationPool pool = new RegionGenerationPool(1, (pos, seed, owed, tables) -> {
			if (pos.equals(broken)) {
				throw new IllegalStateException("this region is deliberately broken");
			}

			return empty(pos);
		})) {
			RegionDriver driver = driver(pool);

			drive(driver, approaching(broken));
			assertEquals(1, driver.counts().failed());
			assertEquals(0, driver.residentCount());

			drive(driver, approaching(new RegionPos(40, 40)));
			assertEquals(1, driver.residentCount(), "one failed region stopped the pipeline");
			assertEquals(1, driver.counts().failed());
		}
	}

	/** Nothing is left running, and nothing is left unwritten. */
	@Test
	void closingAbandonsWorkRatherThanWaitingForIt() throws Exception {
		CountDownLatch held = new CountDownLatch(1);
		RegionDriver driver;

		try (RegionGenerationPool pool = new RegionGenerationPool(1, (pos, seed, owed, tables) -> {
			await(held);
			return empty(pos);
		})) {
			driver = driver(pool);
			driver.tick(PRESENT_YEAR, SEEDS, approaching(new RegionPos(0, 0)));

			// Closes without the pass ever finishing: shutdown does not wait on the heavy layer.
			driver.close();
		}

		assertEquals(0, driver.inFlightCount());
		held.countDown();
	}

	/** The commit half is single-threaded by construction, and says so rather than corrupting. */
	@Test
	void ticksFromAnotherThreadAreRefused() throws Exception {
		try (RegionGenerationPool pool = instant()) {
			RegionDriver driver = driver(pool);
			RegionApproachTracker tracker = approaching(new RegionPos(0, 0));

			Thread other = new Thread(() -> assertThrows(IllegalStateException.class,
					() -> driver.tick(PRESENT_YEAR, SEEDS, tracker)));

			other.start();
			other.join();
		}
	}

	/** Nobody approached anything, so nothing happened. */
	@Test
	void anIdleTickDoesNothing() throws Exception {
		try (RegionGenerationPool pool = instant()) {
			RegionDriver driver = driver(pool);
			RegionApproachTracker tracker = new RegionApproachTracker();

			assertTrue(driver.tick(PRESENT_YEAR, SEEDS, tracker).isIdle());
			assertFalse(driver.tick(PRESENT_YEAR, SEEDS, tracker).submitted() > 0);
		}
	}

	/**
	 * The claim stated as code rather than as timing: the driver contains no way to wait. The tests
	 * above show it does not block on the passes they hold open; this shows there is no shape of
	 * pass it could block on, because the vocabulary for waiting is absent from the file.
	 */
	@Test
	void theDriverContainsNothingThatCanWait() {
		String source = read(Path.of("src/main/java/com/dwarfcraft/sim/region/RegionDriver.java"));
		List<String> found = new ArrayList<>();

		for (String blocking : List.of("\\.join\\(", "\\.get\\(\\)", "\\.await", "Thread\\.sleep",
				"\\.invokeAll", "\\.wait\\(", "CountDownLatch", "\\.allOf\\(")) {
			if (Pattern.compile(blocking).matcher(source).find()) {
				found.add(blocking);
			}
		}

		assertEquals(List.of(), found,
				"the driver can now wait on the heavy layer; the server thread must not (§S4.2)");

		// And the scan is looking at the right file: the non-blocking calls it does make are here.
		assertTrue(source.contains("isDone()") && source.contains("resultNow()"));
	}

	private static String read(Path path) {
		try {
			return Files.readString(path);
		} catch (IOException failure) {
			throw new UncheckedIOException("cannot read " + path.toAbsolutePath(), failure);
		}
	}

	/** Ticks the driver until everything approached has been installed. */
	private static int drive(RegionDriver driver, RegionApproachTracker tracker) throws Exception {
		int committed = 0;

		for (int tick = 0; tick < 2_000; tick++) {
			committed += driver.tick(PRESENT_YEAR, SEEDS, tracker).committed();

			if (driver.inFlightCount() == 0 && driver.readyCount() == 0
					&& tracker.pendingCount() == 0) {
				return committed;
			}

			Thread.sleep(1);
		}

		return committed;
	}

	private static RegionDriver driver(RegionGenerationPool pool) {
		PopulationPoolData pools = new PopulationPoolData();

		FigureLedger ledger = new FigureLedger(new FigureLedgerData(), new TombstoneLedgerData(),
				new PooledRegionStorage(pools));

		return new RegionDriver(pool, new RegionCache(new RegionStateData()),
				committerOver(ledger, pools));
	}

	/** The ledgers a committer needs, with the copy log wired to the content ledger it validates against. */
	private static RegionCommitter committerOver(FigureLedger ledger, PopulationPoolData pools) {
		ContentLedger content = new ContentLedger(new ContentLedgerData());

		return new RegionCommitter(ledger,
			Chronicle.inMemory(WorldHistory.EMPTY), content,
				new CopyLedger(content, new CopyLedgerData()),
				new ArtifactLedger(new ArtifactLedgerData()), new RelationLedger(new RelationLedgerData()),
				new MarriageQueue(new MarriageQueueData()),
				new ConceptionQueue(new ConceptionQueueData()),
			new PregnancyQueue(new PregnancyQueueData()), new ActorRosterData(), pools,
			NotabilityFilter.declaredBy(() -> DECLARED), RegionOwners.nobody());
	}

	private static RegionGenerationPool instant() {
		return new RegionGenerationPool(2, (pos, seed, owed, tables) -> empty(pos));
	}

	/** A region with nothing in it: this class is testing the pipeline, not what it carries. */
	private static GeneratedRegion empty(RegionPos pos) {
		return new RegionScratch(pos, pos.id(SEED), false).freeze();
	}

	private static RegionApproachTracker approaching(RegionPos... regions) {
		return approaching(List.of(regions));
	}

	private static RegionApproachTracker approaching(List<RegionPos> regions) {
		RegionApproachTracker tracker = new RegionApproachTracker();
		List<BlockPos> viewers = new ArrayList<>(regions.size());

		for (RegionPos region : regions) {
			viewers.add(new BlockPos(region.centerBlockX(), 64, region.centerBlockZ()));
		}

		tracker.scan(viewers);
		return tracker;
	}

	/** {@code count} regions, spaced so that no viewer approaches a neighbour's region. */
	private static List<RegionPos> grid(int count) {
		List<RegionPos> regions = new ArrayList<>(count);

		for (int i = 0; i < count; i++) {
			regions.add(new RegionPos(i * 2, 0));
		}

		return regions;
	}

	private static void await(CountDownLatch latch) {
		try {
			if (!latch.await(20, TimeUnit.SECONDS)) {
				throw new IllegalStateException("a held pass was never released");
			}
		} catch (InterruptedException interrupted) {
			Thread.currentThread().interrupt();
		}
	}
}
