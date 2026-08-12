package com.dwarfcraft.sim.region;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.artifact.ArtifactLedger;
import com.dwarfcraft.sim.artifact.ArtifactLedgerData;
import com.dwarfcraft.sim.ethics.Cultures;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.figure.FigureLedgerData;
import com.dwarfcraft.sim.figure.TombstoneLedgerData;
import com.dwarfcraft.sim.harness.PooledRegionStorage;
import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.legends.Legends;
import com.dwarfcraft.sim.lexicon.ShippedLexicon;
import com.dwarfcraft.sim.population.PopulationPoolData;
import com.dwarfcraft.sim.population.PopulationPoolData.Headcount;
import com.dwarfcraft.sim.region.RegionCommitter.CommitReport;
import com.dwarfcraft.sim.race.ShippedRaces;
import com.dwarfcraft.sim.random.RandomScope;
import com.dwarfcraft.sim.seed.RegionSeeds;
import com.dwarfcraft.sim.skeleton.Skeleton;
import com.dwarfcraft.sim.skeleton.SkeletonGenerator;
import com.dwarfcraft.sim.sizing.SizingConstants;
import com.dwarfcraft.sim.sizing.WorldShape;
import com.dwarfcraft.sim.work.ContentLedger;
import com.dwarfcraft.sim.work.CopyLedger;
import com.dwarfcraft.sim.work.CopyLedgerData;
import com.dwarfcraft.sim.work.ContentLedgerData;

import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * A generated region has places and people in it, and its history produces a record (§S3, §S7,
 * §A1).
 *
 * <p>This is the pass end to end at the tier that matters: the annual cycle ran over a real region
 * built by production code, not over a scope a harness populated. Everything it asserts was empty
 * before region content existed, and every one of them would go back to empty if site founding or
 * the region recruiter were removed.
 */
class RegionContentTest {
	private static final long WORLD_SEED = 0x5EED_0F_DEC1_5105L;

	private static final int FOUNDED_THROUGH = 300;

	private static final Skeleton SKELETON =
			SkeletonGenerator.generate(WORLD_SEED, WorldShape.DEFAULT.over(FOUNDED_THROUGH));

	/** The real tables, through the real loaders: a region is named out of the shipped lexicon. */
	private static final RegionTables TABLES =
			RegionTables.of(ShippedLexicon.load(), ShippedRaces.load());

	private static final RegionPos HOME = new RegionPos(0, 0);

	@Test
	void aCivilizedRegionIsFoundedWithSettlementsAndTheirPeople() {
		GeneratedRegion region = generate(HOME);

		assertFalse(region.sites().isEmpty(), "a civilized region at the world's heart has nowhere "
				+ "in it; nothing founded a settlement");

		for (SiteDraft site : region.sites()) {
			assertEquals(SizingConstants.WORKSTATIONS_PER_SITE, site.capacity(),
					"a settlement is bounded by its job sites (§S3.6)");
			assertTrue(site.occupancy() > 0, site.id().display() + " was founded empty");
			assertTrue(site.occupancy() <= site.capacity(),
					site.id().display() + " holds more people than it is bounded at");

			for (Headcount headcount : site.population()) {
				assertTrue(TABLES.races().get(headcount.race()).isPresent(),
						headcount.race() + " is not a loaded people");
			}
		}
	}

	@Test
	void threeCenturiesOfARegionProduceFiguresWhoWereBornNamedAndBuried() {
		GeneratedRegion region = generate(HOME);

		assertFalse(region.figures().isEmpty(), "three hundred years of a populated region produced "
				+ "nobody; the quota stage had sites and still recruited no one (§A6)");

		boolean anyDead = false;

		for (GeneratedRegion.PendingFigure pending : region.figures()) {
			FigureDraft draft = pending.draft();

			assertFalse(draft.name().parts().isEmpty(), draft.id().display() + " has an empty name");
			assertTrue(TABLES.races().get(draft.race()).isPresent(),
					draft.id().display() + " is of " + draft.race() + ", which is not a loaded people");
			assertEquals(TABLES.races().get(draft.race()).orElseThrow().language(),
					draft.name().language(), "a person is named in their own people's tongue (§S10.3)");
			anyDead |= draft.isDead();
		}

		assertTrue(anyDead, "nobody died in three hundred years; the universal pass is not running "
				+ "over the people the region produced (§A7)");
	}

	@Test
	void nobodyIsGeneratedOutOfAHeadcountTheirSettlementDoesNotHave() {
		// The scratch pool is the only thing standing between a long history and a commit that
		// throws: the site is established with what it was founded with, and every person minted
		// out of it is debited from that. Generating more people than a region founded would fail
		// at install, centuries after the pass that caused it.
		GeneratedRegion region = generate(HOME);
		int founded = 0;

		for (SiteDraft site : region.sites()) {
			founded += site.occupancy();
		}

		assertTrue(region.figures().size() <= founded, "a region of " + founded + " people produced "
				+ region.figures().size() + " figures; §S3.6's bound is not being enforced");
	}

