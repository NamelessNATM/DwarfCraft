package com.dwarfcraft.sim.artifact;

import com.dwarfcraft.sim.actor.ActorRosterData;
import com.dwarfcraft.sim.birth.ConceptionQueue;
import com.dwarfcraft.sim.birth.ConceptionQueueData;
import com.dwarfcraft.sim.birth.PregnancyQueue;
import com.dwarfcraft.sim.birth.PregnancyQueueData;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.claim.Claim;
import com.dwarfcraft.sim.history.Chronicle;
import com.dwarfcraft.sim.history.WorldHistory;
import com.dwarfcraft.sim.marriage.MarriageQueue;
import com.dwarfcraft.sim.marriage.MarriageQueueData;
import com.dwarfcraft.sim.claim.ClaimLedger;
import com.dwarfcraft.sim.claim.ClaimLedgerData;
import com.dwarfcraft.sim.claim.ClaimSubject;
import com.dwarfcraft.sim.claim.ClaimTypes;
import com.dwarfcraft.sim.claim.HolderId;
import com.dwarfcraft.sim.claim.Place;
import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.figure.FigureLedgerData;
import com.dwarfcraft.sim.figure.TombstoneLedgerData;
import com.dwarfcraft.sim.harness.PooledRegionStorage;
import com.dwarfcraft.sim.id.ArtifactId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.id.WorkId;
import com.dwarfcraft.sim.population.PopulationPoolData;
import com.dwarfcraft.sim.region.GeneratedRegion;
import com.dwarfcraft.sim.region.RegionCommitter;
import com.dwarfcraft.sim.region.RegionOwners;
import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.region.RegionScratch;
import com.dwarfcraft.sim.text.ShippedTextSets;
import com.dwarfcraft.sim.title.Binding;
import com.dwarfcraft.sim.title.TitleTuple;
import com.dwarfcraft.sim.work.ContentLedger;
import com.dwarfcraft.sim.work.CopyLedger;
import com.dwarfcraft.sim.work.CopyLedgerData;
import com.dwarfcraft.sim.work.ContentLedgerData;
import com.dwarfcraft.sim.work.Judgement;
import com.dwarfcraft.sim.work.SiteShelf;
import com.dwarfcraft.sim.work.WrittenContent;
import com.dwarfcraft.sim.figure.RelationLedger;
import com.dwarfcraft.sim.figure.RelationLedgerData;
import com.dwarfcraft.sim.figure.Counters;
import com.dwarfcraft.sim.figure.ShippedCounters;
import com.dwarfcraft.sim.region.NotabilityFilter;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

/**
 * §2.4's two kinds of named thing, and the line between them.
 *
 * <p>A text is a knowledge object: you know it or you do not, and it has no position, true or
 * believed. An artifact is locatable, and a book crosses over only by having one minted for it. The
 * question these tests answer is which books do — <b>the ones a generation pass wrote, and no
 * others</b> — and what the world says when asked about the rest.
 */
class LocatableProxyTest {
	/** The registry the notability cut reads (§S8.1). Loaded once: it asks per figure. */
	private static final Counters DECLARED = ShippedCounters.load();

	private static final long WORLD_SEED = 0x1234_5678_9ABC_DEF0L;

	private static final RegionPos POS = new RegionPos(0, 0);
	private static final RegionId REGION = POS.id(WORLD_SEED);

	private static final Identifier OVERWORLD = Identifier.fromNamespaceAndPath("minecraft", "overworld");
	private static final Place IN_A_RUIN = new Place(OVERWORLD, new BlockPos(-2100, 31, 640));

	/** Somebody who has an opinion about where things are. */
	private static final HolderId SCHOLAR = HolderId.of(FigureId.of(REGION, 900));

	/**
	 * A place that keeps books, so the mint's site path is the one these take. Where a new work
	 * starts is {@code WhereaboutsTest}'s question; what is asked here is which works get a proxy at
	 * all.
	 */
	private static final SiteShelf SHELVES = (site, year) -> 2;

	private final PopulationPoolData pools = new PopulationPoolData();
	private final FigureLedger figures = new FigureLedger(new FigureLedgerData(),
			new TombstoneLedgerData(), new PooledRegionStorage(pools));

	private final ContentLedger content = new ContentLedger(new ContentLedgerData());
	private final ArtifactLedgerData records = new ArtifactLedgerData();
	private final ArtifactLedger artifacts = new ArtifactLedger(records);
	private final ClaimLedger beliefs = new ClaimLedger(new ClaimLedgerData());

