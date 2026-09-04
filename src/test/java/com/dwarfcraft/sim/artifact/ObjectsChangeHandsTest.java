package com.dwarfcraft.sim.artifact;

import com.dwarfcraft.sim.actor.ActorRosterData;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
import com.dwarfcraft.sim.figure.LinkKind;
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
import com.dwarfcraft.sim.work.ContentLedger;
import com.dwarfcraft.sim.work.ContentLedgerData;
import com.dwarfcraft.sim.work.CopyLedger;
import com.dwarfcraft.sim.work.CopyLedgerData;
import com.dwarfcraft.sim.work.WrittenContent;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * <b>Two more of §5.4's movers, and the trail that explains them.</b>
 *
 * <p>Death puts a book on the ground. These two are what happens next, and they are the difference
 * between a founding that ends with everything lying where somebody fell and one where objects have
 * been somewhere: <b>it is handed over</b> — the dying man's tie takes what he was carrying, so it
 * never touches the ground at all — and <b>it is found</b> — nobody was there, it lay scattered, and
 * somebody who grew up in that place afterwards turned it up.
 *
 * <p><b>Every case here asserts about the rows it created.</b> A region generates people, works and
 * moves it was not asked for, and a count over everything in the ledger would pass for reasons that
 * have nothing to do with the producer under test. So each case names its own artifact and reads the
 * history of that.
 *
 * <p>The two that are not here are repatriation and sacking, and they are absent rather than
 * pending: see {@code Movers} for the prerequisites each is waiting on.
 */
class ObjectsChangeHandsTest {
	private static final long WORLD_SEED = 0x1234_5678_9ABC_DEF0L;

	private static final RegionPos POS = new RegionPos(0, 0);
	private static final RegionId REGION = POS.id(WORLD_SEED);

	/** A village with nothing on a shelf, so what is written there is carried rather than kept. */
	private static final SiteId HAMLET = SiteId.of(REGION, 0);

	/** Somewhere else entirely, for the cases about people who were not standing there. */
	private static final SiteId OUTPOST = SiteId.of(REGION, 1);

	private static final FigureId SCHOLAR = FigureId.of(REGION, 0);
	private static final FigureId HEIR = FigureId.of(REGION, 1);
	private static final FigureId OTHER = FigureId.of(REGION, 2);

	private static final Identifier DWARF = Identifier.fromNamespaceAndPath("dwarfcraft", "dwarf");
	private static final Identifier SCRIBE = Identifier.withDefaultNamespace("librarian");

	private static final int ADULT_AGE = 20;

	private static final int BORN = 980;
	private static final int WROTE = 1000;
	private static final int DIED = 1043;

	/**
	 * A people, for the one thing this suite reads off a race: when it calls somebody grown. A worker
	 * given no race table finds nobody and inherits nobody, which is why every case here hands one
	 * over and why {@code DeathDisplacesTest} — which hands over none — sees only deaths.
	 */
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
	 * <b>It is handed over.</b> A scholar with a friend in the same village dies carrying his own
	 * manuscript, and the friend has it afterwards — one row, from a hand to a hand.
	 *
	 * <p><b>Nothing was scattered, and that is the assertion rather than a detail.</b> The alternative
	 * shape — drop it, then pick it up — would produce two rows and a moment where a book was on the
	 * floor of a house with somebody standing in it, and a realisation reading the log back would have
	 * to decide what that meant. Handing over is one event because it was one event.
	 */
	@Test
	void aDyingHoldersTieTakesWhatHeWasCarrying() {
		RegionScratch scratch = village();
		scratch.scope().relations().relate(SCHOLAR, LinkKind.FRIEND, HEIR, WROTE);

		GeneratedRegion region = compose(scratch, true);
		ArtifactRecord minted = region.proxies().getFirst().record();

		assertEquals(Whereabouts.carriedBy(SCHOLAR), minted.where(),
				"the village shelved the manuscript, so there was nothing in his hands to leave");

		assertEquals(List.of(new Displacement(minted.id(), Whereabouts.carriedBy(SCHOLAR),
						Whereabouts.carriedBy(HEIR), DIED)),
				region.displacements());

		committer.commit(region);

		ArtifactRecord installed = artifacts.resolve(minted.id()).orElseThrow();

		assertEquals(Whereabouts.carriedBy(HEIR), installed.where());
		assertFalse(installed.where().isScattered(),
				"a book handed straight to somebody was recorded as having been dropped");
		assertTrue(artifacts.originalsAt(HAMLET).isEmpty(),
				"a book in somebody's hands was laid out on the village floor");
	}