	@Test
	void aRegionOutsideTheCivilizedExtentIsFoundedWithNothing() {
		RegionPos frontier = new RegionPos(64, 64);

		assertFalse(SKELETON.isCivilized(frontier));
		assertTrue(generate(frontier).sites().isEmpty(), "wilderness was given a settlement");
		assertTrue(generate(frontier).figures().isEmpty(), "wilderness was given people");
	}

	@Test
	void aWorldWithNoDatapackTablesIsFoundedWithNothingRatherThanFailing() {
		GeneratedRegion region = RegionGenerator.generate(HOME, seedOf(HOME), SKELETON,
				span(), RegionTables.NONE);

		assertTrue(region.sites().isEmpty(), "a world with no peoples founded a settlement anyway");
		assertTrue(region.figures().isEmpty(), "a world with no peoples produced people");
	}

	@Test
	void contentIsAPureFunctionOfTheSeedTheSkeletonAndTheTables() {
		assertEquals(generate(HOME), generate(HOME));
	}

	@Test
	void everythingARegionGeneratedCanBeInstalled() {
		// The pass and the commit stage have to agree about how many people a settlement holds. They
		// are wired here rather than asserted about, because the failure mode is a debit throwing at
		// install — centuries of simulated history refused by the tick that tried to land it.
		PopulationPoolData pools = new PopulationPoolData();
		FigureLedger ledger = new FigureLedger(new FigureLedgerData(), new TombstoneLedgerData(),
				new PooledRegionStorage(pools));

		ContentLedger content = new ContentLedger(new ContentLedgerData());
		RegionCommitter committer = new RegionCommitter(ledger, content,
				new CopyLedger(content, new CopyLedgerData()),
				new ArtifactLedger(new ArtifactLedgerData()), pools,
				NotabilityFilter.everyone());

		CommitReport founding = committer.commit(generate(HOME));

		assertTrue(founding.sitesEstablished() > 0, "the founding established no settlement");
		assertTrue(founding.figuresMinted() > 0, "the founding minted nobody");
		assertTrue(founding.worksRecorded() > 0, "the founding recorded no literature");

		// The same region re-entered after eviction, owing the years since. It re-runs its own
		// history from the baseline and must not produce a second population out of a settlement
		// that has already paid for the first (§S6.4, §S3.4).
		CommitReport reEntry = committer.commit(RegionGenerator.generate(HOME, seedOf(HOME),
				SKELETON, new CatchUpSpan(FOUNDED_THROUGH, FOUNDED_THROUGH + 150), TABLES));

		assertEquals(0, reEntry.sitesEstablished(), "a re-entered region founded its settlements "
				+ "again instead of recognising them");
		assertTrue(ledger.size() <= SizingConstants.WORKSTATIONS_PER_SITE * founding.sitesEstablished(),
				"a region of " + founding.sitesEstablished() + " settlements ended up holding "
						+ ledger.size() + " figures across two passes");
	}

	@Test
	void aRegionsOwnHistoryProducesALegendsRecord() {
		RegionScope scope = run(HOME);
		Legends legends = Legends.of(scope.library(), scope.relations(), Cultures.none(),
				List.<CivId>of());

		assertFalse(legends.isEmpty(), "three hundred years of a populated region left no legends: "
				+ legends);
	}

	/** One region, generated the way the pool generates it. */
	private static GeneratedRegion generate(RegionPos pos) {
		return RegionGenerator.generate(pos, seedOf(pos), SKELETON, span(), TABLES);
	}

	/**
	 * The same pass, stopped before the freeze so the scope it ran over can be read.
	 * {@link RegionGenerator} hands the commit stage a frozen result and keeps no scope, so the only
	 * way to ask what a region's history produced is to run the same three calls it makes.
	 */
	private static RegionScope run(RegionPos pos) {
		RegionScratch scratch = new RegionScratch(pos, pos.id(WORLD_SEED),
				SKELETON.isCivilized(pos), TABLES);

		try (RandomScope region = RandomScope.root(seedOf(pos), pos.toString())) {
			try (RandomScope sites = region.push("sites")) {
				RegionSites.found(scratch, SKELETON, sites.random());
			}

			AnnualPass.standard().run(scratch, region, span());
		}

		return scratch.scope();
	}

	private static CatchUpSpan span() {
		return new CatchUpSpan(RegionState.FIRST_YEAR, FOUNDED_THROUGH);
	}

	private static long seedOf(RegionPos pos) {
		return RegionSeeds.derive(WORLD_SEED, pos.x(), pos.z());
	}
}
