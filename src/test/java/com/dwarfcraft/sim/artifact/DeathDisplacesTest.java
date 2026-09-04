package com.dwarfcraft.sim.artifact;

import com.dwarfcraft.sim.actor.ActorRosterData;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.birth.ConceptionQueue;
import com.dwarfcraft.sim.birth.ConceptionQueueData;
import com.dwarfcraft.sim.birth.PregnancyQueue;
import com.dwarfcraft.sim.birth.PregnancyQueueData;
import com.dwarfcraft.sim.figure.Counters;
import com.dwarfcraft.sim.figure.DeathCauses;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.figure.FigureLedgerData;
import com.dwarfcraft.sim.figure.RelationLedger;
import com.dwarfcraft.sim.figure.RelationLedgerData;
import com.dwarfcraft.sim.figure.ShippedCounters;
import com.dwarfcraft.sim.figure.TombstoneLedgerData;
import com.dwarfcraft.sim.gene.Genome;
import com.dwarfcraft.sim.harness.PooledRegionStorage;
import com.dwarfcraft.sim.history.Chronicle;
import com.dwarfcraft.sim.history.WorldHistory;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.id.WorkId;
import com.dwarfcraft.sim.marriage.MarriageQueue;
import com.dwarfcraft.sim.marriage.MarriageQueueData;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.population.PopulationPoolData;
import com.dwarfcraft.sim.region.GeneratedRegion;
import com.dwarfcraft.sim.region.NotabilityFilter;
import com.dwarfcraft.sim.region.RegionCommitter;
import com.dwarfcraft.sim.region.RegionOwners;
import com.dwarfcraft.sim.region.RegionCommitter.CommitReport;
import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.region.RegionScratch;
import com.dwarfcraft.sim.region.SiteDraft;
import com.dwarfcraft.sim.work.ContentLedger;
import com.dwarfcraft.sim.work.ContentLedgerData;
import com.dwarfcraft.sim.work.CopyLedger;
import com.dwarfcraft.sim.work.CopyLedgerData;
import com.dwarfcraft.sim.work.WrittenContent;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

/**
 * <b>Death is a displacement mechanism, and it is the only one there is (§2.4).</b>
 *
 * <p>A scholar leaves a village with nowhere to shelve his own manuscript, keeps it, and does not
 * come back. No theft system, no looting, no war — a figure who died is what puts a book somewhere
 * other than where it was written, and it is what turns the shelf model into a world worth
 * searching.
 *
 * <p>What is asserted here is the whole of the layer: the slot follows the holder to wherever they
 * ended up, the move is dated and stamped after the fact rather than before it, and a region
 * installed twice moves its books once. The population-scale half — that a founding does not come
 * out a world of lost books — is asserted where a founding actually runs,
 * {@code RegionContentTest.everythingARegionGeneratedCanBeInstalled}.
 */
class DeathDisplacesTest {
	private static final long WORLD_SEED = 0x1234_5678_9ABC_DEF0L;

	private static final RegionPos POS = new RegionPos(0, 0);
	private static final RegionId REGION = POS.id(WORLD_SEED);

	/** The village that wrote it. It has nothing else on a shelf, which is why nothing shelves it. */
	private static final SiteId HAMLET = SiteId.of(REGION, 0);

	/** A place with a literature: it already held a book, so it has somewhere to keep the next. */
	private static final SiteId ABBEY = SiteId.of(REGION, 1);

	private static final FigureId SCHOLAR = FigureId.of(REGION, 0);

	/** Whoever wrote the abbey's first book, a year before the scholar ever wrote there. */
	private static final FigureId ELDER = FigureId.of(REGION, 1);

	private static final Identifier DWARF = Identifier.fromNamespaceAndPath("dwarfcraft", "dwarf");
	private static final Identifier SCRIBE = Identifier.withDefaultNamespace("librarian");

	private static final int BORN = 980;
	private static final int WROTE = 1000;
	private static final int DIED = 1043;

	/** The registry the notability cut reads (§S8.1). */
	private static final Counters DECLARED = ShippedCounters.load();

	private final PopulationPoolData pools = new PopulationPoolData();
	private final FigureLedger figures = new FigureLedger(new FigureLedgerData(),
			new TombstoneLedgerData(), new PooledRegionStorage(pools));

