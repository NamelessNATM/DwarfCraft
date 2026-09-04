package com.dwarfcraft.sim.region;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.actor.ActorRosterData;
import com.dwarfcraft.sim.artifact.ArtifactLedger;
import com.dwarfcraft.sim.artifact.ArtifactLedgerData;
import com.dwarfcraft.sim.birth.ConceptionQueue;
import com.dwarfcraft.sim.birth.ConceptionQueueData;
import com.dwarfcraft.sim.birth.PregnancyQueue;
import com.dwarfcraft.sim.birth.PregnancyQueueData;
import com.dwarfcraft.sim.figure.Figure;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.figure.FigureLedgerData;
import com.dwarfcraft.sim.figure.RelationLedger;
import com.dwarfcraft.sim.figure.RelationLedgerData;
import com.dwarfcraft.sim.figure.TombstoneLedgerData;
import com.dwarfcraft.sim.gene.Genome;
import com.dwarfcraft.sim.harness.PooledRegionStorage;
import com.dwarfcraft.sim.history.Chronicle;
import com.dwarfcraft.sim.history.EntityLinkKind;
import com.dwarfcraft.sim.history.FigureEntityLink;
import com.dwarfcraft.sim.history.WorldHistory;
import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.EntityId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.marriage.MarriageQueue;
import com.dwarfcraft.sim.marriage.MarriageQueueData;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.population.PopulationPoolData;
import com.dwarfcraft.sim.region.GeneratedRegion.PendingFigure;
import com.dwarfcraft.sim.region.RegionCommitter.CommitReport;
import com.dwarfcraft.sim.territory.Territory;
import com.dwarfcraft.sim.territory.TerritoryStamp;
import com.dwarfcraft.sim.work.ContentLedger;
import com.dwarfcraft.sim.work.ContentLedgerData;
import com.dwarfcraft.sim.work.CopyLedger;
import com.dwarfcraft.sim.work.CopyLedgerData;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;

/**
 * V5.1b's done-criterion: <b>a founded site's residents belong to the civilization holding their
 * ground</b>, written once, by the founding, and by nothing else.
 *
 * <h2>What was wrong, and why it did not look wrong</h2>
 *
 * <p>V5.1a gave a child its mother's affiliation. Outside a civilization's own ten founders no
 * mother had one: {@link RegionSites} founds settlements with a people and a headcount and no maker,
 * and {@code FigureBook#primaryEntity} records the consequence in as many words — a region founds
 * nobody into anything. So three centuries of pre-history produced a world whose entire population
 * was refused by the member gate (succession §6.2) for every seat of every entity, and a heir arm
 * running over it would have seated nobody while looking exactly like a world with no heirs. The
 * copy had no source; this is the source.
 *
 * <h2>Two columns, because there are two doors</h2>
 *
 * <p>A resident reaches the ledger through the profession door and a child through the birth door
 * (§S3.2, §A6.4, §7.1), and the commit report counts them apart. A seed that reached one and not
 * the other is the failure worth naming: a first generation that belongs to something and a second
 * that does not is a lineage the heir arm walks straight off the end of, one hop from the throne.
 * Both columns are read here and both must move.
 */
class AFoundingSeedsItsResidentsTest {
	private static final long WORLD_SEED = 0x5EED_5175_0FE0L;

	/** Ground the mountainhome holds. */
	private static final RegionPos HOME = new RegionPos(0, 0);

	/** Ground nobody holds — inside no civilization's territory, which is most of a world. */
	private static final RegionPos MARCHES = new RegionPos(4, 0);

	/** Ground two civilizations hold, which {@code Territory#claimants} says nothing resolves. */
	private static final RegionPos CONTESTED = new RegionPos(0, 4);

	private static final CivId MOUNTAINHOME = CivId.of(WORLD_SEED, 0);
	private static final CivId RIVAL = CivId.of(WORLD_SEED, 1);

	private static final Identifier DWARF = id("dwarf");
	private static final Identifier MASON = id("mason");

	private static final Name NAME = new Name(id("dwarvish"), id("person"),
			List.of(new Name.Part(id("iron"), id("noun"))));

	private static final int VILLAGERS = 20;
	private static final int YEAR = 120;

	private final PopulationPoolData pools = new PopulationPoolData();
	private final FigureLedger ledger = new FigureLedger(new FigureLedgerData(),
			new TombstoneLedgerData(), new PooledRegionStorage(pools));
	private final Chronicle chronicle = Chronicle.inMemory(WorldHistory.EMPTY);

