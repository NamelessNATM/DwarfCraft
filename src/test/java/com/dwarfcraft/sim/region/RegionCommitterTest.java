package com.dwarfcraft.sim.region;

import com.dwarfcraft.sim.actor.ActorRosterData;
import com.dwarfcraft.sim.birth.ConceptionQueue;
import com.dwarfcraft.sim.birth.ConceptionQueueData;
import com.dwarfcraft.sim.birth.PregnancyQueue;
import com.dwarfcraft.sim.birth.PregnancyQueueData;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.artifact.ArtifactLedger;
import com.dwarfcraft.sim.gene.Genome;
import com.dwarfcraft.sim.history.Chronicle;
import com.dwarfcraft.sim.history.WorldHistory;
import com.dwarfcraft.sim.marriage.MarriageQueue;
import com.dwarfcraft.sim.marriage.MarriageQueueData;
import com.dwarfcraft.sim.artifact.ArtifactLedgerData;
import com.dwarfcraft.sim.figure.Counters;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.figure.ShippedCounters;
import com.dwarfcraft.sim.figure.FigureLedgerData;
import com.dwarfcraft.sim.figure.TombstoneLedgerData;
import com.dwarfcraft.sim.harness.PooledRegionStorage;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.population.PopulationPoolData;
import com.dwarfcraft.sim.work.ContentLedger;
import com.dwarfcraft.sim.work.CopyLedger;
import com.dwarfcraft.sim.work.CopyLedgerData;
import com.dwarfcraft.sim.work.ContentLedgerData;
import com.dwarfcraft.sim.region.RegionCommitter.CommitReport;
import com.dwarfcraft.sim.skeleton.Skeleton;
import com.dwarfcraft.sim.skeleton.SkeletonGenerator;
import com.dwarfcraft.sim.sizing.WorldShape;
import com.dwarfcraft.sim.work.Judgement;
import com.dwarfcraft.sim.work.WrittenContent;
import com.dwarfcraft.sim.id.WorkId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.figure.RelationLedger;
import com.dwarfcraft.sim.figure.RelationLedgerData;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

class RegionCommitterTest {
	private static final long WORLD_SEED = 0x1234_5678_9ABC_DEF0L;

	private static final Skeleton SKELETON = SkeletonGenerator.generate(WORLD_SEED, WorldShape.DEFAULT.over(300));

	private static final RegionPos WEST = new RegionPos(0, 0);
	private static final RegionPos EAST = new RegionPos(1, 0);

	private static final Identifier DWARF = id("dwarf");
	private static final Identifier HUMAN = id("human");
	private static final Identifier MASON = id("mason");

	private static final Name NAME = new Name(id("dwarvish"), id("person"),
			List.of(new Name.Part(id("iron"), id("noun"))));

	private static final int VILLAGERS = 20;
	private static final int WORKERS = 6;

	/** The registry the filter reads. Loaded once: {@code leftATrace} asks per figure. */
	private static final Counters DECLARED = ShippedCounters.load();

	private final PopulationPoolData pools = new PopulationPoolData();
	private final FigureLedger ledger = new FigureLedger(new FigureLedgerData(),
			new TombstoneLedgerData(), new PooledRegionStorage(pools));
	private final ContentLedgerData works = new ContentLedgerData();
	private final ContentLedger content = new ContentLedger(works);
	private final CopyLedgerData copyLog = new CopyLedgerData();
	private final RegionCommitter committer = new RegionCommitter(ledger,
			Chronicle.inMemory(WorldHistory.EMPTY), content,
			new CopyLedger(content, copyLog),
			new ArtifactLedger(new ArtifactLedgerData()), new RelationLedger(new RelationLedgerData()),
			new MarriageQueue(new MarriageQueueData()),
			new ConceptionQueue(new ConceptionQueueData()),
			new PregnancyQueue(new PregnancyQueueData()), new ActorRosterData(), pools,
			NotabilityFilter.declaredBy(() -> DECLARED), RegionOwners.nobody());