	/**
	 * <b>The done criterion: a founding shows movement, and the trail explains it.</b>
	 *
	 * <p>A scholar with nobody beside him dies carrying his manuscript, so it lies where he fell. A
	 * child of that village grows up years later and turns it up. The object ends the founding
	 * somewhere other than where it was minted, and the two rows say how it got there and when — which
	 * is the whole of §5.3: there is no stored provenance, and the log is the trail or there is none.
	 *
	 * <p><b>The flag clears, and this is its first reader.</b> AR6 wrote {@code scattered} with nothing
	 * that read it back; a found object is the case where the difference between <em>lost here</em>
	 * and <em>kept here</em> changes the answer, and it changes it by being neither afterwards.
	 */
	@Test
	void aBookNobodyWasThereToTakeIsFoundByWhoeverGrowsUpThere() {
		RegionScratch scratch = village();

		// Born after the scholar died, so he cannot have been standing there when it fell. The
		// finding is dated to the year his people call him grown and not to his birth.
		scratch.addFigure(HAMLET, draft(OTHER, DIED + 5, HAMLET));

		GeneratedRegion region = compose(scratch, true);
		ArtifactRecord minted = region.proxies().getFirst().record();
		int found = DIED + 5 + ADULT_AGE;

		assertEquals(List.of(
						new Displacement(minted.id(), Whereabouts.carriedBy(SCHOLAR),
								Whereabouts.scattered(HAMLET), DIED),
						new Displacement(minted.id(), Whereabouts.scattered(HAMLET),
								Whereabouts.carriedBy(OTHER), found)),
				region.displacements(),
				"the pass did not produce the two events, or produced them out of order");

		committer.commit(region);

		ArtifactRecord installed = artifacts.resolve(minted.id()).orElseThrow();

		assertEquals(Whereabouts.carriedBy(OTHER), installed.where());
		assertFalse(installed.where().isScattered(), "a book somebody picked up is still lost");

		// Movement, stated as the criterion states it: where it ended is not where it was minted,
		// and the ledger holds the dated rows that account for the difference.
		assertFalse(minted.where().equals(installed.where()),
				"the founding ended with the object exactly where it was minted");
		assertEquals(List.of(DIED, found),
				artifacts.historyOf(minted.id()).stream().map(Displacement::year).toList());
	}

	/**
	 * <b>The chain composes, and it composes because the fold reads the slot rather than the mint.</b>
	 * Handed to an heir, and then the heir dies too — the second move starts where the first one left
	 * it, which is the property that makes a mover a state machine instead of a rule about records.
	 */
	@Test
	void whatAnHeirWasCarryingWhenHeDiesMovesAgain() {
		RegionScratch scratch = village();
		scratch.scope().relations().relate(SCHOLAR, LinkKind.FRIEND, HEIR, WROTE);
		scratch.scope().book().recordDeath(HEIR, DIED + 30, DeathCauses.OLD_AGE);

		GeneratedRegion region = compose(scratch, true);
		ArtifactRecord minted = region.proxies().getFirst().record();

		assertEquals(List.of(
						new Displacement(minted.id(), Whereabouts.carriedBy(SCHOLAR),
								Whereabouts.carriedBy(HEIR), DIED),
						new Displacement(minted.id(), Whereabouts.carriedBy(HEIR),
								Whereabouts.scattered(HAMLET), DIED + 30)),
				region.displacements());

		committer.commit(region);

		assertEquals(Whereabouts.scattered(HAMLET),
				artifacts.resolve(minted.id()).orElseThrow().where());
	}

