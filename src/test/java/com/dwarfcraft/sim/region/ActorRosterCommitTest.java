package com.dwarfcraft.sim.region;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.actor.ActorCategories;
import com.dwarfcraft.sim.actor.ActorListProducer;
import com.dwarfcraft.sim.actor.ActorRosterData;
import com.dwarfcraft.sim.actor.ActorStanding;
import com.dwarfcraft.sim.artifact.ArtifactLedger;
import com.dwarfcraft.sim.artifact.ArtifactLedgerData;
import com.dwarfcraft.sim.birth.ConceptionQueue;
import com.dwarfcraft.sim.birth.ConceptionQueueData;
import com.dwarfcraft.sim.birth.PregnancyQueue;
import com.dwarfcraft.sim.birth.PregnancyQueueData;
import com.dwarfcraft.sim.figure.Counters;
import com.dwarfcraft.sim.figure.Deeds;
import com.dwarfcraft.sim.figure.RelationLedger;
import com.dwarfcraft.sim.figure.RelationLedgerData;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.figure.FigureLedgerData;
import com.dwarfcraft.sim.figure.ShippedCounters;
import com.dwarfcraft.sim.figure.TombstoneLedgerData;
import com.dwarfcraft.sim.gene.Genome;
import com.dwarfcraft.sim.harness.PooledRegionStorage;
import com.dwarfcraft.sim.history.Chronicle;
import com.dwarfcraft.sim.history.WorldHistory;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.marriage.MarriageQueue;
import com.dwarfcraft.sim.marriage.MarriageQueueData;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.population.PopulationPoolData;
import com.dwarfcraft.sim.region.RegionCommitter.CommitReport;
import com.dwarfcraft.sim.work.ContentLedger;
import com.dwarfcraft.sim.work.ContentLedgerData;
import com.dwarfcraft.sim.work.CopyLedger;
import com.dwarfcraft.sim.work.CopyLedgerData;
import com.dwarfcraft.sim.worklist.WorkListConsumer;
import com.dwarfcraft.sim.worklist.WorkListKey;
import com.dwarfcraft.sim.worklist.WorkListKeys;
import com.dwarfcraft.sim.worklist.WorkListRegistry;
import com.dwarfcraft.sim.worklist.WorkListScope;
import com.dwarfcraft.sim.worklist.WorkListSnapshot;

