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
import com.dwarfcraft.sim.harness.SourceScan;
import com.dwarfcraft.sim.history.Chronicle;
import com.dwarfcraft.sim.history.WorldHistory;
import com.dwarfcraft.sim.id.ArtifactId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.id.WorkId;
import com.dwarfcraft.sim.marriage.MarriageQueue;
import com.dwarfcraft.sim.marriage.MarriageQueueData;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.population.PopulationPoolData;
import com.dwarfcraft.sim.race.Race;
import com.dwarfcraft.sim.race.Races;
import com.dwarfcraft.sim.region.GeneratedRegion;
import com.dwarfcraft.sim.region.NotabilityFilter;
import com.dwarfcraft.sim.region.RegionCommitter;
import com.dwarfcraft.sim.region.RegionOwners;
import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.region.RegionScratch;
import com.dwarfcraft.sim.region.RegionTables;
import com.dwarfcraft.sim.region.SiteDraft;
import com.dwarfcraft.sim.text.TextSets;
import com.dwarfcraft.sim.title.TitleTuple;
import com.dwarfcraft.sim.work.ContentLedger;
import com.dwarfcraft.sim.work.ContentLedgerData;
import com.dwarfcraft.sim.work.CopyLedger;
import com.dwarfcraft.sim.work.CopyLedgerData;
import com.dwarfcraft.sim.work.WorkCarrier;
import com.dwarfcraft.sim.work.WrittenContent;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Artifacts §6.1: <b>at the moment the founding ends, the world writes down where every named object
 * is, and never writes it again.</b>
 *
 * <p>Two halves, and both are the point. The first is that the snapshot is <em>right</em> — and the
 * way to get it wrong is not to leave it out but to write the obvious thing, which is the live
 * location slot. An object being carried at that instant records as being nowhere, and a belief of
 * nowhere is worse than no belief at all: nothing can be staler than the prior (§6.3), so there is
 * nothing under it for a rumour to improve on and the object is permanently unfindable by anybody.
 * That failure has no symptom — the pass runs, every record has a field, and every later ask
 * answers "nobody knows" exactly as it would for a book that was never famous.
 *
 * <p>The second is that it happens <b>once</b>. A pass that ran again would move the floor under
 * every knower in the world at once, and it would do it silently: beliefs composed on top would
 * simply be more current than they had any right to be, and the whole distance between the world and
 * what is known of it — the system this is the foundation of — would quietly close. So the caller
 * is pinned by name, not by convention.
 */
class OneCensusTest {
	private static final long WORLD_SEED = 0x1234_5678_9ABC_DEF0L;

	private static final RegionPos POS = new RegionPos(0, 0);
	private static final RegionId REGION = POS.id(WORLD_SEED);

	/** A village with nothing on a shelf, so what is written there is carried rather than kept. */
	private static final SiteId HAMLET = SiteId.of(REGION, 0);

	private static final SiteId ABBEY = SiteId.of(REGION, 1);

	private static final FigureId SCHOLAR = FigureId.of(REGION, 0);
	private static final FigureId FINDER = FigureId.of(REGION, 1);

	private static final Identifier DWARF = Identifier.fromNamespaceAndPath("dwarfcraft", "dwarf");
	private static final Identifier SCRIBE = Identifier.withDefaultNamespace("librarian");

	private static final int ADULT_AGE = 20;

	private static final int BORN = 980;
	private static final int WROTE = 1000;
	private static final int DIED = 1043;

	private static final Races PEOPLES = Races.of(Map.of(DWARF, new Race(DWARF,
			Identifier.fromNamespaceAndPath("dwarfcraft", "dwarvish"), 1, 200, ADULT_AGE)));

	private static final RegionTables TABLES =
			new RegionTables(Optional.empty(), Optional.empty(), PEOPLES, Optional.empty(), TextSets.EMPTY);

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
	 * <b>The done criterion, over a real founding: every record the pass left behind carries a
	 * snapshot, and each one names a place.</b>
	 *
	 * <p>A scholar writes in a village with no shelf, so he carries his own manuscript; he dies and
	 * it lies where he fell; a child born after him grows up and picks it up. The founding therefore
	 * ends with the object <em>in somebody's hands</em>, which is the state the naive implementation
	 * gets wrong, and the snapshot says the hamlet in the year it was last there.
	 */
	@Test
	void everyObjectAFoundingLeavesBehindIsWrittenDownSomewhere() {
		RegionScratch scratch = village();
		scratch.addFigure(HAMLET, draft(FINDER, DIED + 5));

		GeneratedRegion region = compose(scratch, true);
		ArtifactId manuscript = region.proxies().getFirst().record().id();
		int found = DIED + 5 + ADULT_AGE;

		committer.commit(region);

		assertEquals(Whereabouts.carriedBy(FINDER),
				artifacts.resolve(manuscript).orElseThrow().where(),
				"the founding did not end with the object in a hand, so this is not the case at all");

		CensusPass.Report report = CensusPass.take(artifacts);

		assertEquals(0, report.unlocated(),
				"the world named something and then could not say where anybody last saw it");
		assertEquals(records.size(), report.stamped());
		assertTrue(report.objects() > 0, "the founding produced nothing to take a census of");

		for (ArtifactRecord record : records.entries()) {
			assertTrue(record.census().isPresent(),
					record.id().display() + " ended the founding with nothing written down about it");
		}

		assertEquals(Optional.of(new Census(HAMLET, found)),
				artifacts.resolve(manuscript).orElseThrow().census(),
				"a book in somebody's hands was written down as being nowhere, which is §6.1's fix");
	}

