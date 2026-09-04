package com.dwarfcraft.sim.region;

import com.dwarfcraft.sim.actor.ActorRosterData;
import com.dwarfcraft.sim.birth.ConceptionQueue;
import com.dwarfcraft.sim.birth.ConceptionQueueData;
import com.dwarfcraft.sim.birth.PregnancyQueue;
import com.dwarfcraft.sim.birth.PregnancyQueueData;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.artifact.ArtifactLedger;
import com.dwarfcraft.sim.gene.Genome;
import com.dwarfcraft.sim.history.WorldHistory;
import com.dwarfcraft.sim.marriage.MarriageQueue;
import com.dwarfcraft.sim.marriage.MarriageQueueData;
import com.dwarfcraft.sim.artifact.ArtifactLedgerData;
import com.dwarfcraft.sim.figure.DeathCauses;
import com.dwarfcraft.sim.figure.DeedCounts;
import com.dwarfcraft.sim.figure.Descent;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.figure.FigureLedgerData;
import com.dwarfcraft.sim.figure.TombstoneLedgerData;
import com.dwarfcraft.sim.harness.PooledRegionStorage;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.population.PopulationPoolData;
import com.dwarfcraft.sim.work.ContentLedger;
import com.dwarfcraft.sim.work.CopyLedger;
import com.dwarfcraft.sim.work.CopyLedgerData;
import com.dwarfcraft.sim.work.ContentLedgerData;
import com.dwarfcraft.sim.region.RegionCommitter.CommitReport;
import com.dwarfcraft.sim.seed.RegionSeeds;
import com.dwarfcraft.sim.skeleton.Skeleton;
import com.dwarfcraft.sim.skeleton.SkeletonGenerator;
import com.dwarfcraft.sim.sizing.WorldShape;
import com.dwarfcraft.sim.figure.RelationLedger;
import com.dwarfcraft.sim.figure.RelationLedgerData;
import com.dwarfcraft.sim.figure.Counters;
import com.dwarfcraft.sim.figure.ShippedCounters;
import com.dwarfcraft.sim.figure.Deeds;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * The Substrate milestone. Everything from §S2 through §S7 meeting at once, on one region.
 *
 * <p><b>Both worlds are founded identically</b> — three hundred years at full resolution, the one
 * pass §S7.1 says every civilized region gets at world creation — and then the same fifty years are
 * run two ways. <b>Lived</b> is a player who stays: the region simulates a year at a time and
 * commits each year as it goes. <b>Away</b> is a player who leaves: the region is evicted, and when
 * they walk back in fifty years later it owes the gap and runs it in one pass, one commit.
 *
 * <p>The gap is the whole point. §S7.2 withdrew "presence generates historical density" and §S7.1
 * founds every civilized region eagerly, so <em>entering a region cold at year 300 is not a thing
 * that happens any more</em> — the one lazy path left in the world is the years a region owes after
 * eviction (§S7.3). Testing the withdrawn path would be testing nothing: it stays green because
 * {@link RegionGenerator} will still run a 0..300 span for anyone who asks, and nothing in a shipped
 * world ever asks.
 *
 * <p>What must come out of that:
 *
 * <ul>
 * <li><b>Identity survives the difference.</b> A person born in year 320 has the same
 * {@link FigureId} whether they were written down in a one-year pass or a fifty-year one. Not a
 * matching name, the same id — which is why committing the gap pass into the lived world mints
 * nothing at all.
 * <li><b>The gap pass is a strict subset.</b> The lived world holds everyone who ever took a
 * profession; the gap holds the ones still alive when the player returned, the ones who left a
 * trace, and the ancestors those two imply (§S7.3, §S7.4, §S7.5). Same compression, same filter,
 * fifty years instead of three hundred.
 * <li><b>Re-derivation is exact</b> and eviction costs nothing (§S6.3).
 * <li><b>Entry order decides nothing</b> (§S4.5).
 * </ul>
 *
 * <p>The history itself is {@link Chronicle}, a test-only {@link AnnualStep}: no History system
 * exists yet, and the Substrate's claim is that whatever one does, these properties hold. Chronicle
 * is written the way a real one must be — a pure function of region and year, addressing its people
 * by (birth year, index) rather than by a running counter, since a counter would restart at every
 * commit boundary and hand the same person two identities.
 */
class SubstrateMilestoneTest {
	/** The registry the notability cut reads (§S8.1). Loaded once: it asks per figure. */
	private static final Counters DECLARED = ShippedCounters.load();

	private static final long WORLD_SEED = 0x1234_5678_9ABC_DEF0L;