	private final ContentLedger content = new ContentLedger(new ContentLedgerData());
	private final ArtifactLedgerData records = new ArtifactLedgerData();
	private final ArtifactLedger artifacts = new ArtifactLedger(records);

	private final RegionCommitter committer = new RegionCommitter(figures,
			Chronicle.inMemory(WorldHistory.EMPTY), content,
			new CopyLedger(content, new CopyLedgerData()), artifacts,
			new RelationLedger(new RelationLedgerData()), new MarriageQueue(new MarriageQueueData()),
			new ConceptionQueue(new ConceptionQueueData()),
			new PregnancyQueue(new PregnancyQueueData()), new ActorRosterData(), pools,
			NotabilityFilter.declaredBy(() -> DECLARED), RegionOwners.nobody());

	/**
	 * <b>The done criterion.</b> One named figure, one work he was still carrying, and a death: the
	 * book is at the place he died afterwards, and the world holds a dated row saying it got there.
	 *
	 * <p>Through the real pass and the real commit stage, not through a mint the test called: what is
	 * being asked is whether a founding produces works whose location differs from the site that
	 * composed them, and a fixture moved by hand would answer a different question.
	 */
	@Test
	void aCarriedWorkFollowsItsHolderToWhereTheyDied() {
		GeneratedRegion region = generate(Optional.of(HAMLET), true);
		ArtifactRecord minted = region.proxies().getFirst().record();

		// The premise, asserted rather than assumed: the mint left this book in his hands, so there
		// is something for a death to move. If a shelf ever takes it, this test stops being about
		// displacement and says so here rather than passing on a book that never went anywhere.
		assertEquals(Whereabouts.carriedBy(SCHOLAR), minted.where(),
				"the village shelved the manuscript, so nobody carried it anywhere to die with it");

		// Scattered: a man who died carrying it did not put it away (Artifacts §5.2).
		assertEquals(List.of(new Displacement(minted.id(), Whereabouts.carriedBy(SCHOLAR),
						Whereabouts.scattered(HAMLET), DIED)),
				region.displacements());

		CommitReport report = committer.commit(region);

		assertEquals(1, report.proxiesRecorded());
		assertEquals(1, report.worksDisplaced());

		ArtifactRecord installed = artifacts.resolve(minted.id()).orElseThrow();

		assertEquals(Whereabouts.scattered(HAMLET), installed.where(),
				"the book is still in the hands of a man who has been dead for years");

		// And the place it ended up lays it out, which is the point of moving it at all (§2.4).
		assertEquals(List.of(installed), artifacts.originalsAt(HAMLET));
	}

	/**
	 * <b>The event is stamped after the rewrite, so it says where the work ended up.</b> A row
	 * written before the slot moved would be recording an intention — and the difference is invisible
	 * on the happy path, which is why it is asserted against the ledger's own history rather than
	 * against what the pass handed over.
	 */
	@Test
	void theMoveIsRecordedWithTheYearItHappenedAndWhereItEndedUp() {
		GeneratedRegion region = generate(Optional.of(HAMLET), true);
		committer.commit(region);

		ArtifactRecord book = only(artifacts.objectsOf(work()));
		List<Displacement> history = artifacts.historyOf(book.id());

		assertEquals(1, history.size(), "one death moved the book once");

		Displacement move = history.getFirst();

		assertEquals(book.where(), move.to(), "the row says the book went somewhere it is not");
		assertEquals(Whereabouts.carriedBy(SCHOLAR), move.from());
		assertEquals(DIED, move.year(), "the move is dated to a year other than the one he died in");

		// And provenance is this and nothing else: the work still says where it was written, and the
		// object carries no field that says where it came from (§2.4).
		assertEquals(HAMLET, content.resolve(work()).orElseThrow().composedAt());
	}

