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
import com.dwarfcraft.sim.history.Chronicle;
import com.dwarfcraft.sim.history.WorldHistory;
import com.dwarfcraft.sim.marriage.MarriageQueue;
import com.dwarfcraft.sim.marriage.MarriageQueueData;
import com.dwarfcraft.sim.artifact.ArtifactLedgerData;
import com.dwarfcraft.sim.figure.Counters;
import com.dwarfcraft.sim.figure.DeathCauses;
import com.dwarfcraft.sim.figure.DeedCounts;
import com.dwarfcraft.sim.figure.Deeds;
import com.dwarfcraft.sim.figure.ShippedCounters;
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
import com.dwarfcraft.sim.region.GeneratedRegion.PendingFigure;
import com.dwarfcraft.sim.region.RegionCommitter.CommitReport;
import com.dwarfcraft.sim.figure.RelationBook;
import com.dwarfcraft.sim.figure.RelationLedger;
import com.dwarfcraft.sim.figure.RelationLedgerData;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;

/**
 * §S7.4: the pass simulates everyone and the commit step records the few who left a trace, with
 * ancestry closed upward first (§S7.5) and the dropped left where they were — in the statistical
 * pool, not deleted (§S7.6).
 */
class NotabilityFilterTest {
	private static final long WORLD_SEED = 0x1234_5678_9ABC_DEF0L;

	private static final RegionPos HOME = new RegionPos(0, 0);
	private static final RegionId REGION = HOME.id(WORLD_SEED);
	private static final SiteId SITE = SiteId.of(REGION, 0);

	private static final Identifier DWARF = id("dwarf");
	private static final Identifier MASON = id("mason");
	private static final Identifier SWEPT_FLOOR = id("swept_floor");

	/** The registry the filter reads. Loaded once: {@code leftATrace} asks per figure. */
	private static final Counters DECLARED = ShippedCounters.load();

	private static final Name NAME = new Name(id("dwarvish"), id("person"),
			List.of(new Name.Part(id("iron"), id("noun"))));

	private static final int VILLAGERS = 200;

	private final NotabilityFilter filter = NotabilityFilter.declaredBy(() -> DECLARED);

	/** Descent lives in the links and only there (§5.2), so the closure is given the pass's web. */
	private final RelationBook descent = new RelationBook();

	private final PopulationPoolData pools = new PopulationPoolData();
	private final FigureLedger ledger = new FigureLedger(new FigureLedgerData(),
			new TombstoneLedgerData(), new PooledRegionStorage(pools));
	private final ContentLedger content = new ContentLedger(new ContentLedgerData());
	private final RegionCommitter committer = new RegionCommitter(ledger,
			Chronicle.inMemory(WorldHistory.EMPTY), content,
			new CopyLedger(content, new CopyLedgerData()),
			new ArtifactLedger(new ArtifactLedgerData()), new RelationLedger(new RelationLedgerData()),
			new MarriageQueue(new MarriageQueueData()),
			new ConceptionQueue(new ConceptionQueueData()),
			new PregnancyQueue(new PregnancyQueueData()), new ActorRosterData(), pools, filter, RegionOwners.nobody());

	@Test
	void someoneStillAliveIsAlwaysKept() {
		assertTrue(filter.leftATrace(living(0)));
	}

	@Test
	void someoneWhoDiedLeavingNothingIsDropped() {
		assertTrue(!filter.leftATrace(dead(0, DeedCounts.EMPTY)));
		assertTrue(!filter.leftATrace(dead(1, DeedCounts.of(SWEPT_FLOOR, 4000))),
			"a lifetime of unremarkable work is still unremarkable");
	}

	@Test
	void someoneWhoDiedHavingDoneSomethingTheWorldPointsAtIsKept() {
		for (Identifier trace : DECLARED.ids()) {
			assertTrue(filter.leftATrace(dead(1, DeedCounts.of(trace, 1))), trace + " qualifies nobody");
		}
	}

	/**
	 * The regression F2 exists for: writing a book is a trace.
	 *
	 * <p>The filter used to name {@code authored_work}, which no system has ever written — the
	 * composition stage tallies {@link Deeds#COMPOSED_WORK}. A dead author was therefore dropped by
	 * the cut that decides who a world remembers, in a mod whose premise is recorded history. Named
	 * explicitly rather than left to the loop above, because the loop would keep passing if the
	 * registry stopped declaring it.
	 */
	@Test
	void theAuthorOfABookIsRemembered() {
		assertTrue(filter.leftATrace(dead(0, DeedCounts.of(Deeds.COMPOSED_WORK, 1))));
	}

	/** A trace the filter reads is a counter something writes, which is what makes it non-empty. */
	@Test
	void everyTraceIsADeclaredCounter() {
		assertEquals(Set.copyOf(DECLARED.ids()), filter.traces());
		assertTrue(!filter.traces().isEmpty());
	}

	/** Open item 3 is tuning: which deeds qualify is data, and swapping the list swaps the outcome. */
	@Test
	void whichDeedsCountIsTheTuningSurface() {
		FigureDraft sweeper = dead(0, DeedCounts.of(SWEPT_FLOOR, 1));

		assertTrue(!filter.leftATrace(sweeper));
		assertTrue(NotabilityFilter.tracingDeeds(Set.of(SWEPT_FLOOR)).leftATrace(sweeper));
	}