	private static final Skeleton SKELETON = SkeletonGenerator.generate(WORLD_SEED, WorldShape.DEFAULT.over(300));

	private static final RegionPos HOME = new RegionPos(0, 0);

	/** The founding: the years every civilized region runs at world creation (§S7.1). */
	private static final int FOUNDED = 300;

	/** How long the player is away. Years of play, not centuries of pre-history (§S7.3). */
	private static final int GAP = 50;

	private static final int PRESENT = FOUNDED + GAP;

	private static final Identifier DWARF = id("dwarf");

	private final AnnualPass pass = AnnualPass.of(new Chronicle());

	@Test
	void theSubstrateHolds() throws Exception {
		assertTrue(SKELETON.isCivilized(HOME), "the milestone needs a region with history in it");

		// The founding both worlds share, committed from the same frozen region into each of them:
		// the two do not diverge until the player does.
		GeneratedRegion founding = generate(HOME, new CatchUpSpan(RegionState.FIRST_YEAR, FOUNDED));

		World lived = new World();
		World away = new World();
		lived.commit(founding);
		away.commit(founding);

		// Fifty years, a year at a time, committing as the world goes.
		for (int year = FOUNDED + 1; year <= PRESENT; year++) {
			lived.commit(generate(HOME, new CatchUpSpan(year - 1, year)));
		}

		// The same fifty years, owed by a region that was evicted and walked back into.
		away.commit(afterTheGap());

		Set<FigureId> witnessed = lived.recorded();
		Set<FigureId> remembered = away.recorded();

		assertTrue(!remembered.isEmpty(), "a caught-up region with no names in it proves nothing");
		assertTrue(witnessed.containsAll(remembered),
			"the gap pass recorded people the lived years never produced; the two disagree about who "
					+ "existed, which means an id depends on when it was generated");
		assertTrue(remembered.size() < witnessed.size(),
			"a fifty-year gap recorded " + remembered.size() + " of the " + witnessed.size()
					+ " people the same fifty witnessed years produced; the notability filter is not "
					+ "filtering (§S7.4)");

		// And what it dropped is exactly what §S7.4 says it may drop: people who were born and died
		// inside the gap without leaving a trace. Anyone alive when the player returned, and anyone
		// the founding already recorded, is in both.
		Map<FigureId, Chronicle.Person> census = Chronicle.census(HOME.id(WORLD_SEED), PRESENT);

		for (FigureId dropped : difference(witnessed, remembered)) {
			Chronicle.Person person = census.get(dropped);

			assertTrue(person != null && person.born() > FOUNDED && person.died() <= PRESENT,
				"the gap pass dropped " + dropped.display() + ", who was not born and buried inside "
						+ "the years nobody watched; the filter is dropping people the world can "
						+ "still point at (§S7.4)");
		}

		// §S3.4 in both worlds: everyone generated is either a headcount or a figure, never both.
		assertEquals(Chronicle.VILLAGERS - witnessed.size(), lived.occupancy());
		assertEquals(Chronicle.VILLAGERS - remembered.size(), away.occupancy());
	}

	/**
	 * The sharpest form of the identity claim: the gap pass does not merely produce comparable
	 * people, it produces the same ones. Committing it into a world that lived those years installs
	 * nothing, because there is nothing there it does not already have.
	 */
	@Test
	void aGapPassCommittedIntoALivedWorldMintsNobody() {
		World lived = new World();
		lived.commit(generate(HOME, new CatchUpSpan(RegionState.FIRST_YEAR, FOUNDED)));

		for (int year = FOUNDED + 1; year <= PRESENT; year++) {
			lived.commit(generate(HOME, new CatchUpSpan(year - 1, year)));
		}

		int before = lived.ledger.size();
		CommitReport report = lived.commit(generate(HOME, new CatchUpSpan(FOUNDED, PRESENT)));

		assertEquals(0, report.figuresMinted(),
			"the gap pass invented a person the world that lived those years lacked");
		assertTrue(report.figuresAlreadyRecorded() > 0);
		assertEquals(before, lived.ledger.size());
	}