	/**
	 * <b>Composed works reach the world, and are not subject to the notability cut (§2.1, §S7.4).</b>
	 *
	 * <p>This is the difference between a composition stage and a composition stage that runs. A
	 * work that stayed in the scratch buffer would be indistinguishable from one that was never
	 * composed the moment the buffer was dropped, and nothing downstream would be short of anything
	 * it knew to expect — books have no prune path and nothing counts them, so the loss would be
	 * silent.
	 *
	 * <p>The region here installs no figures at all. That is the point: the author of every one of
	 * these works is dropped, and the works still land, because a book outliving everyone who made
	 * it is the ordinary case rather than an orphan.
	 */
	@Test
	void composedWorksAreInstalledEvenWhenNobodyWhoWroteThemIs() {
		SiteId site = SiteId.of(WEST.id(WORLD_SEED), 0);
		WrittenContent first = work(0, site);
		WrittenContent second = work(1, site);

		CommitReport report = committer.commit(new GeneratedRegion(WEST, WEST.id(WORLD_SEED), true,
				OptionalInt.empty(), List.of(new SiteDraft(site, DWARF, VILLAGERS)), List.of(),
				List.of(first, second), List.of(), List.of(), List.of()));

		assertEquals(2, report.worksRecorded());
		assertEquals(0, report.figuresMinted());
		assertEquals(Optional.of(first), content.resolve(first.id()));
		assertEquals(Optional.of(second), content.resolve(second.id()));
	}

	/**
	 * A retried pass installs what it installed before, and says it did rather than counting it
	 * twice. Registering an identical record is already a no-op on the ledger; what would be wrong
	 * is a report claiming a re-commit produced a second library.
	 */
	@Test
	void reCommittingARegionRecordsItsWorksOnceAndSaysSo() {
		SiteId site = SiteId.of(WEST.id(WORLD_SEED), 0);
		GeneratedRegion region = new GeneratedRegion(WEST, WEST.id(WORLD_SEED), true,
				OptionalInt.empty(), List.of(new SiteDraft(site, DWARF, VILLAGERS)), List.of(),
				List.of(work(0, site)), List.of(), List.of(), List.of());

		assertEquals(1, committer.commit(region).worksRecorded());

		CommitReport again = committer.commit(region);

		assertEquals(0, again.worksRecorded());
		assertEquals(1, again.worksAlreadyRecorded());
		assertEquals(1, content.size());
	}

	private static WrittenContent work(int ordinal, SiteId composedAt) {
		RegionId region = WEST.id(WORLD_SEED);

		return new WrittenContent(WorkId.of(region, ordinal), Optional.empty(),
				Optional.of(FigureId.of(region, 900 + ordinal)), id("manuscript"),
				List.of(), composedAt, 1102, new Judgement(40 + ordinal));
	}

	/**
	 * The item's done criterion. Two regions are built at the same moment on the generation pool,
	 * each minting its own people, and both knowing about the settlement that straddles their
	 * border. They then commit through one thread.
	 */
	@Test
	void twoRegionsGeneratedConcurrentlyCommitWithoutCollidingOrDuplicating() throws Exception {
		Generated generated = generateConcurrently();
		GeneratedRegion west = generated.west();
		GeneratedRegion east = generated.east();

		SiteId border = sharedSite(west);
		assertEquals(border, sharedSite(east), "the two passes must name the shared site identically");

		CommitReport first = committer.commit(west);
		CommitReport second = committer.commit(east);

		// The border settlement is established once and recognised once; each region's own site is
		// established by its owner.
		assertEquals(2, first.sitesEstablished());
		assertEquals(0, first.sitesShared());
		assertEquals(1, second.sitesEstablished());
		assertEquals(1, second.sitesShared());
		assertEquals(3, pools.siteCount(), "the shared settlement was installed twice");

		int minted = first.figuresMinted() + second.figuresMinted();
		assertEquals(2 * WORKERS, minted);
		assertEquals(minted, ledger.size());
		assertEquals(2 * WORKERS, distinctFigureIds(west, east).size(), "two regions minted the same id");

		// §S3.4: minting is a transfer. Everyone generated is either still a headcount or is now a
		// figure, and nobody is both or neither.
		int generatedPeople = people(west) + people(east) - VILLAGERS;
		assertEquals(generatedPeople - minted, occupancy());
	}

	@Test
	void whichRegionCommitsFirstDoesNotChangeTheWorld() throws Exception {
		Generated generated = generateConcurrently();

		committer.commit(generated.west());
		committer.commit(generated.east());

		Snapshot westFirst = snapshot();

		RegionCommitterTest other = new RegionCommitterTest();
		other.committer.commit(generated.east());
		other.committer.commit(generated.west());

		assertEquals(westFirst, other.snapshot(), "commit order changed the outcome");
	}