	/**
	 * <b>The fix, stated as the difference it makes.</b> The live pair says a hand; the snapshot says
	 * the last place anybody saw the thing. A pass that copied the slot would write nothing for this
	 * object at all, because a hand is not a place and there is nothing else in the pair to write.
	 */
	@Test
	void aCarriedObjectIsStampedWithTheLastSiteItWasSeenAt() {
		ArtifactId crown = ArtifactId.of(REGION, 0);

		records.put(record(crown, 0, Whereabouts.scattered(ABBEY)));

		assertTrue(artifacts.displace(new Displacement(crown, Whereabouts.scattered(ABBEY),
				Whereabouts.carriedBy(SCHOLAR), 1100)));

		CensusPass.take(artifacts);

		assertEquals(Optional.of(new Census(ABBEY, 1100)),
				artifacts.resolve(crown).orElseThrow().census(),
				"the snapshot did not name the place the object was picked up from");
	}

	/**
	 * <b>A work still in its author's hands is written down where it was written</b> — the case with
	 * no displacement row at all, and the one that would otherwise lose a whole class of objects.
	 *
	 * <p>A village with nowhere to shelve a book hands it to whoever wrote it, and if that person
	 * outlives the founding nothing ever moves it. There is no row to read, so the snapshot comes
	 * off the creation event: the world last saw the thing where it was made.
	 */
	@Test
	void aWorkStillInItsAuthorsHandsIsStampedWhereItWasWritten() {
		GeneratedRegion region = compose(village(), false);
		ArtifactRecord minted = region.proxies().getFirst().record();

		committer.commit(region);

		assertEquals(Whereabouts.carriedBy(SCHOLAR), minted.where());
		assertEquals(List.of(), artifacts.historyOf(minted.id()),
				"something moved the book, so this is not the no-row case");

		CensusPass.take(artifacts);

		assertEquals(Optional.of(new Census(HAMLET, WROTE)),
				artifacts.resolve(minted.id()).orElseThrow().census());
	}

	/** An object nothing ever moved and nobody ever picked up is written down where it lies. */
	@Test
	void anObjectNothingEverMovedIsStampedWhereItSits() {
		ArtifactId shelved = ArtifactId.of(REGION, 0);

		records.put(record(shelved, 0, Whereabouts.kept(ABBEY)));
		CensusPass.take(artifacts);

		assertEquals(Optional.of(new Census(ABBEY, WROTE)),
				artifacts.resolve(shelved).orElseThrow().census());
	}

	/**
	 * <b>An object no site has ever been named for gets no entry, and is counted rather than
	 * silently skipped.</b>
	 *
	 * <p>That is a thing lost by a holder who lived at no site at all — a beast, today — and an entry
	 * saying <em>nowhere</em> would be worse than the absence: absence composes, because a knower who
	 * saw the thing has a belief with nothing under it to contradict, and a floor of nowhere is the
	 * world asserting that it knows and the answer is no place.
	 */
	@Test
	void anObjectNoPlaceWasEverNamedForGetsNoEntry() {
		ArtifactId lost = ArtifactId.of(REGION, 0);

		records.put(ArtifactRecord.unclaimed(lost, carrier(0), Optional.<TitleTuple>empty(),
				Creation.inPlay(WROTE), Whereabouts.nowhere()));

		CensusPass.Report report = CensusPass.take(artifacts);

		assertEquals(1, report.unlocated());
		assertEquals(0, report.stamped());
		assertTrue(artifacts.resolve(lost).orElseThrow().census().isEmpty(),
				"the world wrote down a belief that names no place");
	}

	/**
	 * <b>Taken once.</b> Everything that happens afterwards is what the snapshot is measured against,
	 * so the object moves and the world's written-down opinion does not follow it — and there is no
	 * way to make it follow, because the one writer refuses.
	 */
	@Test
	void theSnapshotDoesNotFollowTheObject() {
		ArtifactId crown = ArtifactId.of(REGION, 0);

		records.put(record(crown, 0, Whereabouts.kept(ABBEY)));
		CensusPass.take(artifacts);

		assertTrue(artifacts.displace(new Displacement(crown, Whereabouts.kept(ABBEY),
				Whereabouts.carriedBy(SCHOLAR), 1100)));

		ArtifactRecord moved = artifacts.resolve(crown).orElseThrow();

		assertEquals(Whereabouts.carriedBy(SCHOLAR), moved.where());
		assertEquals(Optional.of(new Census(ABBEY, WROTE)), moved.census(),
				"the snapshot followed the object, which deletes the distance §6.1 exists to keep");

		assertThrows(IllegalStateException.class, () -> moved.censused(new Census(HAMLET, 1100)),
				"an object can be written down twice");
	}