	/**
	 * <b>An heir has to outlive the year, not merely be alive in it.</b> Two people who died the same
	 * year are two graves, and a bequest between them would be dated to a day neither of them is
	 * recorded as having had. It falls to the ground instead, which is the honest answer.
	 */
	@Test
	void somebodyWhoDiedTheSameYearIsNotAnHeir() {
		RegionScratch scratch = village();
		scratch.scope().relations().relate(SCHOLAR, LinkKind.FRIEND, HEIR, WROTE);
		scratch.scope().book().recordDeath(HEIR, DIED, DeathCauses.OLD_AGE);

		GeneratedRegion region = compose(scratch, true);
		ArtifactRecord minted = region.proxies().getFirst().record();

		assertEquals(List.of(new Displacement(minted.id(), Whereabouts.carriedBy(SCHOLAR),
						Whereabouts.scattered(HAMLET), DIED)),
				region.displacements());
	}

	/** <b>A rival is not an heir.</b> Every other link is; being owed nothing is what a rival is. */
	@Test
	void aRivalIsNotAnHeir() {
		RegionScratch scratch = village();
		scratch.scope().relations().relate(SCHOLAR, LinkKind.RIVAL, HEIR, WROTE);

		GeneratedRegion region = compose(scratch, true);

		assertEquals(Whereabouts.scattered(HAMLET),
				region.displacements().getFirst().to());
	}

	/**
	 * <b>An heir has to be standing where the man died.</b> Somebody linked to him who lives at the
	 * other end of the region was not there to be handed anything, and nothing in this build walks.
	 */
	@Test
	void aTieWhoLivesSomewhereElseIsNotAnHeir() {
		RegionScratch scratch = village();
		scratch.addSite(new SiteDraft(OUTPOST, DWARF, 4));
		scratch.addFigure(OUTPOST, draft(OTHER, BORN, OUTPOST));
		scratch.scope().relations().relate(SCHOLAR, LinkKind.FRIEND, OTHER, WROTE);

		GeneratedRegion region = compose(scratch, true);

		assertEquals(Whereabouts.scattered(HAMLET), region.displacements().getFirst().to());
	}

	/**
	 * <b>An infant is not an heir, and does not find anything either.</b> Both gates read the same
	 * number — the age that person's own people call grown — so a child in the house when the book
	 * fell picks it up when he is old enough and not before.
	 */
	@Test
	void aChildInheritsNothingAndFindsItOnlyOnceGrown() {
		RegionScratch scratch = village();

		// Alive and in the room when the scholar died, and eleven years old.
		scratch.addFigure(HAMLET, draft(OTHER, DIED - 11, HAMLET));
		scratch.scope().relations().relate(SCHOLAR, LinkKind.FRIEND, OTHER, WROTE);

		GeneratedRegion region = compose(scratch, true);
		ArtifactRecord minted = region.proxies().getFirst().record();

		assertEquals(List.of(
						new Displacement(minted.id(), Whereabouts.carriedBy(SCHOLAR),
								Whereabouts.scattered(HAMLET), DIED),
						new Displacement(minted.id(), Whereabouts.scattered(HAMLET),
								Whereabouts.carriedBy(OTHER), DIED - 11 + ADULT_AGE)),
				region.displacements(),
				"a child was handed a book, or never came back for one that was on the floor");
	}

	/**
	 * <b>The oldest tie takes it.</b> The year a link was formed is the only ordering this world
	 * records between two people, so it is what breaks the tie — and the case exists because a
	 * producer that picked whichever candidate the index happened to yield first would pass every
	 * other test in this file.
	 */
	@Test
	void theOldestTieTakesIt() {
		RegionScratch scratch = village();
		scratch.addFigure(HAMLET, draft(OTHER, BORN, HAMLET));

		// Written down in the opposite order to the one they were formed in, so that a producer
		// reading the link book in order gets the wrong answer.
		scratch.scope().relations().relate(SCHOLAR, LinkKind.FRIEND, OTHER, WROTE + 10);
		scratch.scope().relations().relate(SCHOLAR, LinkKind.FRIEND, HEIR, WROTE);

		GeneratedRegion region = compose(scratch, true);

		assertEquals(Whereabouts.carriedBy(HEIR), region.displacements().getFirst().to());
	}