	/** §S7.5: a survivor's ancestry is kept transitively, however unremarkable it is. */
	@Test
	void ancestryClosesUpwardFromTheSurvivors() {
		PendingFigure grandmother = pending(dead(0, DeedCounts.EMPTY));
		PendingFigure grandfather = pending(dead(1, DeedCounts.EMPTY));
		PendingFigure mother = pending(descendantOf(dead(2, DeedCounts.EMPTY), grandmother, grandfather));
		PendingFigure father = pending(dead(3, DeedCounts.EMPTY));
		PendingFigure stranger = pending(dead(4, DeedCounts.EMPTY));
		PendingFigure survivor = pending(descendantOf(living(5), mother, father));

		List<PendingFigure> kept = filter.select(
			List.of(grandmother, grandfather, mother, father, stranger, survivor), descent.all());

		assertEquals(List.of(grandmother, grandfather, mother, father, survivor), kept,
			"a living villager may have a shallow ancestry but never a broken one");
	}

	@Test
	void ancestryOfSomeoneDroppedIsNotKeptOnTheirAccount() {
		PendingFigure ancestor = pending(dead(0, DeedCounts.EMPTY));
		PendingFigure nobody = pending(descendantOf(dead(1, DeedCounts.EMPTY), ancestor,
			pending(dead(2, DeedCounts.EMPTY))));

		assertEquals(List.of(), filter.select(List.of(ancestor, nobody), descent.all()));
	}

	@Test
	void aParentGeneratedByAnotherRegionIsSimplyNotThisRegionsToKeep() {
		FigureId elsewhere = FigureId.of(new RegionPos(9, 9).id(WORLD_SEED), 0);
		FigureDraft orphan = new FigureDraft(FigureId.of(REGION, 0), NAME, DWARF, 100,
			OptionalInt.empty(), Optional.empty(), MASON, Optional.of(SITE), Optional.empty(),
			DeedCounts.EMPTY, Genome.EMPTY);

		// The in-batch parent comes back, the out-of-batch one resolves to an absence (§S2.3); the
		// closure neither reaches for it nor fails on it.
		PendingFigure inBatch = pending(dead(1, DeedCounts.EMPTY));
		Descent.record(descent, orphan.id(), elsewhere, inBatch.draft().id(), orphan.birthYear());

		assertEquals(List.of(inBatch, pending(orphan)),
			filter.select(List.of(inBatch, pending(orphan)), descent.all()));
	}

	@Test
	void selectionPreservesInputOrderAndIsRepeatable() {
		List<PendingFigure> batch = new ArrayList<>();

		for (int i = 0; i < 50; i++) {
			batch.add(pending(i % 3 == 0 ? living(i) : dead(i, DeedCounts.EMPTY)));
		}

		List<PendingFigure> once = filter.select(batch, descent.all());

		assertEquals(17, once.size());
		assertEquals(once, filter.select(batch, descent.all()));
		assertEquals(once, new ArrayList<>(batch).stream().filter(once::contains).toList());
	}

	@Test
	void anEmptyBatchSelectsNothing() {
		assertEquals(List.of(), filter.select(List.of(), List.of()));
	}

	/**
	 * The done criterion, through the real commit step: a region whose pass produced two hundred
	 * lives commits the handful that left a trace, and the rest stay exactly where they were.
	 */
	@Test
	void aCaughtUpRegionCommitsOnlyTheNotableAndTheDroppedStayStatistical() {
		List<PendingFigure> generated = new ArrayList<>();

		for (int i = 0; i < 100; i++) {
			generated.add(pending(dead(i, DeedCounts.EMPTY)));
		}

		generated.add(pending(dead(100, DeedCounts.of(Deeds.COMPOSED_WORK, 1))));
		generated.add(pending(living(101)));

		CommitReport report = committer.commit(new GeneratedRegion(HOME, REGION, true,
			OptionalInt.of(300),
			List.of(new SiteDraft(SITE, DWARF, VILLAGERS)), generated));

		assertEquals(2, report.figuresMinted());
		assertEquals(100, report.figuresDropped());
		assertEquals(2, ledger.size());

		// §S7.6: the ninety-eight nobody recorded are still people. Only the two minted left the
		// headcount (§S3.4), so the pool is short by exactly the figures that exist.
		assertEquals(VILLAGERS - 2, pools.population(SITE));
	}

	@Test
	void reCommittingTheSameRegionDropsTheSamePeople() {
		GeneratedRegion region = new GeneratedRegion(HOME, REGION, true, OptionalInt.of(300),
			List.of(new SiteDraft(SITE, DWARF, VILLAGERS)),
			List.of(pending(living(0)), pending(dead(1, DeedCounts.EMPTY))));

		committer.commit(region);
		CommitReport again = committer.commit(region);

		assertEquals(0, again.figuresMinted());
		assertEquals(1, again.figuresAlreadyRecorded());
		assertEquals(1, again.figuresDropped(), "the filter must not depend on what is already there");
		assertEquals(1, ledger.size());
		assertEquals(VILLAGERS - 1, pools.population(SITE));
	}

	private static FigureDraft living(int ordinal) {
		return FigureDraft.living(FigureId.of(REGION, ordinal), NAME, DWARF, 100, MASON,
			Optional.of(SITE), Genome.EMPTY);
	}

	private static FigureDraft dead(int ordinal, DeedCounts deeds) {
		return new FigureDraft(FigureId.of(REGION, ordinal), NAME, DWARF, 100, OptionalInt.of(160),
			Optional.of(DeathCauses.OLD_AGE), MASON, Optional.of(SITE), Optional.empty(), deeds,
			Genome.EMPTY);
	}

	/**
	 * The draft unchanged, plus the two links that are the whole record of its descent (§5.2). The
	 * closure reads the links, so this writes nothing onto the person.
	 */
	private FigureDraft descendantOf(FigureDraft draft, PendingFigure mother, PendingFigure father) {
		Descent.record(descent, draft.id(), mother.draft().id(), father.draft().id(),
			draft.birthYear());
		return draft;
	}

	private static PendingFigure pending(FigureDraft draft) {
		return new PendingFigure(SITE, draft);
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}
}