	/**
	 * <b>A death at no site writes lost.</b> Nowhere is an ordinary state and a permanent one, not a
	 * failure: somebody who lived at no settlement leaves what they carried in no place the world can
	 * name.
	 *
	 * <p>Nobody production can currently hand a book to is homeless — beasts live nowhere and beasts
	 * do not write — so this is the branch that exists rather than the branch that runs, in the same
	 * way {@code WhereaboutsTest.anAnonymousWorkWithNowhereToGoStartsLost} is. The alternative is
	 * inventing a site for a man who lived at none.
	 */
	@Test
	void aHolderWhoLivedNowhereLeavesTheWorkLost() {
		GeneratedRegion region = generate(Optional.empty(), true);
		ArtifactRecord minted = region.proxies().getFirst().record();

		assertEquals(List.of(new Displacement(minted.id(), Whereabouts.carriedBy(SCHOLAR),
						Whereabouts.nowhere(), DIED)),
				region.displacements());

		committer.commit(region);

		assertEquals(Whereabouts.nowhere(), artifacts.resolve(minted.id()).orElseThrow().where());
		assertTrue(artifacts.originalsAt(HAMLET).isEmpty(),
				"a lost book was laid out at the place its author never lived");
	}

	/** A holder who is still alive has not put the book anywhere. Most of a pass, most years. */
	@Test
	void aWorkOnSomebodyLivingHasNotMoved() {
		GeneratedRegion region = generate(Optional.of(HAMLET), false);

		assertEquals(Whereabouts.carriedBy(SCHOLAR), region.proxies().getFirst().record().where());
		assertEquals(List.of(), region.displacements());

		committer.commit(region);

		assertEquals(0, committer.commit(region).worksDisplaced());
		assertEquals(0, records.displacementCount());
	}

	/**
	 * <b>A shelved work is not in anybody's hands, so its author's death does nothing to it.</b> He
	 * left those books behind before he ever set out, and they are where he left them — the slot is
	 * what decides, not who wrote the thing.
	 *
	 * <p>One man, two places, three works: the abbey already had a book on a shelf before he got
	 * there, so it shelves both of his, and his own village has nothing to put a book in and hands
	 * him the one he wrote there. His death moves that one and leaves the abbey's alone, which is the
	 * difference between a slot and an authorship record being read as a location.
	 *
	 * <p><b>The abbey's own first manuscript is what gives it a literature</b>, and it is somebody
	 * else's and predates him. It has to be: the shelf is asked as of the year a work was written
	 * (§2.4), so a place that had never held a book cannot shelve the first one it produces, and an
	 * abbey whose whole history was this man's two works would hand him the earlier of them.
	 */
	@Test
	void aWorkAlreadyOnAShelfStaysThereWhenItsAuthorDies() {
		RegionScratch scratch = new RegionScratch(POS, REGION, true);
		RandomSource random = RandomSource.create(WORLD_SEED);

		scratch.addSite(hamlet());
		scratch.addSite(new SiteDraft(ABBEY, DWARF, 4));
		scratch.addFigure(HAMLET, living(Optional.of(HAMLET)));

		scratch.scope().library().compose(ELDER, 0, ABBEY, WROTE - 1, random);
		scratch.scope().library().compose(SCHOLAR, 0, HAMLET, WROTE, random);
		scratch.scope().library().compose(SCHOLAR, 1, ABBEY, WROTE + 1, random);
		scratch.scope().library().compose(SCHOLAR, 2, ABBEY, WROTE + 2, random);
		scratch.scope().book().recordDeath(SCHOLAR, DIED, DeathCauses.OLD_AGE);

		GeneratedRegion region = scratch.freeze();
		List<Whereabouts> minted = region.proxies().stream().map(proxy -> proxy.record().where())
				.toList();

		assertEquals(List.of(Whereabouts.carriedBy(ELDER), Whereabouts.carriedBy(SCHOLAR),
						Whereabouts.kept(ABBEY), Whereabouts.kept(ABBEY)), minted,
				"the two mint paths are the premise of this test and one of them did not happen");

		// One of the four moved: the one that was on the man who died. The elder is alive and is
		// still carrying his, which is why a shelf is not the same question as a hand.
		assertEquals(1, region.displacements().size());
		assertEquals(region.proxies().get(1).record().id(),
				region.displacements().getFirst().artifact());

		committer.commit(region);

		assertEquals(2, artifacts.originalsAt(ABBEY).size(),
				"a book its author left at the abbey followed him home to a grave");
		assertEquals(1, artifacts.originalsAt(HAMLET).size());
	}