	/** §S6.3: a clean region is dropped and re-derived, and the copy is the original. */
	@Test
	void evictionCostsNothingAndReDerivationIsExact() throws Exception {
		RegionStateData states = new RegionStateData();
		World world = new World();

		try (RegionCache cache = new RegionCache(states, 2);
				RegionGenerationPool pool = new RegionGenerationPool(1,
						(pos, seed, owed, tables) -> RegionGenerator.generate(pos, seed, SKELETON, owed, RegionTables.NONE, pass))) {
			// The founding, through the cache, so the baseline every later span is measured from is
			// the one a founded world actually carries rather than a zero this test chose (§S7.1).
			GeneratedRegion founding = pool.submit(HOME, seedOf(HOME), cache.catchUpSpan(HOME, FOUNDED))
					.get(30, TimeUnit.SECONDS);
			cache.install(founding);
			world.commit(founding);

			Set<FigureId> before = world.recorded();

			// Re-derived from the same seed and the same span: identical, field for field.
			assertEquals(founding, RegionGenerator.generate(HOME, seedOf(HOME),
				SKELETON, new CatchUpSpan(RegionState.FIRST_YEAR, FOUNDED), RegionTables.NONE, pass));

			cache.flush();
			evictEverything(cache, pool);

			assertTrue(!cache.isResident(HOME));
			assertEquals(FOUNDED, states.baselineFor(HOME), "the baseline did not survive eviction");

			// Walking back in during the same year owes nothing (§S6.4), so nothing is re-run and
			// nothing is re-recorded. The people are in the ledger, which never unloaded (§S6.2).
			GeneratedRegion reEntered = pool.submit(HOME, seedOf(HOME), cache.catchUpSpan(HOME, FOUNDED))
					.get(30, TimeUnit.SECONDS);

			assertTrue(reEntered.figures().isEmpty(), "a region re-entered in the same year re-ran history");
			assertEquals(0, world.commit(reEntered).figuresMinted());
			assertEquals(before, world.recorded());

			// And walking back in fifty years later owes those fifty and not the three hundred in
			// front of them — the one lazy path §S7.3 leaves in a founded world.
			CatchUpSpan owed = cache.catchUpSpan(HOME, PRESENT);

			assertEquals(new CatchUpSpan(FOUNDED, PRESENT), owed,
				"a region re-entered after a gap owes something other than the years it was away");

			GeneratedRegion afterGap = pool.submit(HOME, seedOf(HOME), owed).get(30, TimeUnit.SECONDS);

			assertEquals(afterGap, RegionGenerator.generate(HOME, seedOf(HOME), SKELETON, owed, RegionTables.NONE, pass),
				"the gap pass is not a pure function of its span");
			assertTrue(!afterGap.figures().isEmpty(), "fifty owed years produced nobody");
		}
	}

	/** §S4.5: regions are generated in parallel and installed serially, and neither order shows. */
	@Test
	void entryOrderDoesNotAffectOutcomes() throws Exception {
		List<RegionPos> approach = List.of(HOME, new RegionPos(1, 0), new RegionPos(0, 1));
		List<GeneratedRegion> regions = new ArrayList<>();

		try (RegionGenerationPool pool = new RegionGenerationPool(3,
				(pos, seed, owed, tables) -> RegionGenerator.generate(pos, seed, SKELETON, owed, RegionTables.NONE, pass))) {
			List<CompletableFuture<GeneratedRegion>> futures = new ArrayList<>();

			for (RegionPos pos : approach) {
				futures.add(pool.submit(pos, seedOf(pos),
					new CatchUpSpan(RegionState.FIRST_YEAR, PRESENT)));
			}

			for (var future : futures) {
				regions.add(future.get(30, TimeUnit.SECONDS));
			}
		}

		World forward = new World();
		World backward = new World();

		for (GeneratedRegion region : regions) {
			forward.commit(region);
		}

		for (GeneratedRegion region : regions.reversed()) {
			backward.commit(region);
		}

		assertEquals(forward.snapshot(), backward.snapshot(), "commit order changed the world");
		assertTrue(forward.recorded().size() > 0);
	}

	private GeneratedRegion generate(RegionPos pos, CatchUpSpan owed) {
		return RegionGenerator.generate(pos, seedOf(pos), SKELETON, owed, RegionTables.NONE, pass);
	}

	/**
	 * The gap pass, produced the way a shipped world produces one: the founding is installed and
	 * flushed, the region is evicted, and the span the re-entry runs comes from the persisted
	 * baseline rather than from this test. A span this test wrote down itself would be a span
	 * production never computes, which is how the old cold arm stayed green while guarding nothing.
	 */
	private GeneratedRegion afterTheGap() throws Exception {
		RegionStateData states = new RegionStateData();

		try (RegionCache cache = new RegionCache(states, 2);
				RegionGenerationPool pool = new RegionGenerationPool(1,
						(pos, seed, owed, tables) -> RegionGenerator.generate(pos, seed, SKELETON, owed, RegionTables.NONE, pass))) {
			cache.install(pool.submit(HOME, seedOf(HOME), cache.catchUpSpan(HOME, FOUNDED))
					.get(30, TimeUnit.SECONDS));
			cache.flush();
			evictEverything(cache, pool);

			CatchUpSpan owed = cache.catchUpSpan(HOME, PRESENT);

			assertEquals(new CatchUpSpan(FOUNDED, PRESENT), owed,
				"the re-entry was handed a span the eviction path would not have produced");

			return pool.submit(HOME, seedOf(HOME), owed).get(30, TimeUnit.SECONDS);
		}
	}