	@Test
	void committingTheSameRegionTwiceInstallsNothingTheSecondTime() throws Exception {
		GeneratedRegion west = generateConcurrently().west();

		committer.commit(west);
		Snapshot once = snapshot();
		CommitReport again = committer.commit(west);

		assertEquals(0, again.sitesEstablished());
		assertEquals(2, again.sitesShared(), "an already-established site must be recognised, not remade");
		assertEquals(0, again.figuresMinted());
		assertEquals(WORKERS, again.figuresAlreadyRecorded());
		assertEquals(once, snapshot(), "re-committing a region changed the world");
	}

	@Test
	void workersHandRegionsOverAndTheOwnerInstallsThemABudgetAtATime() throws Exception {
		Generated generated = generateConcurrently();

		// Offering is the worker's half and takes no lock; nothing is installed by it.
		CompletableFuture.runAsync(() -> committer.offer(generated.west())).get(5, TimeUnit.SECONDS);
		CompletableFuture.runAsync(() -> committer.offer(generated.east())).get(5, TimeUnit.SECONDS);

		assertEquals(2, committer.pendingCount());
		assertEquals(0, ledger.size());

		CommitReport firstDrain = committer.drain(1);

		assertEquals(1, firstDrain.regions());
		assertEquals(1, committer.pendingCount(), "drain installed more than its budget");

		CommitReport rest = committer.drain();

		assertEquals(1, rest.regions());
		assertTrue(committer.drain().isEmpty());
		assertEquals(2 * WORKERS, ledger.size());
	}

	@Test
	void installingFromAWorkerThreadIsRefused() throws Exception {
		GeneratedRegion west = generateConcurrently().west();
		AtomicReference<Throwable> thrown = new AtomicReference<>();

		Thread worker = new Thread(() -> {
			try {
				committer.commit(west);
			} catch (Throwable e) {
				thrown.set(e);
			}
		}, "dwarfcraft-region-gen-99");

		worker.start();
		worker.join();

		assertTrue(thrown.get() instanceof IllegalStateException,
				"a worker installed into the ledgers, got " + thrown.get());
		assertEquals(0, ledger.size());
		assertEquals(0, pools.siteCount());
	}

	@Test
	void twoPassesThatDisagreeAboutASharedSiteAreRefused() {
		SiteId border = SiteId.of(WEST.id(WORLD_SEED), 1);

		committer.commit(region(WEST, List.of(new SiteDraft(border, DWARF, 100)), List.of()));

		IllegalStateException refused = assertThrows(IllegalStateException.class, () ->
				committer.commit(region(EAST, List.of(new SiteDraft(border, DWARF, 250)), List.of())));

		assertTrue(refused.getMessage().contains("disagree"), refused.getMessage());
		assertEquals(100, pools.base(border), "the refused pass changed the established site");
	}

	@Test
	void aFigureOutOfAHeadcountNobodyEstablishedIsRefused() {
		SiteId elsewhere = SiteId.of(EAST.id(WORLD_SEED), 7);
		SiteId mine = SiteId.of(WEST.id(WORLD_SEED), 0);
		FigureId figure = FigureId.of(WEST.id(WORLD_SEED), 0);

		IllegalStateException refused = assertThrows(IllegalStateException.class, () ->
				committer.commit(region(WEST,
						List.of(new SiteDraft(mine, DWARF, 10)),
						List.of(pending(elsewhere, figure)))));

		assertTrue(refused.getMessage().contains(elsewhere.display()), refused.getMessage());
		assertEquals(0, pools.siteCount(),
				"the region was refused after installing part of itself");
		assertEquals(0, ledger.size());
	}

	/**
	 * The two passes may disagree about a shared site's people as well as its size. A settlement is
	 * one headcount with one race tag (§59.5), so "the same site, of a different people" is a
	 * disagreement about the world in exactly the way a different base is.
	 */
	@Test
	void twoPassesThatDisagreeAboutASharedSitesPeopleAreRefused() {
		SiteId border = SiteId.of(WEST.id(WORLD_SEED), 1);

		committer.commit(region(WEST, List.of(new SiteDraft(border, DWARF, 100)), List.of()));

		IllegalStateException refused = assertThrows(IllegalStateException.class, () ->
				committer.commit(region(EAST, List.of(new SiteDraft(border, HUMAN, 100)), List.of())));

		assertTrue(refused.getMessage().contains("disagree"), refused.getMessage());
		assertEquals(Optional.of(DWARF), pools.race(border),
				"the refused pass changed the established site");
	}

