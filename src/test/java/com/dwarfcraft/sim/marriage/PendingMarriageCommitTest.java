package com.dwarfcraft.sim.marriage;

import com.dwarfcraft.sim.actor.ActorRosterData;
import com.dwarfcraft.sim.birth.ConceptionQueue;
import com.dwarfcraft.sim.birth.ConceptionQueueData;
import com.dwarfcraft.sim.birth.PregnancyQueue;
import com.dwarfcraft.sim.birth.PregnancyQueueData;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.artifact.ArtifactLedger;
import com.dwarfcraft.sim.artifact.ArtifactLedgerData;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.figure.FigureLedgerData;
import com.dwarfcraft.sim.figure.RelationLedger;
import com.dwarfcraft.sim.figure.RelationLedgerData;
import com.dwarfcraft.sim.figure.TombstoneLedgerData;
import com.dwarfcraft.sim.gene.Genome;
import com.dwarfcraft.sim.harness.PooledRegionStorage;
import com.dwarfcraft.sim.history.Chronicle;
import com.dwarfcraft.sim.history.WorldHistory;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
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

import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * C3's write-back half: a match a region's pass made outlives the buffer that made it, the region
 * that held it, and the session (§3.1).
 *
 * <p><b>This is the half that makes the gap survivable.</b> The proposal and the finalisation are
 * two different passes by construction, and between them the region may be evicted and the world
 * closed. A match kept in the scratch buffer, or in the region's own state, would come due after the
 * only copy of it had been dropped — and nothing counts matches, so the marriage would simply never
 * happen and no error would say so. It is world state for the reason a link is (§S6.2).
 */
class PendingMarriageCommitTest {
	private static final long WORLD_SEED = 0x5EEDL;
	private static final RegionPos HOME = new RegionPos(0, 0);
	private static final RegionId REGION = HOME.id(WORLD_SEED);

	private static final Identifier DWARF = Identifier.fromNamespaceAndPath("dwarfcraft", "dwarf");
	private static final Identifier MASON = Identifier.withDefaultNamespace("mason");

	private static final Name NAME = new Name(
			Identifier.fromNamespaceAndPath("dwarfcraft", "dwarvish"),
			Identifier.fromNamespaceAndPath("dwarfcraft", "person"),
			List.of(new Name.Part(Identifier.fromNamespaceAndPath("dwarfcraft", "iron"),
					Identifier.fromNamespaceAndPath("dwarfcraft", "noun"))));

	private static final int VILLAGERS = 20;

	private final PopulationPoolData pools = new PopulationPoolData();
	private final FigureLedger figures = new FigureLedger(new FigureLedgerData(),
			new TombstoneLedgerData(), new PooledRegionStorage(pools));
	private final ContentLedgerData works = new ContentLedgerData();
	private final ContentLedger content = new ContentLedger(works);
	private final MarriageQueueData queueData = new MarriageQueueData();
	private final MarriageQueue queue = new MarriageQueue(queueData);

	private final RegionCommitter committer = new RegionCommitter(figures,
			Chronicle.inMemory(WorldHistory.EMPTY), content,
			new CopyLedger(content, new CopyLedgerData()),
			new ArtifactLedger(new ArtifactLedgerData()),
			new RelationLedger(new RelationLedgerData()), queue,
			new ConceptionQueue(new ConceptionQueueData()),
			new PregnancyQueue(new PregnancyQueueData()), new ActorRosterData(), pools, NotabilityFilter.everyone(),
			RegionOwners.nobody());

	/**
	 * <b>The done criterion for persistence.</b> A match scheduled into a region's scope is in the
	 * world's queue after the commit, and the buffer is closed behind it.
	 */
	@Test
	void matchesMadeByAPassSurviveTheFreezeAndTheCommit() {
		RegionScratch scratch = new RegionScratch(HOME, REGION, true);
		SiteId site = scratch.nextSiteId();
		scratch.addSite(new SiteDraft(site, DWARF, VILLAGERS));

		FigureId one = scratch.nextFigureId();
		FigureId other = scratch.nextFigureId();
		scratch.addFigure(site, draft(one));
		scratch.addFigure(site, draft(other));

		scratch.scope().betrothals()
				.schedule(PendingMarriage.inTheComingYear(one, other, 140));

		GeneratedRegion founded = scratch.freeze();

		assertEquals(1, founded.betrothals().size(), "the freeze carries it out of the buffer");
		assertThrows(IllegalStateException.class,
				() -> scratch.scope().betrothals()
						.schedule(PendingMarriage.inTheComingYear(one, other, 150)),
				"and closes the buffer behind it");

		CommitReport report = committer.commit(founded);

		assertEquals(1, report.matchesScheduled());
		assertEquals(0, report.matchesAlreadyScheduled());
		assertEquals(1, queue.size());
		assertEquals(141, queue.all().getFirst().dueIn());
	}

