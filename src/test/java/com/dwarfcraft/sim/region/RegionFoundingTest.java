package com.dwarfcraft.sim.region;

import com.dwarfcraft.sim.actor.ActorRosterData;
import com.dwarfcraft.sim.birth.ConceptionQueue;
import com.dwarfcraft.sim.birth.ConceptionQueueData;
import com.dwarfcraft.sim.birth.PregnancyQueue;
import com.dwarfcraft.sim.birth.PregnancyQueueData;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.artifact.ArtifactLedger;
import com.dwarfcraft.sim.gene.Genome;
import com.dwarfcraft.sim.history.Chronicle;
import com.dwarfcraft.sim.history.WorldHistory;
import com.dwarfcraft.sim.marriage.MarriageQueue;
import com.dwarfcraft.sim.marriage.MarriageQueueData;
import com.dwarfcraft.sim.artifact.ArtifactLedgerData;
import com.dwarfcraft.sim.figure.Counters;
import com.dwarfcraft.sim.figure.DeathCauses;
import com.dwarfcraft.sim.figure.DeedCounts;
import com.dwarfcraft.sim.figure.ShippedCounters;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.figure.FigureLedgerData;
import com.dwarfcraft.sim.figure.TombstoneLedgerData;
import com.dwarfcraft.sim.harness.PooledRegionStorage;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.population.PopulationPoolData;
import com.dwarfcraft.sim.seed.RegionSeeds;
import com.dwarfcraft.sim.skeleton.Skeleton;
import com.dwarfcraft.sim.skeleton.SkeletonGenerator;
import com.dwarfcraft.sim.sizing.WorldShape;
import com.dwarfcraft.sim.work.ContentLedger;
import com.dwarfcraft.sim.work.CopyLedger;
import com.dwarfcraft.sim.work.CopyLedgerData;
import com.dwarfcraft.sim.work.ContentLedgerData;
import com.dwarfcraft.sim.figure.RelationLedger;
import com.dwarfcraft.sim.figure.RelationLedgerData;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.OptionalInt;

/**
 * §S7.1: every civilized region runs its pre-history at world creation, at full resolution.
 *
 * <p>The property this pins is the one §S7.2 replaced presence-generates-density with — a region
 * nobody has been to is <em>not</em> thinner than the one at spawn — plus the two things that make
 * it survive the founding: the people are in the ledger, and the baseline is on disk, so the first
 * player to walk in owes nothing and does not re-run three hundred years on top of the ones that
 * already ran (§S6.4).
 */
class RegionFoundingTest {
	private static final long WORLD_SEED = 0x1234_5678_9ABC_DEF0L;
	private static final Skeleton SKELETON = SkeletonGenerator.generate(WORLD_SEED, WorldShape.DEFAULT.over(300));

	/** Short, because the count under test is regions, not years — the extent is a hundred-odd. */
	private static final int FOUNDED = 12;

	/** The registry the filter reads. Loaded once: {@code leftATrace} asks per figure. */
	private static final Counters DECLARED = ShippedCounters.load();

	private static final Identifier DWARF = id("dwarf");

	private final AnnualPass pass = AnnualPass.of(new Villagers());

	/**
	 * <b>The done criterion.</b> Every region in the extent is founded, through the same span, and
	 * every one of them leaves a baseline behind. Nothing outside the extent is touched.
	 */
	@Test
	void everyCivilizedRegionIsFoundedThroughTheSameSpan() {
		World world = new World();
		Founding founding = world.found(FOUNDED);

		List<RegionPos> extent = SKELETON.extent().ordered();

		assertTrue(extent.size() > 1, "a one-region extent would prove nothing about all of them");
		assertEquals(extent.size(), founding.report.regions(),
			"the founding ran a different number of regions than the extent has");
		assertEquals(extent.size(), world.states.size(),
			"a founded region left no baseline; the first player in would re-run its whole history");

		for (RegionPos pos : extent) {
			assertEquals(FOUNDED, world.states.baselineFor(pos),
				"region " + pos + " was not founded through the world's own span");
		}

		// And the far frontier, outside the extent, is ordinary Minecraft: no pass, no baseline.
		assertFalse(world.states.contains(new RegionPos(64, 64)));
	}