	/**
	 * <b>A second run writes nothing, which is the re-commit case and not a licence.</b> A founding
	 * driven from a console can be interrupted between the census and the world's age being written,
	 * and the next start founds the same world over the top of itself. The pass has to survive that
	 * without either throwing or moving a floor.
	 */
	@Test
	void runningTheSameFoundingAgainWritesNoSecondSnapshot() {
		ArtifactId crown = ArtifactId.of(REGION, 0);

		records.put(record(crown, 0, Whereabouts.kept(ABBEY)));

		assertEquals(1, CensusPass.take(artifacts).stamped());

		CensusPass.Report again = CensusPass.take(artifacts);

		assertEquals(0, again.stamped());
		assertEquals(1, again.alreadyTaken());
		assertEquals(Optional.of(new Census(ABBEY, WROTE)),
				artifacts.resolve(crown).orElseThrow().census());
	}

	/**
	 * <b>One caller, by name.</b> The pass is called from the seam both foundings end at and from
	 * nowhere else — not from a load, not from a commit, not from a realisation. A second caller is
	 * the failure this whole file is about, and it is the kind that reads as a tidy-up in a diff.
	 */
	@Test
	void thePassHasExactlyOneCaller() {
		assertEquals(Set.of("WorldFounding.java"),
				SourceScan.filesMatching(Pattern.compile("CensusPass\\.take\\(")),
				"something other than the end of the founding takes a census (§6.1)");

		assertEquals(Set.of("WorldFounding.java", "PreGeneration.java"),
				SourceScan.filesMatching(Pattern.compile("censusOnce\\(")),
				"a founding path either takes no census or does not share the one seam");
	}

	/**
	 * <b>And one writer.</b> The block is written through the ledger's stamp, the stamp is reached by
	 * the pass alone, and a snapshot is built nowhere else — so no live path can write one however
	 * the code around it grows.
	 */
	@Test
	void nothingInTheLivePathWritesTheBlock() {
		assertEquals(Set.of("ArtifactLedger.java"),
				SourceScan.filesMatching(Pattern.compile("\\.censused\\(")),
				"something other than the ledger's stamp writes a belief onto a record");

		assertEquals(Set.of("CensusPass.java"),
				SourceScan.filesMatching(Pattern.compile("\\.stamp\\(")),
				"something other than the census pass reaches the ledger's one belief writer");

		assertEquals(Set.of("CensusPass.java"),
				SourceScan.filesMatching(Pattern.compile("new Census\\(")),
				"something other than the census pass builds a snapshot (§6.1)");
	}

	/**
	 * One village, one scholar. Through the shipped buffer, library and mint, because what is under
	 * test is what a founding actually leaves behind.
	 */
	private RegionScratch village() {
		RegionScratch scratch = new RegionScratch(POS, REGION, true, TABLES);

		scratch.addSite(new SiteDraft(HAMLET, DWARF, 4));
		scratch.addFigure(HAMLET, draft(SCHOLAR, BORN));

		return scratch;
	}

	/** The scholar writes, and dies if {@code dies}. */
	private GeneratedRegion compose(RegionScratch scratch, boolean dies) {
		Optional<WrittenContent> composed = scratch.scope().library()
				.compose(SCHOLAR, 0, HAMLET, WROTE, RandomSource.create(WORLD_SEED));

		assertFalse(composed.isEmpty(), "the pass wrote nothing, so there is no book to write down");

		if (dies) {
			scratch.scope().book().recordDeath(SCHOLAR, DIED, DeathCauses.OLD_AGE);
		}

		return scratch.freeze();
	}

	/** The work is named per record: two entries proxying one work is a book with two places to be. */
	private static ArtifactRecord record(ArtifactId id, int work, Whereabouts where) {
		return ArtifactRecord.unclaimed(id, carrier(work), Optional.<TitleTuple>empty(),
				Creation.byFigure(SCHOLAR, ABBEY, WROTE), where);
	}

	private static WorkCarrier carrier(int work) {
		return WorkCarrier.of(WorkId.of(REGION, work), WorkCarrier.Excerpt.FIRST_VOLUME);
	}

	private static FigureDraft draft(FigureId id, int born) {
		return FigureDraft.living(id, name(), DWARF, born, SCRIBE, Optional.of(HAMLET), Genome.EMPTY);
	}

	private static Name name() {
		return new Name(Identifier.fromNamespaceAndPath("dwarfcraft", "dwarvish"),
				Identifier.fromNamespaceAndPath("dwarfcraft", "person"),
				List.of(new Name.Part(Identifier.fromNamespaceAndPath("dwarfcraft", "concept_1"),
						Identifier.fromNamespaceAndPath("dwarfcraft", "noun"))));
	}
}
