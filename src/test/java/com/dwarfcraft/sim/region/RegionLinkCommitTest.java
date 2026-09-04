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
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.figure.FigureLedgerData;
import com.dwarfcraft.sim.figure.LinkKind;
import com.dwarfcraft.sim.figure.RelationLedger;
import com.dwarfcraft.sim.figure.RelationLedgerData;
import com.dwarfcraft.sim.figure.Relationship;
import com.dwarfcraft.sim.figure.TombstoneLedgerData;
import com.dwarfcraft.sim.harness.PooledRegionStorage;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.population.PopulationPoolData;
import com.dwarfcraft.sim.region.RegionCommitter.CommitReport;
import com.dwarfcraft.sim.work.ContentLedger;
import com.dwarfcraft.sim.work.ContentLedgerData;
import com.dwarfcraft.sim.work.CopyLedger;
import com.dwarfcraft.sim.work.CopyLedgerData;
import com.dwarfcraft.sim.figure.Counters;
import com.dwarfcraft.sim.figure.ShippedCounters;

import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * B1's write-back half: a relationship a region's pass forms outlives the buffer that formed it,
 * the region that held it, and the session.
 *
 * <p>Before this, {@link RegionScratch#freeze} copied out works, copies and proxies and left the
 * scope's bonds behind — every friendship three centuries of pre-history produced died with the
 * scratch buffer, and nothing counted them, so the loss was silent.
 */
class RegionLinkCommitTest {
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

	private final PopulationPoolData pools = new PopulationPoolData();
	private final FigureLedger figures = new FigureLedger(new FigureLedgerData(),
			new TombstoneLedgerData(), new PooledRegionStorage(pools));
	private final ContentLedgerData works = new ContentLedgerData();
	private final ContentLedger content = new ContentLedger(works);
	private final RelationLedgerData relationData = new RelationLedgerData();
	private final RelationLedger relations = new RelationLedger(relationData);

	private final RegionCommitter committer = new RegionCommitter(figures,
			Chronicle.inMemory(WorldHistory.EMPTY), content,
			new CopyLedger(content, new CopyLedgerData()),
			new ArtifactLedger(new ArtifactLedgerData()), relations,
			new MarriageQueue(new MarriageQueueData()),
			new ConceptionQueue(new ConceptionQueueData()),
			new PregnancyQueue(new PregnancyQueueData()), new ActorRosterData(), pools, NotabilityFilter.everyone(),
			RegionOwners.nobody());

	/**
	 * <b>A bond written into a region's scope is in the world's store after the commit, and the
	 * buffer is closed behind it.</b> The buffer is the whole of a region's working state and it is
	 * dropped the moment the region is evicted; a link that lived only there would mean a marriage
	 * lasted exactly as long as the resident set.
	 */
	@Test
	void bondsFormedByAPassSurviveTheFreezeAndTheCommit() {
		RegionScratch scratch = new RegionScratch(HOME, REGION, true);
		SiteId site = scratch.nextSiteId();
		scratch.addSite(new SiteDraft(site, DWARF, VILLAGERS));

		FigureId mother = scratch.nextFigureId();
		FigureId child = scratch.nextFigureId();
		scratch.addFigure(site, draft(mother));
		scratch.addFigure(site, draft(child));

		scratch.scope().relations().relate(child, LinkKind.MOTHER, mother, 140);
		scratch.scope().relations().relate(mother, LinkKind.FRIEND, child, 150);

		GeneratedRegion founded = scratch.freeze();

		assertEquals(2, founded.bonds().size(), "the freeze carries them out of the buffer");
		assertThrows(IllegalStateException.class,
				() -> scratch.scope().relations().relate(child, LinkKind.RIVAL, mother, 160),
				"and closes the buffer behind them");

		CommitReport report = committer.commit(founded);

		assertEquals(2, report.bondsRecorded());
		assertEquals(0, report.bondsAlreadyRecorded());
		assertEquals(2, relations.size());
		assertEquals(Optional.of(mother), relations.only(child, LinkKind.MOTHER));
		assertEquals(List.of(child), relations.of(mother, LinkKind.CHILD));
	}

	/**
	 * <b>The store survives the save, which is what "survives eviction" finally rests on.</b> A
	 * region is dropped and re-derived from its seed; the link store is not, so it has to come back
	 * off disk with both directions intact.
	 */
	@Test
	void committedBondsSurviveASaveAndReload() {
		committer.commit(regionWith(
				new Relationship(figure(1), figure(0), LinkKind.MOTHER, 140),
				new Relationship(figure(2), figure(0), LinkKind.MOTHER, 150),
				new Relationship(figure(0), figure(3), LinkKind.SPOUSE, 130)));

		Tag encoded = RelationLedgerData.CODEC.encodeStart(NbtOps.INSTANCE, relationData).getOrThrow();
		RelationLedger reloaded = new RelationLedger(
				RelationLedgerData.CODEC.parse(NbtOps.INSTANCE, encoded).getOrThrow());

		assertEquals(3, reloaded.size());
		assertEquals(Set.of(figure(1), figure(2)),
				Set.copyOf(reloaded.of(figure(0), LinkKind.CHILD)));
		assertEquals(Optional.of(figure(3)), reloaded.only(figure(0), LinkKind.SPOUSE));
		assertEquals(Optional.of(figure(0)), reloaded.only(figure(1), LinkKind.MOTHER));
	}

	/**
	 * <b>A region committed twice recognises its own bonds rather than doubling them (§S4.5).</b>
	 * Links are keyed, so this comes free the way it does for works and does not for copy events —
	 * the count is what tells a re-commit apart from a world that made twice as many friends.
	 */
	@Test
	void reCommittingARegionRecordsItsBondsOnceAndSaysSo() {
		GeneratedRegion region = regionWith(
				new Relationship(figure(1), figure(0), LinkKind.MOTHER, 140));

		assertEquals(1, committer.commit(region).bondsRecorded());

		CommitReport again = committer.commit(region);

		assertEquals(0, again.bondsRecorded());
		assertEquals(1, again.bondsAlreadyRecorded());
		assertEquals(1, relations.size());
	}

	/**
	 * <b>A bond naming somebody the notability cut dropped is still installed (§S7.4, §S2.3).</b>
	 * The link store resolves no ids, so it cannot know the difference — and should not. Refusing
	 * here would make what a figure's descent looks like depend on which region committed first, and
	 * would turn "nobody remembers much about her" into "she was never anybody's mother".
	 */
	@Test
	void aBondToSomebodyWhoWasNeverRecordedIsStillInstalled() {
		RegionCommitter dropping = new RegionCommitter(figures,
			Chronicle.inMemory(WorldHistory.EMPTY), content,
				new CopyLedger(content, new CopyLedgerData()),
				new ArtifactLedger(new ArtifactLedgerData()), relations,
				new MarriageQueue(new MarriageQueueData()),
				new ConceptionQueue(new ConceptionQueueData()),
			new PregnancyQueue(new PregnancyQueueData()), new ActorRosterData(), pools,
			NotabilityFilter.declaredBy(() -> DECLARED), RegionOwners.nobody());

		FigureId stranger = FigureId.of(new RegionPos(9, 9).id(WORLD_SEED), 0);
		dropping.commit(regionWith(new Relationship(figure(1), stranger, LinkKind.MOTHER, 140)));

		assertEquals(1, relations.size());
		assertEquals(Optional.of(stranger), relations.only(figure(1), LinkKind.MOTHER));
		assertTrue(figures.resolve(stranger).isEmpty(), "and she resolves to a well-formed absence");
	}

	private GeneratedRegion regionWith(Relationship... bonds) {
		SiteId site = SiteId.of(REGION, 0);
		return new GeneratedRegion(HOME, REGION, true, java.util.OptionalInt.of(300),
				List.of(new SiteDraft(site, DWARF, VILLAGERS)),
				List.of(), List.of(), List.of(), List.of(), List.of(bonds));
	}

	private static FigureDraft draft(FigureId id) {
		return FigureDraft.living(id, NAME, DWARF, 100, MASON, Optional.empty(),
				Genome.EMPTY);
	}

	private static FigureId figure(int ordinal) {
		return FigureId.of(REGION, ordinal);
	}
}