	/**
	 * <b>Density does not depend on where anyone walked (§S7.2).</b> Two regions of the same world,
	 * one of which a player might never reach, hold the same number of people — and the count is the
	 * whole cohort the pass produced, not the survivors of a filter.
	 */
	@Test
	void aRegionNobodyHasBeenToIsAsDeepAsTheOneAtSpawn() {
		World world = new World();
		world.found(FOUNDED);

		List<RegionPos> extent = SKELETON.extent().ordered();
		int atSpawn = world.recordedIn(new RegionPos(0, 0));
		int atTheEdge = world.recordedIn(extent.getLast());

		assertTrue(atSpawn > 0, "the region at spawn was founded with nobody in it");
		assertEquals(atSpawn, atTheEdge,
			"the region at the edge of the world is thinner than the one at spawn; that is the rule "
					+ "§S7.2 withdrew");
		assertEquals(Villagers.PER_YEAR * FOUNDED, atSpawn,
			"the founding recorded fewer people than the pass produced, so it filtered (§S7.4)");
	}

	/**
	 * §S7.4: the commit filter is retained and not applied at founding. Run the same regions through
	 * the shipped filter to show there was something for it to drop, and that founding kept it.
	 */
	@Test
	void foundingKeepsThePeopleAPlayTimeCatchUpWouldDrop() {
		World founded = new World();
		founded.found(FOUNDED);

		World filtered = new World(NotabilityFilter.declaredBy(() -> DECLARED));
		filtered.found(FOUNDED);

		assertTrue(filtered.ledger.size() > 0, "the filtered world kept nobody, which proves nothing");
		assertTrue(founded.ledger.size() > filtered.ledger.size(),
			"founding recorded no more than a filtered catch-up would have (" + founded.ledger.size()
					+ " vs " + filtered.ledger.size() + "), so the filter is running at founding");
	}

	/**
	 * The point of writing the baseline: a player walking into a founded region on the first day
	 * owes nothing, so the one lazy path left is the years a region is away for (§S7.3, §S6.4).
	 */
	@Test
	void walkingIntoAFoundedRegionOwesNothing() {
		World world = new World();
		world.found(FOUNDED);

		try (RegionCache cache = new RegionCache(world.states)) {
			for (RegionPos pos : SKELETON.extent().ordered()) {
				assertTrue(cache.catchUpSpan(pos, FOUNDED).isEmpty(),
					"region " + pos + " owes years it already ran at founding");
			}

			// And after fifty years of play it owes those fifty, and not the founding in front.
			assertEquals(new CatchUpSpan(FOUNDED, FOUNDED + 50),
				cache.catchUpSpan(new RegionPos(0, 0), FOUNDED + 50));
		}
	}

	/** §A9: a world with no pre-history founds no regions, and says so rather than running empty. */
	@Test
	void aYearZeroWorldFoundsNothing() {
		World world = new World();
		Founding founding = world.found(0);

		assertTrue(founding.report.isEmpty());
		assertEquals(0, world.states.size(), "a year-zero world wrote a baseline for a year that is 0");
		assertEquals(0, world.ledger.size());
		assertEquals(List.of(), founding.progress);
	}

	/** The bar has something to move on: one report per region, in order, ending at the last. */
	@Test
	void theFoundingReportsOneRegionAtATimeUntilTheyAreAllDone() {
		World world = new World();
		Founding founding = world.found(FOUNDED);

		int total = SKELETON.extent().size();
		List<String> expected = new ArrayList<>(total);

		for (int done = 1; done <= total; done++) {
			expected.add(done + "/" + total);
		}

		assertEquals(expected, founding.progress);
	}