	/** Everyone in {@code all} that {@code some} does not have. */
	private static List<FigureId> difference(Set<FigureId> all, Set<FigureId> some) {
		List<FigureId> only = new ArrayList<>();

		for (FigureId id : all) {
			if (!some.contains(id)) {
				only.add(id);
			}
		}

		return only;
	}

	private void evictEverything(RegionCache cache, RegionGenerationPool pool) throws Exception {
		List<RegionPos> before = new ArrayList<>(cache.residentOrder());

		for (int i = 0; i < cache.capacity() + before.size(); i++) {
			RegionPos filler = new RegionPos(100 + i, 100);
			cache.install(pool.submit(filler, seedOf(filler), CatchUpSpan.none(RegionState.FIRST_YEAR))
					.get(30, TimeUnit.SECONDS));
		}
	}

	private static long seedOf(RegionPos pos) {
		return RegionSeeds.derive(WORLD_SEED, pos.x(), pos.z());
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}

	/** A world's global half: the ledgers and pools a region commits into. */
	private static final class World {
		private final PopulationPoolData pools = new PopulationPoolData();
		private final FigureLedger ledger = new FigureLedger(new FigureLedgerData(),
				new TombstoneLedgerData(), new PooledRegionStorage(pools));
		private final ContentLedger content = new ContentLedger(new ContentLedgerData());
		private final RegionCommitter committer = new RegionCommitter(ledger,
			com.dwarfcraft.sim.history.Chronicle.inMemory(WorldHistory.EMPTY), content,
			new CopyLedger(content, new CopyLedgerData()),
			new ArtifactLedger(new ArtifactLedgerData()), new RelationLedger(new RelationLedgerData()),
			new MarriageQueue(new MarriageQueueData()),
			new ConceptionQueue(new ConceptionQueueData()),
			new PregnancyQueue(new PregnancyQueueData()), new ActorRosterData(), pools,
			NotabilityFilter.declaredBy(() -> DECLARED), RegionOwners.nobody());

		private final Set<FigureId> recorded = new HashSet<>();

		private CommitReport commit(GeneratedRegion region) {
			CommitReport report = committer.commit(region);

			for (GeneratedRegion.PendingFigure figure : region.figures()) {
				if (ledger.resolve(figure.draft().id()).isPresent()) {
					recorded.add(figure.draft().id());
				}
			}

			return report;
		}

		private Set<FigureId> recorded() {
			return Set.copyOf(recorded);
		}

		private int occupancy() {
			int total = 0;

			for (PopulationPoolData.SitePool pool : pools.pools()) {
				total += pools.population(pool.site());
			}

			return total;
		}

		/** Everything two worlds must agree on, in a form that ignores insertion order. */
		private List<String> snapshot() {
			List<String> lines = new ArrayList<>();

			for (PopulationPoolData.SitePool pool : pools.pools()) {
				lines.add("site " + pool.site().display() + " base=" + pool.base()
						+ " here=" + pool.current()
						+ " of " + pool.race().map(Object::toString).orElse("nobody"));
			}

			for (FigureId figure : recorded) {
				lines.add("figure " + figure.display());
			}

			lines.sort(null);
			return List.copyOf(lines);
		}
	}

	/**
	 * A stand-in for History: two villagers take up a profession each year, live forty to eighty
	 * years, occasionally do something the world remembers, and descend from the cohort thirty years
	 * before them.
	 *
	 * <p>Everyone is written down twice — in the year they were named and again in the year they
	 * died — which is what makes the cold and live runs differ at all. A pass that ends while
	 * someone is alive holds a record saying so; a pass that runs past their death holds one saying
	 * that instead, and only the first kind survives the notability filter without a deed behind it.
	 *
	 * <p>Nothing here reads the scratch buffer's history or a counter. A person's id, lifespan,
	 * deeds and parents are all functions of the year they were born and their index in that year's
	 * cohort, which is what lets year 200 write down someone born in year 140 without having been
	 * there when it happened.
	 */
	private static final class Chronicle implements AnnualStep {
		private static final int COHORT = 6;
		private static final int MIN_LIFE = 40;
		private static final int MAX_LIFE = 80;
		private static final int GENERATION = 30;
		private static final int VILLAGERS = 3000;
		private static final int CAPACITY = 5000;