	/**
	 * The territory a world founding leaves behind: one region held by the mountainhome, one held by
	 * two, and everything else held by nobody. Built through {@link TerritoryStamp.Stamp} rather than
	 * asserted into place, so what this reads is the shape {@code CivFounding} writes.
	 */
	private final Territory territory = Territory.EMPTY
			.with(MOUNTAINHOME, holding(HOME))
			.with(RIVAL, holding(CONTESTED))
			.with(CivId.of(WORLD_SEED, 2), holding(CONTESTED));

	private final RegionCommitter founding = committer(RegionOwners.holding(territory));

	/**
	 * The census, on both columns. One region, one settlement, people recruited out of it and
	 * children born in it — and after the commit, both counts are off zero and every one of those
	 * people holds the membership the gate reads.
	 */
	@Test
	void theFoundingSeedsBothTheResidentsAndTheChildren() {
		SiteId hall = SiteId.of(HOME.id(WORLD_SEED), 0);

		CommitReport report = founding.commit(region(HOME, hall,
				resident(HOME, 0, hall), resident(HOME, 1, hall),
				child(HOME, 2, hall), child(HOME, 3, hall)));

		assertNotEquals(0, report.residentsSeeded(),
				"a settlement standing on the mountainhome's own ground founded nobody into it");
		assertNotEquals(0, report.childrenSeeded(),
				"the residents were founded into a civilization and their children were not, which "
						+ "is a lineage the heir arm walks off the end of one hop from the throne");
		assertEquals(2, report.residentsSeeded());
		assertEquals(2, report.childrenSeeded());

		for (int ordinal = 0; ordinal < 4; ordinal++) {
			FigureId person = FigureId.of(HOME.id(WORLD_SEED), ordinal);

			assertEquals(Optional.of(MOUNTAINHOME), belongsTo(person),
					person.display() + " lives on the mountainhome's ground and belongs to nothing");
			assertEquals(List.of(MOUNTAINHOME), memberships(person),
					"the record says they belong to it and world history does not; the gate reads "
							+ "the second one");
		}
	}

	/**
	 * <b>The link and the record are one write.</b> The affiliation goes onto the draft before any
	 * door sees it, so the ledger's copy and history's copy come from one value — a person the gate
	 * admits and the ledger says belongs to nobody is not a state this can produce.
	 */
	@Test
	void theRecordAndTheLinkCannotDisagree() {
		SiteId hall = SiteId.of(HOME.id(WORLD_SEED), 0);
		founding.commit(region(HOME, hall, resident(HOME, 0, hall)));

		FigureId mason = FigureId.of(HOME.id(WORLD_SEED), 0);

		assertEquals(belongsTo(mason).map(List::of).orElse(List.of()), memberships(mason));
	}

	/** Ground nobody holds founds nobody into anything, and that is not a failure to seed. */
	@Test
	void aVillageOutsideAnybodysTerritoryBelongsToNobody() {
		SiteId steading = SiteId.of(MARCHES.id(WORLD_SEED), 0);

		CommitReport report = founding.commit(region(MARCHES, steading,
				resident(MARCHES, 0, steading), child(MARCHES, 1, steading)));

		assertEquals(0, report.residentsSeeded());
		assertEquals(0, report.childrenSeeded());
		assertEquals(Optional.empty(), belongsTo(FigureId.of(MARCHES.id(WORLD_SEED), 0)));
		assertEquals(List.of(), memberships(FigureId.of(MARCHES.id(WORLD_SEED), 1)));
	}

	/**
	 * <b>Contested ground is an absence and not a winner.</b> {@code Territory#claimants} is explicit
	 * that two civilizations may hold one region and that nothing resolves it; taking the first would
	 * make a villager's polity a function of which civilization was founded first, which is the kind
	 * of answer nobody can find the cause of a century later.
	 */
	@Test
	void groundTwoCivilizationsHoldSeedsNobody() {
		SiteId village = SiteId.of(CONTESTED.id(WORLD_SEED), 0);

		CommitReport report = founding.commit(region(CONTESTED, village,
				resident(CONTESTED, 0, village)));

		assertEquals(0, report.residentsSeeded());
		assertEquals(Optional.empty(), belongsTo(FigureId.of(CONTESTED.id(WORLD_SEED), 0)));
	}