	/**
	 * <b>A region committed twice moves its books once.</b> Ids are derived, so the second install
	 * hands over the same rows — and finds each object already where the row would put it, which is
	 * the ledger's no-op rather than a second entry in the object's history.
	 */
	@Test
	void reCommittingARegionDisplacesItsWorksOnce() {
		GeneratedRegion region = generate(Optional.of(HAMLET), true);

		assertEquals(1, committer.commit(region).worksDisplaced());

		CommitReport again = committer.commit(region);

		assertEquals(0, again.worksDisplaced());
		assertEquals(1, again.worksAlreadyDisplaced());
		assertEquals(1, records.displacementCount(), "the second install logged the same move again");
	}

	/**
	 * An object that is neither where the move says it was nor where the move would put it has been
	 * moved by something else in between. Refused rather than applied on top: nothing here can know
	 * which of the two happened later, and the quiet version silently overwrites whatever the other
	 * writer did.
	 */
	@Test
	void aMoveOntoAnObjectSomethingElseHasSinceMovedIsRefused() {
		GeneratedRegion region = generate(Optional.of(HAMLET), true);
		committer.commit(region);

		ArtifactRecord book = only(artifacts.objectsOf(work()));
		Displacement stale = new Displacement(book.id(), Whereabouts.carriedBy(SCHOLAR),
				Whereabouts.kept(SiteId.of(REGION, 9)), DIED);

		assertThrows(IllegalStateException.class, () -> artifacts.displace(stale));

		// And a move naming nothing the world holds is refused for a plainer reason.
		assertThrows(IllegalArgumentException.class, () -> artifacts.displace(new Displacement(
				com.dwarfcraft.sim.id.ArtifactId.of(REGION, 99), Whereabouts.kept(HAMLET),
				Whereabouts.nowhere(), DIED)));
	}

	/** A row saying an object stayed put is not a move, and the log is what fame and rarity fold. */
	@Test
	void aDisplacementHasToMoveSomething() {
		assertThrows(IllegalArgumentException.class,
				() -> new Displacement(com.dwarfcraft.sim.id.ArtifactId.of(REGION, 0),
						Whereabouts.kept(HAMLET), Whereabouts.kept(HAMLET), DIED));
	}

	/**
	 * One scholar at a village with nothing on its shelves, one work, and a death if {@code dies}.
	 * The pass, not a fixture: the mint, the library and the buffer are the shipped ones.
	 */
	private GeneratedRegion generate(Optional<SiteId> home, boolean dies) {
		RegionScratch scratch = new RegionScratch(POS, REGION, true);
		RandomSource random = RandomSource.create(WORLD_SEED);

		scratch.addSite(hamlet());
		scratch.addFigure(HAMLET, living(home));

		Optional<WrittenContent> composed =
				scratch.scope().library().compose(SCHOLAR, 0, HAMLET, WROTE, random);

		assertFalse(composed.isEmpty(), "the pass wrote nothing, so there is no book to displace");

		if (dies) {
			scratch.scope().book().recordDeath(SCHOLAR, DIED, DeathCauses.OLD_AGE);
		}

		return scratch.freeze();
	}

	/** The village, with room for the one person these cases put in it. */
	private static SiteDraft hamlet() {
		return new SiteDraft(HAMLET, DWARF, 4);
	}

	private static FigureDraft living(Optional<SiteId> home) {
		return FigureDraft.living(SCHOLAR, name(), DWARF, BORN, SCRIBE, home, Genome.EMPTY);
	}

	private static Name name() {
		return new Name(Identifier.fromNamespaceAndPath("dwarfcraft", "dwarvish"),
				Identifier.fromNamespaceAndPath("dwarfcraft", "person"),
				List.of(new Name.Part(Identifier.fromNamespaceAndPath("dwarfcraft", "concept_1"),
						Identifier.fromNamespaceAndPath("dwarfcraft", "noun"))));
	}

	/** The one work every case here composes, by its derived id. */
	private static WorkId work() {
		return WorkId.of(REGION, 0);
	}

	/**
	 * The single object carrying that work. Asserted rather than taken off the front: a work may be
	 * carried by several objects since copying makes them (Artifacts §8.1), and nothing in this
	 * fixture copies — so a second one would mean these cases are moving a book chosen by index.
	 */
	private static ArtifactRecord only(List<ArtifactRecord> objects) {
		assertEquals(1, objects.size(),
			"expected one object carrying the work, found " + objects.size());

		return objects.getFirst();
	}
}