	/**
	 * <b>§A13: a founding driven a slice at a time is the same founding.</b> An operator founding a
	 * dedicated server's world from a command cannot block the tick it runs in — the watchdog kills
	 * the process — so the work is advanced in slices instead. That is only allowed to change how
	 * long it takes, never what it produces: same regions, same order, same people, same baselines,
	 * same progress reported.
	 */
	@Test
	void aSlicedFoundingLandsOnTheSameWorldAsABlockingOne() {
		World blocking = new World();
		Founding whole = blocking.found(FOUNDED);

		World sliced = new World();
		Founding slices = sliced.foundInSlices(FOUNDED);

		assertEquals(whole.report.regions(), slices.report.regions());
		assertEquals(whole.report.throughYear(), slices.report.throughYear());
		assertEquals(whole.report.commits(), slices.report.commits(),
			"the sliced founding committed something different from the blocking one");
		assertEquals(whole.progress, slices.progress,
			"the sliced founding reported its regions in a different order");

		for (RegionPos pos : SKELETON.extent().ordered()) {
			assertEquals(blocking.states.baselineFor(pos), sliced.states.baselineFor(pos),
				"region " + pos + " was founded through a different span by the sliced founding");
			assertEquals(blocking.recordedIn(pos), sliced.recordedIn(pos),
				"region " + pos + " holds a different number of people after a sliced founding");
		}
	}

	/**
	 * <b>A slice never waits.</b> This is the property the watchdog cares about: {@code advance}
	 * returns when the oldest region in flight is not finished, rather than joining it. A regression
	 * to a blocking join would pass every other test here and then kill a dedicated server the first
	 * time a founding ran long — which is the case the sliced path exists for.
	 */
	@Test
	void aSliceReturnsRatherThanWaitingForARegionThatIsStillGenerating() throws Exception {
		World world = new World();
		CountDownLatch held = new CountDownLatch(1);
		CountDownLatch started = new CountDownLatch(1);
		List<String> progress = new ArrayList<>();

		try (RegionGenerationPool pool = new RegionGenerationPool(RegionGenerationPool.MAX_WORKERS,
				(pos, seed, owed, tables) -> {
					started.countDown();
					await(held);
					return RegionGenerator.generate(pos, seed, SKELETON, owed, RegionTables.NONE, pass);
				})) {
			RegionFounding.Job job = RegionFounding.begin(
					SKELETON.extent().ordered(),
					pos -> RegionSeeds.derive(WORLD_SEED, pos.x(), pos.z()),
					FOUNDED, pool, world.committer, world.states,
					(done, total) -> progress.add(done + "/" + total));

			job.advance();
			assertTrue(started.await(10, TimeUnit.SECONDS), "the founding submitted nothing at all");

			// The whole point: every worker is parked inside the generator, and this returns anyway.
			assertTimeoutPreemptively(Duration.ofSeconds(5), job::advance,
				"a slice waited on a region that had not finished generating");

			assertEquals(List.of(), progress, "a slice committed a region that was still generating");
			assertFalse(job.isDone());

			held.countDown();
			job.close();
		}
	}