	@Test
	void aRegionNamingTheSameSiteTwiceIsRefused() {
		SiteDraft site = new SiteDraft(SiteId.of(WEST.id(WORLD_SEED), 0), DWARF, 10);

		assertThrows(IllegalStateException.class,
				() -> committer.commit(region(WEST, List.of(site, site), List.of())));
		assertEquals(0, pools.siteCount());
	}

	/**
	 * Builds both regions at once on the generation pool. Each region establishes its own
	 * settlement plus the one on the border, which both passes produce identically because the id
	 * is derived rather than allocated.
	 */
	private Generated generateConcurrently() throws Exception {
		SiteId border = SiteId.of(WEST.id(WORLD_SEED), 1);

		try (RegionGenerationPool pool = new RegionGenerationPool(2, (pos, seed, owed, tables) -> {
			RegionScratch scratch = new RegionScratch(pos, pos.id(WORLD_SEED),
					SKELETON.isCivilized(pos));
			SiteId home = scratch.nextSiteId();

			scratch.addSite(new SiteDraft(home, DWARF, VILLAGERS));
			// The settlement on the border: the same record, produced independently by both passes.
			scratch.addSite(new SiteDraft(border, DWARF, VILLAGERS));

			for (int i = 0; i < WORKERS; i++) {
				scratch.addFigure(home, FigureDraft.living(scratch.nextFigureId(), NAME, DWARF,
						200 + i, MASON, Optional.of(home), Genome.EMPTY));
			}

			return scratch.freeze();
		})) {
			CompletableFuture<GeneratedRegion> west = pool.submit(WEST, 1, CatchUpSpan.none(RegionState.FIRST_YEAR));
			CompletableFuture<GeneratedRegion> east = pool.submit(EAST, 2, CatchUpSpan.none(RegionState.FIRST_YEAR));

			return new Generated(west.get(10, TimeUnit.SECONDS), east.get(10, TimeUnit.SECONDS));
		}
	}

	/** The site both regions produced: the one whose id does not come out of the region's own space. */
	private static SiteId sharedSite(GeneratedRegion region) {
		return region.sites().get(1).id();
	}

	private static Set<FigureId> distinctFigureIds(GeneratedRegion... regions) {
		Set<FigureId> ids = new HashSet<>();

		for (GeneratedRegion region : regions) {
			for (GeneratedRegion.PendingFigure figure : region.figures()) {
				ids.add(figure.draft().id());
			}
		}

		return ids;
	}

	private static int people(GeneratedRegion region) {
		int total = 0;

		for (SiteDraft site : region.sites()) {
			total += site.population();
		}

		return total;
	}

	private int occupancy() {
		int total = 0;

		for (PopulationPoolData.SitePool pool : pools.pools()) {
			total += pools.population(pool.site());
		}

		return total;
	}

	private Snapshot snapshot() {
		List<String> sites = new ArrayList<>();

		for (PopulationPoolData.SitePool pool : pools.pools()) {
			sites.add(pool.site().display() + " base=" + pool.base()
					+ " here=" + pool.current()
					+ " of " + pool.race().map(Object::toString).orElse("nobody"));
		}

		return new Snapshot(List.copyOf(sites), ledger.size());
	}

	private static GeneratedRegion region(RegionPos pos, List<SiteDraft> sites,
			List<GeneratedRegion.PendingFigure> figures) {
		return new GeneratedRegion(pos, pos.id(WORLD_SEED), true, OptionalInt.empty(), sites, figures);
	}

	private static GeneratedRegion.PendingFigure pending(SiteId origin, FigureId id) {
		return new GeneratedRegion.PendingFigure(origin, FigureDraft.living(id, NAME, DWARF, 200,
				MASON, Optional.of(origin), Genome.EMPTY));
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}

	private record Generated(GeneratedRegion west, GeneratedRegion east) {
	}

	/** Everything the commit stage can have changed, in a form two runs can be compared on. */
	private record Snapshot(List<String> sites, int figures) {
	}
}