	/**
	 * <b>A book in a place's keeping is not on the floor, so nobody finds it.</b> Walking off with
	 * one is theft, which is a plot and belongs to the motivation layer — the finding producer reads
	 * §5.2's flag and takes only what the flag says is loose.
	 *
	 * <p>Asserted through a slot the mint wrote rather than one this test set, because what is being
	 * checked is that the two placements are read differently by a producer that sees both.
	 */
	@Test
	void nothingInAPlacesKeepingIsFound() {
		RegionScratch scratch = village();
		RandomSource random = RandomSource.create(WORLD_SEED);

		// The village's first book, by somebody else and years earlier: it gives the place a
		// literature, so the scholar's own work is shelved rather than handed to him.
		scratch.scope().library().compose(HEIR, 0, HAMLET, WROTE - 1, random);
		scratch.scope().library().compose(SCHOLAR, 0, HAMLET, WROTE, random);
		scratch.addFigure(HAMLET, draft(OTHER, DIED + 5, HAMLET));
		scratch.scope().book().recordDeath(SCHOLAR, DIED, DeathCauses.OLD_AGE);

		GeneratedRegion region = scratch.freeze();
		ArtifactRecord shelved = region.proxies().get(1).record();

		assertEquals(Whereabouts.kept(HAMLET), shelved.where(),
				"the village had no shelf, so this case is not about a kept book at all");

		committer.commit(region);

		assertEquals(List.of(), artifacts.historyOf(shelved.id()),
				"somebody walked off with a book that was in the village's keeping");
		assertEquals(Whereabouts.kept(HAMLET), artifacts.resolve(shelved.id()).orElseThrow().where());
	}

	/**
	 * <b>A region committed twice moves its objects once, over a chain and not just a single row.</b>
	 * The second install hands over the same two rows and finds the object already at the end of
	 * them — the ledger's no-op — rather than replaying a trail onto an object that has already
	 * walked it.
	 */
	@Test
	void reCommittingARegionReplaysNoTrail() {
		RegionScratch scratch = village();
		scratch.addFigure(HAMLET, draft(OTHER, DIED + 5, HAMLET));

		GeneratedRegion region = compose(scratch, true);
		ArtifactRecord minted = region.proxies().getFirst().record();

		assertEquals(2, committer.commit(region).worksDisplaced());
		assertEquals(0, committer.commit(region).worksDisplaced());
		assertEquals(2, artifacts.historyOf(minted.id()).size(),
				"the second install wrote the object's history a second time");
	}

	/**
	 * One village, one scholar who writes one manuscript there, and one lifelong resident for the
	 * cases that need somebody to be standing there. Through the shipped buffer, library and mint —
	 * what is under test is what a pass produces, and a hand-built fixture would answer a different
	 * question.
	 */
	private RegionScratch village() {
		RegionScratch scratch = new RegionScratch(POS, REGION, true, TABLES);

		scratch.addSite(new SiteDraft(HAMLET, DWARF, 4));
		scratch.addFigure(HAMLET, draft(SCHOLAR, BORN, HAMLET));
		scratch.addFigure(HAMLET, draft(HEIR, BORN, HAMLET));

		return scratch;
	}

	/** The scholar writes, and dies if {@code dies}. */
	private GeneratedRegion compose(RegionScratch scratch, boolean dies) {
		Optional<WrittenContent> composed = scratch.scope().library()
				.compose(SCHOLAR, 0, HAMLET, WROTE, RandomSource.create(WORLD_SEED));

		assertFalse(composed.isEmpty(), "the pass wrote nothing, so there is no book to move");

		if (dies) {
			scratch.scope().book().recordDeath(SCHOLAR, DIED, DeathCauses.OLD_AGE);
		}

		return scratch.freeze();
	}

	private static FigureDraft draft(FigureId id, int born, SiteId home) {
		return FigureDraft.living(id, name(), DWARF, born, SCRIBE, Optional.of(home), Genome.EMPTY);
	}

	private static Name name() {
		return new Name(Identifier.fromNamespaceAndPath("dwarfcraft", "dwarvish"),
				Identifier.fromNamespaceAndPath("dwarfcraft", "person"),
				List.of(new Name.Part(Identifier.fromNamespaceAndPath("dwarfcraft", "concept_1"),
						Identifier.fromNamespaceAndPath("dwarfcraft", "noun"))));
	}
}