	private final RegionCommitter committer = new RegionCommitter(figures,
			Chronicle.inMemory(WorldHistory.EMPTY), content,
			new CopyLedger(content, new CopyLedgerData()), artifacts, new RelationLedger(new RelationLedgerData()),
			new MarriageQueue(new MarriageQueueData()),
			new ConceptionQueue(new ConceptionQueueData()),
			new PregnancyQueue(new PregnancyQueueData()), new ActorRosterData(), pools,
			NotabilityFilter.declaredBy(() -> DECLARED), RegionOwners.nobody());

	/**
	 * <b>The done criterion, first half.</b> A region's pass composes, and what reaches the world is
	 * a content record <em>and</em> a locatable proxy for it — through the ordinary pipeline, not
	 * through a mint the test called itself.
	 */
	@Test
	void aWorkComposedByAGenerationPassIsProxied() {
		GeneratedRegion region = generate(2);

		assertEquals(2, region.works().size(), "the pass composed nothing, so this test would pass "
				+ "whether or not composition proxied anything");
		assertEquals(2, region.proxies().size());

		assertEquals(2, committer.commit(region).proxiesRecorded());

		for (WrittenContent work : region.works()) {
			List<ArtifactRecord> objects = artifacts.objectsOf(work.id());

			assertEquals(1, objects.size(), work.id().display() + " was composed by a generation pass "
					+ "and is not findable as exactly one object; nothing in this fixture copies");
			assertEquals(Optional.of(work.id()), objects.getFirst().proxies());
			assertTrue(objects.getFirst().item().carried().orElseThrow().carries(work.id()),
					"the proxy holds no item, so there is nothing at the place it is believed to be");
		}
	}

	/**
	 * <b>The done criterion, second half — and the one that fails on the obvious implementation.</b>
	 *
	 * <p>A work that arrives through the live route gets everything §2.7 promises it: a content
	 * record, an author, a year, a site. What it does not get is a proxy, and so asking where it is
	 * has nothing to resolve against and answers silence — not a guess, not the composition site,
	 * not a bare prior.
	 *
	 * <p>The claim filed here is the mutation guard. It is about the work's own id, which is what a
	 * lookup that fell back to the content record would find, and finding it would mean every book
	 * in the world is locatable and the belief layer is bounded by nothing.
	 */
	@Test
	void aWorkThatDidNotComeFromAPassIsNotFindableAndAskingSaysNothing() {
		WrittenContent live = work(500);
		content.register(live);

		beliefs.hear(new Claim<>(new ClaimSubject<>(live.id(), ClaimTypes.LOCATION), IN_A_RUIN,
				1043, SCHOLAR));

		assertTrue(content.isRecorded(live.id()), "the live path did not record the work at all, so "
				+ "the silence below is a missing book rather than an unproxied one");
		assertEquals(List.of(), artifacts.objectsOf(live.id()));
		assertEquals(List.of(), artifacts.whereabouts(live.id(), beliefs));
		assertEquals(0, artifacts.size());
	}

	/** And a proxied work does answer, through the proxy's id rather than its own. */
	@Test
	void askingAfterAProxiedWorkResolvesAsAnArtifactQuestion() {
		GeneratedRegion region = generate(1);
		committer.commit(region);

		WorkId work = region.works().getFirst().id();
		ArtifactId proxy = artifacts.objectsOf(work).getFirst().id();

		assertNotEquals(work.uuid(), proxy.uuid(), "the proxy is the work under another name, so a "
				+ "lookup by either id would answer and the split would be decorative");

		beliefs.hear(new Claim<>(new ClaimSubject<>(proxy, ClaimTypes.LOCATION), IN_A_RUIN, 1043,
				SCHOLAR));

		List<Claim<?>> heard = artifacts.whereabouts(work, beliefs);

		assertEquals(1, heard.size());
		assertEquals(IN_A_RUIN, heard.getFirst().asserted());
	}

	/** Re-running a pass installs what it installed before rather than proxying the world twice. */
	@Test
	void reCommittingARegionProxiesItsWorksOnce() {
		GeneratedRegion region = generate(3);

		assertEquals(3, committer.commit(region).proxiesRecorded());
		assertEquals(0, committer.commit(region).proxiesRecorded());
		assertEquals(3, artifacts.size());
	}