import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * T0.3's write-back half: a promotion a region's pass made outlives the buffer that made it.
 *
 * <p>Before this, {@link RegionScratch#freeze} drained nine of {@link RegionScope}'s accumulators
 * and left the tenth — the actor roster — behind, so every beast and every hero the founding pass
 * promoted was installed as an ordinary person and nothing anywhere said otherwise. §A3 stores a
 * category precisely because it is not recomputable from a figure's other fields, which is what
 * made the loss unrecoverable rather than merely expensive.
 *
 * <p><b>This class replaces an assertion that nothing wrote the roster at all.</b> That one was
 * green in exactly the world it was meant to rule out, because an absence is what a working drain
 * and a missing drain look like from the same distance. Every test here asserts a standing
 * <em>survives</em> something — the freeze, the commit, the region being dropped, the save — and
 * none of them can pass in a world where the promotion was never written down.
 */
class ActorRosterCommitTest {
	/** The registry the notability cut reads (§S8.1). Loaded once: it asks per figure. */
	private static final Counters DECLARED = ShippedCounters.load();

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
	private static final int PROMOTED_IN = 141;
	private static final int LATER = 300;

	private final PopulationPoolData pools = new PopulationPoolData();
	private final FigureLedger figures = new FigureLedger(new FigureLedgerData(),
			new TombstoneLedgerData(), new PooledRegionStorage(pools));
	private final ContentLedgerData works = new ContentLedgerData();
	private final ContentLedger content = new ContentLedger(works);
	private final ActorRosterData actors = new ActorRosterData();

	private final RegionCommitter committer = committerKeeping(NotabilityFilter.everyone());

	/**
	 * <b>A promotion written into a region's scope is in the world's store after the commit, and the
	 * buffer is closed behind it.</b> The buffer is the whole of a region's working state and it is
	 * dropped the moment the region is evicted; a standing that lived only there would mean the
	 * world's monsters lasted exactly as long as the worker that made them.
	 */
	@Test
	void promotionsMadeByAPassSurviveTheFreezeAndTheCommit() {
		RegionScratch scratch = founding();
		FigureId hero = villager(scratch);
		FigureId monster = beast(scratch);

		scratch.scope().recruited(hero, ActorCategories.CIV_ACTOR, PROMOTED_IN);
		scratch.scope().recruited(monster, ActorCategories.BEAST, PROMOTED_IN);

		GeneratedRegion founded = scratch.freeze();

		assertEquals(2, founded.promotions().size(), "the freeze carries them out of the buffer");
		assertThrows(IllegalStateException.class,
				() -> scratch.scope().recruited(hero, ActorCategories.PLOTTER, 160),
				"and closes the buffer behind them");

		CommitReport report = committer.commit(founded);

		assertEquals(2, report.standingsRecorded());
		assertEquals(0, report.standingsAlreadyHeld());
		assertEquals(Optional.of(new ActorStanding(ActorCategories.CIV_ACTOR, PROMOTED_IN)),
				actors.standing(hero));
		assertEquals(Optional.of(new ActorStanding(ActorCategories.BEAST, PROMOTED_IN)),
				actors.standing(monster));
	}

	/**
	 * <b>The done condition: the category survives the region being dropped and the lists rebuilt.</b>
	 * The work-lists do not exist between rebuilds (§A3) — they are derived from the roster every
	 * year — so this is the whole of what a promotion is for. The scope that recorded it is gone by
	 * the time the rebuild runs, and the rebuild reads the world's store, which is the only place
	 * the fact can have come from.
	 */
	@Test
	void aPromotedActorIsOnTheirListAfterTheRegionIsDroppedAndRebuilt() {
		RegionScratch scratch = founding();
		FigureId hero = villager(scratch);
		FigureId monster = beast(scratch);

		scratch.scope().recruited(hero, ActorCategories.CIV_ACTOR, PROMOTED_IN);
		scratch.scope().recruited(monster, ActorCategories.BEAST, PROMOTED_IN);
		committer.commit(scratch.freeze());

		// The drop: nothing of the pass is reachable from here on but the ledgers it installed into.
		// A rebuild reading the buffer would be reading state a live world does not have.
		WorkListSnapshot rebuilt = actorRegistry().rebuild(
				WorkListScope.of("region:0,0", List.of(hero, monster), List.of(site()),
						actors.roster()),
				LATER);

		assertEquals(List.of(monster), rebuilt.get(WorkListKeys.BEAST).members());
		assertEquals(List.of(hero), rebuilt.get(WorkListKeys.CIV_ACTOR).members());
	}

	/**
	 * <b>And the store survives the save, which is what "survives eviction" finally rests on.</b> A
	 * region is dropped and re-derived from its seed; the roster is not, and by §A3 it cannot be —
	 * the category is not a function of anything the re-derivation would produce.
	 */
	@Test
	void committedStandingsSurviveASaveAndReload() {
		RegionScratch scratch = founding();
		FigureId monster = beast(scratch);
		scratch.scope().recruited(monster, ActorCategories.BEAST, PROMOTED_IN);
		committer.commit(scratch.freeze());

		Tag encoded = ActorRosterData.CODEC.encodeStart(NbtOps.INSTANCE, actors).getOrThrow();
		ActorRosterData reloaded =
				ActorRosterData.CODEC.parse(NbtOps.INSTANCE, encoded).getOrThrow();

		assertEquals(1, reloaded.size());
		assertTrue(reloaded.roster().isIn(monster, ActorCategories.BEAST, LATER));
	}

	/**
	 * <b>A region committed twice promotes once (§S4.5).</b> Assigning a standing already held is a
	 * no-op in the store, so this comes free — and the count is what tells a re-commit apart from a
	 * world that made twice as many monsters.
	 */
	@Test
	void reCommittingARegionPromotesOnceAndSaysSo() {
		RegionScratch scratch = founding();
		FigureId monster = beast(scratch);
		scratch.scope().recruited(monster, ActorCategories.BEAST, PROMOTED_IN);

		GeneratedRegion founded = scratch.freeze();

		assertEquals(1, committer.commit(founded).standingsRecorded());

		CommitReport again = committer.commit(founded);

		assertEquals(0, again.standingsRecorded());
		assertEquals(1, again.standingsAlreadyHeld());
		assertEquals(1, actors.size());
	}

	/**
	 * <b>A standing for somebody the notability cut dropped is not installed (§S7.4).</b> The
	 * opposite of the rule for links: a bond naming a dropped figure still makes a lineage legible,
	 * but a standing is per-figure state and says nothing at all about a figure the ledger has no
	 * record of. Nothing ever takes a figure off the roster, so one installed here would sit in an
	 * always-resident store forever, describing nobody.
	 */
	@Test
	void aStandingForSomebodyWhoWasNeverRecordedIsNotInstalled() {
		RegionCommitter dropping =
				committerKeeping(NotabilityFilter.declaredBy(() -> DECLARED));

		RegionScratch scratch = founding();
		FigureId remembered = villager(scratch,
				living(scratch.nextFigureId()).withDeed(Deeds.COMPOSED_WORK).died(130, MASON));
		FigureId forgotten = villager(scratch, living(scratch.nextFigureId()).died(130, MASON));

		scratch.scope().recruited(remembered, ActorCategories.BEAST, PROMOTED_IN);
		scratch.scope().recruited(forgotten, ActorCategories.BEAST, PROMOTED_IN);

		CommitReport report = dropping.commit(scratch.freeze());

		assertEquals(1, report.figuresDropped(), "the fixture does not exercise the cut");
		assertEquals(1, report.standingsRecorded());
		assertEquals(Optional.of(new ActorStanding(ActorCategories.BEAST, PROMOTED_IN)),
				actors.standing(remembered));
		assertEquals(Optional.empty(), actors.standing(forgotten));
	}

	private RegionCommitter committerKeeping(NotabilityFilter filter) {
		return new RegionCommitter(figures,
			Chronicle.inMemory(WorldHistory.EMPTY), content,
				new CopyLedger(content, new CopyLedgerData()),
				new ArtifactLedger(new ArtifactLedgerData()), new RelationLedger(new RelationLedgerData()),
				new MarriageQueue(new MarriageQueueData()),
				new ConceptionQueue(new ConceptionQueueData()),
				new PregnancyQueue(new PregnancyQueueData()), actors, pools, filter, RegionOwners.nobody());
	}

	/** A region with one settlement in it, as a founding pass leaves one. */
	private RegionScratch founding() {
		RegionScratch scratch = new RegionScratch(HOME, REGION, true);
		scratch.addSite(new SiteDraft(site(), DWARF, VILLAGERS));
		return scratch;
	}

	private FigureId villager(RegionScratch scratch) {
		return villager(scratch, living(scratch.nextFigureId()));
	}

	private FigureId villager(RegionScratch scratch, FigureDraft draft) {
		scratch.addFigure(site(), draft);
		return draft.id();
	}

	/** Roused out of the wilds, which is where a beast's body comes from (§A6.5). */
	private FigureId beast(RegionScratch scratch) {
		FigureDraft draft = FigureDraft.living(scratch.nextFigureId(), NAME, DWARF, 100, MASON,
				Optional.empty(), Genome.EMPTY);
		scratch.addWildFigure(draft);
		return draft.id();
	}

	private static FigureDraft living(FigureId id) {
		return FigureDraft.living(id, NAME, DWARF, 100, MASON, Optional.of(site()), Genome.EMPTY);
	}

	private static SiteId site() {
		return SiteId.of(REGION, 0);
	}

	private static WorkListRegistry actorRegistry() {
		WorkListRegistry.Builder builder = WorkListRegistry.builder();
		List<WorkListKey<?>> keys = new ArrayList<>();

		for (ActorListProducer producer : ActorListProducer.standard()) {
			builder.produce(producer);
			keys.add(producer.produces());
		}

		return builder
				.consume(WorkListConsumer.of("actor step", keys.toArray(WorkListKey<?>[]::new)))
				.build();
	}
}