		private static final Identifier MASON = id("mason");
		private static final Identifier SWEPT = id("swept_floor");

		private static final Name NAME = new Name(id("dwarvish"), id("person"),
				List.of(new Name.Part(id("iron"), id("noun"))));

		@Override
		public String name() {
			return "chronicle";
		}

		@Override
		public void run(RegionScratch region, RandomSource random, int year) {
			SiteId site = SiteId.of(region.id(), 0);

			if (region.siteCount() == 0) {
				region.addSite(new SiteDraft(site, DWARF, VILLAGERS));
			}

			for (int index = 0; index < COHORT; index++) {
				region.addFigure(site, person(region, site, year, index, OptionalInt.empty()));
			}

			for (int born = Math.max(1, year - MAX_LIFE); born <= year - MIN_LIFE; born++) {
				for (int index = 0; index < COHORT; index++) {
					if (born + life(born, index) == year) {
						region.addFigure(site,
							person(region, site, born, index, OptionalInt.of(year)));
					}
				}
			}
		}

		/**
		 * Everyone this chronicle would ever produce in {@code region} through {@code through}, by
		 * id. For asking what the filter dropped — a {@link FigureId} is a hash and cannot be read
		 * backwards, so the only way to name the person behind one is to lay the cohorts out again.
		 */
		private static Map<FigureId, Person> census(RegionId region, int through) {
			Map<FigureId, Person> census = new HashMap<>();

			for (int born = 1; born <= through; born++) {
				for (int index = 0; index < COHORT; index++) {
					census.put(figureId(region, born, index),
						new Person(born, born + life(born, index)));
				}
			}

			return census;
		}

		/** When somebody was born and when they were going to die, both fixed at birth. */
		private record Person(int born, int died) {
		}

		private static FigureDraft person(RegionScratch scratch, SiteId site, int born, int index,
				OptionalInt died) {
			RegionId region = scratch.id();
			DeedCounts deeds = died.isEmpty() ? DeedCounts.EMPTY
					: DeedCounts.of(notable(born, index) ? Deeds.COMPOSED_WORK : SWEPT, 1);

			// Their descent, into the pass's own link book, because that is the only place it goes
			// (§5.2) — the closure the milestone measures reads it from there.
			descend(scratch, region, born, index);

			return new FigureDraft(figureId(region, born, index), NAME, DWARF, born, died,
				died.isPresent() ? Optional.of(DeathCauses.OLD_AGE) : Optional.empty(), MASON,
				Optional.of(site), Optional.empty(), deeds, Genome.EMPTY);
		}

		/**
		 * Addressed, not allocated. The ordinal is (birth year, index) rather than "the next one",
		 * so the person born fourth in year 140 is the same person whether the pass that wrote them
		 * down covered one year or three hundred.
		 */
		private static FigureId figureId(RegionId region, int born, int index) {
			return FigureId.of(region, (long) born * COHORT + index);
		}

		/**
		 * Recorded descent is the exception, not the rule (§S3.2): only the two who happen to have
		 * had two figures for parents get a pair of parent links, and it names a specific pair rather than the
		 * whole cohort — otherwise every generation would be everyone's ancestor and the upward
		 * closure would keep the entire world, which is a property of a toy chronicle rather than of
		 * the Substrate.
		 */
		private static void descend(RegionScratch scratch, RegionId region, int born, int index) {
			if (born - GENERATION < 1 || index >= 2) {
				return;
			}

			int mother = (int) (mix(born, index + 91) % COHORT);
			int father = (int) (mix(born, index + 57) % COHORT);

			if (mother == father) {
				return;
			}

			Descent.record(scratch.scope().relations(), figureId(region, born, index),
				figureId(region, born - GENERATION, mother),
				figureId(region, born - GENERATION, father), born);
		}

		private static int life(int born, int index) {
			return MIN_LIFE + (int) (mix(born, index) % (MAX_LIFE - MIN_LIFE));
		}

		private static boolean notable(int born, int index) {
			return mix(born, index) % 17 == 0;
		}

		/** splitmix64, so a person's life is the same on every machine and every run. */
		private static long mix(int born, int index) {
			long z = (long) born * 0x9E37_79B9_7F4A_7C15L + index;
			z = (z ^ (z >>> 30)) * 0xBF58_476D_1CE4_E5B9L;
			z = (z ^ (z >>> 27)) * 0x94D0_49BB_1331_11EBL;
			return Math.abs(z ^ (z >>> 31)) % 1_000_003;
		}
	}
}