	private static void await(CountDownLatch latch) {
		try {
			if (!latch.await(30, TimeUnit.SECONDS)) {
				throw new IllegalStateException("the held generator was never released");
			}
		} catch (InterruptedException interrupted) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException(interrupted);
		}
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}

	/** What one founding did, plus what it said while doing it. */
	private record Founding(RegionFounding.Report report, List<String> progress) {
	}

	/** The global half a founding commits into: the ledgers, the pools and the write-back store. */
	private final class World {
		private final PopulationPoolData pools = new PopulationPoolData();
		private final FigureLedger ledger = new FigureLedger(new FigureLedgerData(),
				new TombstoneLedgerData(), new PooledRegionStorage(pools));
		private final RegionStateData states = new RegionStateData();
		private final RegionCommitter committer;

		private World() {
			this(NotabilityFilter.everyone());
		}

		private World(NotabilityFilter filter) {
			ContentLedger content = new ContentLedger(new ContentLedgerData());
			this.committer = new RegionCommitter(ledger,
			Chronicle.inMemory(WorldHistory.EMPTY), content,
					new CopyLedger(content, new CopyLedgerData()),
					new ArtifactLedger(new ArtifactLedgerData()), new RelationLedger(new RelationLedgerData()),
					new MarriageQueue(new MarriageQueueData()),
					new ConceptionQueue(new ConceptionQueueData()),
			new PregnancyQueue(new PregnancyQueueData()), new ActorRosterData(), pools, filter, RegionOwners.nobody());
		}

		/** The founding, over the real extent, driven through the seam the server entry point uses. */
		private Founding found(int throughYear) {
			List<String> progress = new ArrayList<>();

			try (RegionGenerationPool pool = new RegionGenerationPool(RegionGenerationPool.MAX_WORKERS,
					(pos, seed, owed, tables) -> RegionGenerator.generate(pos, seed, SKELETON, owed, RegionTables.NONE, pass))) {
				RegionFounding.Report report = RegionFounding.foundAll(
						SKELETON.extent().ordered(),
						pos -> RegionSeeds.derive(WORLD_SEED, pos.x(), pos.z()),
						throughYear, pool, committer, states,
						(done, total) -> progress.add(done + "/" + total));

				return new Founding(report, progress);
			}
		}

		/**
		 * The same founding, advanced the way a server tick advances it: never blocking, and coming
		 * back for the rest. The yield stands in for the fifty milliseconds between two ticks.
		 */
		private Founding foundInSlices(int throughYear) {
			List<String> progress = new ArrayList<>();

			try (RegionGenerationPool pool = new RegionGenerationPool(RegionGenerationPool.MAX_WORKERS,
					(pos, seed, owed, tables) -> RegionGenerator.generate(pos, seed, SKELETON, owed, RegionTables.NONE, pass))) {
				RegionFounding.Job job = RegionFounding.begin(
						SKELETON.extent().ordered(),
						pos -> RegionSeeds.derive(WORLD_SEED, pos.x(), pos.z()),
						throughYear, pool, committer, states,
						(done, total) -> progress.add(done + "/" + total));

				while (!job.isDone()) {
					job.advance();
					Thread.yield();
				}

				job.close();
				return new Founding(job.report(), progress);
			}
		}

		/** How many of {@code pos}'s people are in the ledger. */
		private int recordedIn(RegionPos pos) {
			int recorded = 0;

			for (int ordinal = 0; ordinal < Villagers.PER_YEAR * (FOUNDED + 1); ordinal++) {
				if (ledger.resolve(FigureId.of(pos.id(WORLD_SEED), ordinal)).isPresent()) {
					recorded++;
				}
			}

			return recorded;
		}
	}

	/**
	 * A stand-in for History, and deliberately a blunt one: every region produces the same number of
	 * people per year, so "as deep as" is a count two regions can be compared on directly.
	 *
	 * <p>Half of each year's cohort dies the year it is born with nothing to its name, which is
	 * exactly who the shipped filter drops and who founding must keep (§S7.4).
	 */
	private static final class Villagers implements AnnualStep {
		private static final int PER_YEAR = 2;
		private static final int CAPACITY = 500;
		private static final int HEADCOUNT = 400;

		private static final Identifier MASON = id("mason");

		private static final Name NAME = new Name(id("dwarvish"), id("person"),
				List.of(new Name.Part(id("iron"), id("noun"))));

		@Override
		public String name() {
			return "villagers";
		}

		@Override
		public void run(RegionScratch region, RandomSource random, int year) {
			SiteId site = SiteId.of(region.id(), 0);

			if (region.siteCount() == 0) {
				region.addSite(new SiteDraft(site, DWARF, HEADCOUNT));
			}

			// Addressed by year, not allocated: the same person whatever span wrote them down.
			region.addFigure(site, person(region, site, year, 0, OptionalInt.empty()));
			region.addFigure(site, person(region, site, year, 1, OptionalInt.of(year)));
		}

		private static FigureDraft person(RegionScratch region, SiteId site, int year, int index,
				OptionalInt died) {
			return new FigureDraft(
					FigureId.of(region.id(), (long) year * PER_YEAR + index),
					NAME, DWARF, year, died,
					died.isPresent() ? Optional.of(DeathCauses.OLD_AGE) : Optional.empty(),
					MASON, Optional.of(site), Optional.empty(), DeedCounts.EMPTY, Genome.EMPTY);
		}
	}
}