	/**
	 * <b>And it survives the save, which is what "survives eviction" finally rests on.</b> The region
	 * is dropped and re-derived from its seed; the queue is not, so a match made in the last year of
	 * a founding has to come back off disk to be honoured in the first year of play.
	 */
	@Test
	void scheduledMatchesSurviveASaveAndReload() {
		committer.commit(regionWith(
				PendingMarriage.inTheComingYear(figure(0), figure(1), 300),
				PendingMarriage.inTheComingYear(figure(2), figure(3), 300)));

		Tag encoded = MarriageQueueData.CODEC.encodeStart(NbtOps.INSTANCE, queueData).getOrThrow();
		MarriageQueue reloaded = new MarriageQueue(
				MarriageQueueData.CODEC.parse(NbtOps.INSTANCE, encoded).getOrThrow());

		assertEquals(2, reloaded.size());

		for (PendingMarriage match : reloaded.all()) {
			assertEquals(300, match.proposedIn());
			assertEquals(301, match.dueIn());
		}

		assertTrue(reloaded.all().stream().anyMatch(match -> match.involves(figure(0))
				&& match.involves(figure(1))),
			"a pair came back off disk as somebody else");
	}

	/**
	 * <b>A region committed twice schedules its matches once, and says so (§S4.5).</b> Ids are
	 * derived, so a regenerated region proposes the identical pairs; queueing them again would marry
	 * the same two people twice off the back of a retry.
	 */
	@Test
	void reCommittingARegionSchedulesItsMatchesOnce() {
		GeneratedRegion region = regionWith(
				PendingMarriage.inTheComingYear(figure(0), figure(1), 300));

		assertEquals(1, committer.commit(region).matchesScheduled());

		CommitReport again = committer.commit(region);

		assertEquals(0, again.matchesScheduled());
		assertEquals(1, again.matchesAlreadyScheduled());
		assertEquals(1, queue.size());
	}

	/**
	 * The pair is what identifies a match, whichever end proposed it. Two sites drawing the same two
	 * people in one year is an ordinary outcome of two independent draws, and it is one promise.
	 */
	@Test
	void thePairIsTheKeyWhicheverWayRoundItWasDrawn() {
		queue.schedule(PendingMarriage.inTheComingYear(figure(0), figure(1), 300));
		queue.schedule(PendingMarriage.inTheComingYear(figure(1), figure(0), 300));

		assertEquals(1, queue.size());
	}

	/**
	 * A match due in the year it was made has no gap to go wrong in, and the gap is the design
	 * (§3.1). Refused at construction rather than drained on arrival.
	 */
	@Test
	void aMatchDueNoLaterThanThePassThatMadeItIsRefused() {
		assertThrows(IllegalArgumentException.class,
				() -> new PendingMarriage(figure(0), figure(1), 300, 300));
		assertThrows(IllegalArgumentException.class,
				() -> new PendingMarriage(figure(0), figure(1), 300, 299));
	}

	/** And a scheduler that drew one person out of both pools is a defect, not a match. */
	@Test
	void aFigureMatchedWithThemselvesIsACallerBug() {
		assertThrows(IllegalArgumentException.class,
				() -> PendingMarriage.inTheComingYear(figure(0), figure(0), 300));
	}

	private GeneratedRegion regionWith(PendingMarriage... matches) {
		SiteId site = SiteId.of(REGION, 0);

		return new GeneratedRegion(HOME, REGION, true, OptionalInt.of(300),
				List.of(new SiteDraft(site, DWARF, VILLAGERS)),
				List.of(), List.of(), List.of(), List.of(), List.of(), List.of(matches), List.of());
	}

	private static FigureDraft draft(FigureId id) {
		return FigureDraft.living(id, NAME, DWARF, 100, MASON, Optional.empty(),
				Genome.EMPTY);
	}

	private static FigureId figure(int ordinal) {
		return FigureId.of(REGION, ordinal);
	}
}