	/**
	 * <b>A beast is not a resident.</b> It came out of the wilds, it leaves no settlement and it pays
	 * nobody (§A6.5) — an affiliation would be the first thing this world had ever said about whose
	 * people a monster is, arrived at from the coordinates it was roused at.
	 */
	@Test
	void aBeastOnHeldGroundIsFoundedIntoNothing() {
		SiteId hall = SiteId.of(HOME.id(WORLD_SEED), 0);
		FigureDraft beast = draft(HOME, 0, Optional.empty());

		CommitReport report = founding.commit(new GeneratedRegion(HOME, HOME.id(WORLD_SEED), true,
				OptionalInt.empty(), List.of(new SiteDraft(hall, DWARF, VILLAGERS)),
				List.of(PendingFigure.outOfTheWilds(beast))));

		assertEquals(1, report.beastsMinted());
		assertEquals(0, report.residentsSeeded());
		assertEquals(List.of(), memberships(beast.id()));
	}

	/**
	 * <b>The play path seeds nobody, and that is the second half of "once, at founding".</b> A region
	 * re-entered after eviction owes years rather than a founding, so somebody recruited in year 305
	 * belongs to nothing — a stated shortfall with a name, rather than a second writer of the same
	 * fact reached by a different route.
	 */
	@Test
	void aRegionRecommittedByThePlayPathSeedsNobody() {
		SiteId hall = SiteId.of(HOME.id(WORLD_SEED), 0);
		CommitReport report = committer(RegionOwners.nobody())
				.commit(region(HOME, hall, resident(HOME, 0, hall), child(HOME, 1, hall)));

		assertEquals(0, report.residentsSeeded());
		assertEquals(0, report.childrenSeeded());
		assertTrue(report.figuresMinted() + report.figuresBorn() > 0,
				"the play path committed nobody at all, so it proves nothing about seeding");
	}

	/**
	 * A founding replayed over a region it already committed writes one membership, not two. The
	 * links merge by the tie rather than appending, and the ids are derived, so this is the same
	 * idempotence every other door has (§S3.5).
	 */
	@Test
	void aReplayedFoundingRecordsOneMembership() {
		SiteId hall = SiteId.of(HOME.id(WORLD_SEED), 0);
		GeneratedRegion region = region(HOME, hall, resident(HOME, 0, hall));

		founding.commit(region);
		founding.commit(region);

		assertEquals(List.of(MOUNTAINHOME), memberships(FigureId.of(HOME.id(WORLD_SEED), 0)));
	}

	/** What the ledger says they belong to. */
	private Optional<EntityId> belongsTo(FigureId person) {
		return ledger.resolve(person)
				.filter(Figure.class::isInstance)
				.map(Figure.class::cast)
				.flatMap(Figure::primaryEntity);
	}

	/** What world history says they belong to — the list the member gate actually reads. */
	private List<EntityId> memberships(FigureId person) {
		return chronicle.state().linksOf(person).stream()
				.filter(link -> link.kind() == EntityLinkKind.MEMBER)
				.map(FigureEntityLink::entity)
				.toList();
	}

	private RegionCommitter committer(RegionOwners owners) {
		ContentLedger content = new ContentLedger(new ContentLedgerData());

		return new RegionCommitter(ledger, chronicle, content,
				new CopyLedger(content, new CopyLedgerData()),
				new ArtifactLedger(new ArtifactLedgerData()),
				new RelationLedger(new RelationLedgerData()),
				new MarriageQueue(new MarriageQueueData()),
				new ConceptionQueue(new ConceptionQueueData()),
				new PregnancyQueue(new PregnancyQueueData()), new ActorRosterData(), pools,
				NotabilityFilter.everyone(), owners);
	}

	private static GeneratedRegion region(RegionPos pos, SiteId site, PendingFigure... people) {
		return new GeneratedRegion(pos, pos.id(WORLD_SEED), true, OptionalInt.empty(),
				List.of(new SiteDraft(site, DWARF, VILLAGERS)), List.of(people));
	}

	/** Somebody drawn out of the settlement's headcount: the profession door (§S3.2). */
	private static PendingFigure resident(RegionPos pos, int ordinal, SiteId home) {
		return new PendingFigure(home, draft(pos, ordinal, Optional.of(home)));
	}

	/** Somebody born there: the birth door (§7.1), which the settlement does not pay for. */
	private static PendingFigure child(RegionPos pos, int ordinal, SiteId home) {
		return PendingFigure.born(home, draft(pos, ordinal, Optional.of(home)));
	}

	private static FigureDraft draft(RegionPos pos, int ordinal, Optional<SiteId> home) {
		return FigureDraft.living(FigureId.of(pos.id(WORLD_SEED), ordinal), NAME, DWARF,
				YEAR - 30, MASON, home, Genome.EMPTY);
	}

	/** One region held and reached, which is what a founding's stamp comes to for its own seat. */
	private static TerritoryStamp.Stamp holding(RegionPos region) {
		return new TerritoryStamp.Stamp(Set.of(region), Set.of(region));
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}
}