	/**
	 * <b>One work, several objects — and that used to be refused</b> (Artifacts §8.1).
	 *
	 * <p>The refusal was right while the only object a work could have was the manuscript that was
	 * written: a second record naming it meant two ids had been allocated for one book, and a later
	 * ask would have answered from whichever the index happened to hold. Copying is what made it
	 * wrong. A copy is a wholly separate artifact carrying the same text, so a chronicle in three
	 * libraries is three objects with three names in three places, and the question "where is this
	 * book" stops having one answer.
	 *
	 * <p>What still cannot happen is two records under <em>one id</em>, which is the check that
	 * actually caught the double allocation and is asserted by
	 * {@link #reCommittingARegionProxiesItsWorksOnce} from the direction that matters.
	 */
	@Test
	void aWorkIsCarriedByEveryObjectMadeOfIt() {
		WrittenContent work = work(0);
		artifacts.register(WorldgenProxyMint.forWorldgen(work, ArtifactId.of(REGION, 0), SHELVES));

		ShippedTextSets.withShipped(sets -> artifacts.register(CopyMint.forWorldgen(work.id(),
				SiteId.of(REGION, 0), 900, ArtifactId.of(REGION, 1), new ArtifactNames(sets))));

		List<ArtifactRecord> objects = artifacts.objectsOf(work.id());

		assertEquals(2, objects.size(), "the copy is not an object of its own");
		assertEquals(2, objects.stream().map(ArtifactRecord::id).distinct().count(),
			"two objects share an id");
		assertEquals(1, objects.stream().map(ArtifactRecord::proxies).distinct().count(),
			"the two objects do not carry the same text, so one of them is a different book");
	}

	/**
	 * The title travels as a snapshot, not as a lookup. The proxy is a different object from the
	 * text — §2.6's misattribution is exactly the case where what the world calls the famous thing
	 * and what the ledger says about the work diverge — so the name is copied at mint and never read
	 * back through the content ledger.
	 */
	@Test
	void theProxyCarriesTheTitleTheWorkHadWhenItWasMinted() {
		Optional<TitleTuple> title = Optional.of(new TitleTuple(
				Identifier.fromNamespaceAndPath("dwarfcraft", "book_art"), 7, Binding.FALLBACK, 42L));

		ArtifactRecord proxy = WorldgenProxyMint
				.forWorldgen(work(0, title), ArtifactId.of(REGION, 0), SHELVES)
				.record();

		assertEquals(title, proxy.title());
		assertTrue(proxy.isTitled());

		// And an untitled work makes an untitled artifact rather than an invented name (§2.2).
		assertFalse(WorldgenProxyMint.forWorldgen(work(0), ArtifactId.of(REGION, 1), SHELVES)
				.record().isTitled());
	}

	/**
	 * A region whose pass wrote nothing carries no proxies — the belief layer's population is the
	 * literature, and a world with no books has nothing locatable in it.
	 */
	@Test
	void aRegionThatComposedNothingProxiesNothing() {
		GeneratedRegion region = generate(0);

		assertEquals(List.of(), region.proxies());
		assertEquals(0, committer.commit(region).proxiesRecorded());
	}

	/**
	 * A region taken through the real buffer: {@code compositions} works composed by its own scribes
	 * through the {@link com.dwarfcraft.sim.work.Library} seam, then frozen the way a worker hands
	 * one to the commit stage.
	 */
	private GeneratedRegion generate(int compositions) {
		RegionScratch scratch = new RegionScratch(POS, REGION, true);
		RandomSource random = RandomSource.create(WORLD_SEED);

		for (int composed = 0; composed < compositions; composed++) {
			scratch.scope().library().compose(FigureId.of(REGION, composed), 0,
					SiteId.of(REGION, 0), 1000 + composed, random);
		}

		return scratch.freeze();
	}

	private static WrittenContent work(int ordinal) {
		return work(ordinal, Optional.empty());
	}

	private static WrittenContent work(int ordinal, Optional<TitleTuple> title) {
		return new WrittenContent(WorkId.of(REGION, ordinal), title,
				Optional.of(FigureId.of(REGION, ordinal)),
				Identifier.fromNamespaceAndPath("dwarfcraft", "manuscript"), List.of(),
				SiteId.of(REGION, 0), 1043, new Judgement(50));
	}
}
