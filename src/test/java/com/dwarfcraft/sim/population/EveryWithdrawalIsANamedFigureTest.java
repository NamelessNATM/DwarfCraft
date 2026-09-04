package com.dwarfcraft.sim.population;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.artifact.ArtifactLedger;
import com.dwarfcraft.sim.artifact.ArtifactLedgerData;
import com.dwarfcraft.sim.actor.ActorRosterData;
import com.dwarfcraft.sim.birth.BirthMint;
import com.dwarfcraft.sim.birth.ConceptionQueue;
import com.dwarfcraft.sim.birth.ConceptionQueueData;
import com.dwarfcraft.sim.birth.PregnancyQueue;
import com.dwarfcraft.sim.birth.PregnancyQueueData;
import com.dwarfcraft.sim.figure.Counters;
import com.dwarfcraft.sim.figure.DeedCounts;
import com.dwarfcraft.sim.figure.DeathCauses;
import com.dwarfcraft.sim.figure.Figure;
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
import com.dwarfcraft.sim.marriage.MarriageQueue;
import com.dwarfcraft.sim.marriage.MarriageQueueData;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.profession.ProfessionMint;
import com.dwarfcraft.sim.quota.QuotaMint;
import com.dwarfcraft.sim.region.GeneratedRegion;
import com.dwarfcraft.sim.region.RegionCommitter;
import com.dwarfcraft.sim.region.RegionOwners;
import com.dwarfcraft.sim.region.NotabilityFilter;
import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.region.SiteDraft;
import com.dwarfcraft.sim.work.ContentLedger;
import com.dwarfcraft.sim.work.ContentLedgerData;
import com.dwarfcraft.sim.work.CopyLedger;
import com.dwarfcraft.sim.work.CopyLedgerData;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * F1.3's other guard: <b>every headcount decrement is paired with a live named agent</b> (§59.5).
 *
 * <p>Named figures are <em>withdrawals</em> from the scalar, which is the accounting DF's
 * {@code create_nemesis} uses and the reason nothing has to exist before someone looks at it. The
 * asymmetric half is what this exists for: a decrement with no figure behind it is a settlement
 * quietly losing people, which presents downstream as spurious extinction and gets debugged in the
 * dissolution system rather than here.
 *
 * <p><b>So the pair is asserted, not the decrement.</b> "The pool went down by one" is true of the
 * defect as well as of the mechanism. What separates them is that a figure came out, so every
 * assertion below reads both tiers at once — and the two doors that debit <em>nothing</em> are
 * asserted alongside, because a mechanism that only ever took would be equally wrong.
 */
class EveryWithdrawalIsANamedFigureTest {
	private static final long WORLD_SEED = 0x0F1_3000_0000_0002L;
	private static final RegionPos HOME = new RegionPos(0, 0);
	private static final RegionId REGION = HOME.id(WORLD_SEED);
	private static final SiteId HALL = SiteId.of(REGION, 0);
	private static final SiteId HAMLET = SiteId.of(REGION, 1);

	private static final Identifier DWARF = id("dwarf");
	private static final Identifier HUMAN = id("human");
	private static final Identifier MASON = id("mason");

	private static final Name NAME = new Name(id("dwarvish"), id("person"),
			List.of(new Name.Part(id("iron"), id("noun"))));

	private static final int VILLAGERS = 60;

	private static final Counters DECLARED = ShippedCounters.load();

	private final PopulationPoolData pools = new PopulationPoolData();
	private final FigureLedger ledger = new FigureLedger(new FigureLedgerData(),
			new TombstoneLedgerData(), new PooledRegionStorage(pools));

	/**
	 * The mechanism itself, at the door that uses it: one person leaves the scalar and one person
	 * appears in the ledger, in the same act. Neither tier is asserted alone.
	 */
	@Test
	void aWithdrawalAndTheFigureItPaidForArriveTogether() {
		pools.establish(HALL, DWARF, 10);

		Figure minted = new ProfessionMint(ledger).professionTaken(HALL, draft(0));

		assertEquals(9, pools.population(HALL), "the withdrawal");
		assertEquals(1, pools.withdrawn(HALL));
		assertTrue(ledger.isRecorded(minted.id()), "the agent it paid for is not in the ledger");
		assertEquals(1, ledger.size());
		assertEquals(10, pools.base(HALL), "a withdrawal does not move what a site was founded to hold");
	}

	/**
	 * A child was never in the headcount, so nobody is taken for one (§7.1). This is the case that
	 * makes the scalar a <em>roster ceiling</em> rather than a population: if births debited, a
	 * settlement would delete a stranger every time a couple had a child.
	 */
	@Test
	void aBirthTakesNobodyOutOfTheHeadcount() {
		pools.establish(HALL, DWARF, 10);

		new BirthMint(ledger, Chronicle.inMemory(WorldHistory.EMPTY)).born(draft(1));

		assertEquals(10, pools.population(HALL));
		assertEquals(0, pools.withdrawn(HALL));
		assertEquals(1, ledger.size(), "the child exists; nobody paid for them");
	}

	/** And a beast came out of the wilds, which is not a place this world counts (§A6.5). */
	@Test
	void aBeastTakesNobodyOutOfTheHeadcount() {
		pools.establish(HALL, DWARF, 10);

		new QuotaMint(ledger).rousedFromTheWilds(FigureDraft.living(FigureId.of(REGION, 2), NAME,
				DWARF, 100, MASON, Optional.empty(), Genome.EMPTY));

		assertEquals(10, pools.population(HALL));
		assertEquals(1, ledger.size());
	}

	/**
	 * The whole-world form, at the one door that founds settlements and records people together.
	 * After a commit, <b>every settlement's shortfall equals the figures that came out of it</b> —
	 * per site rather than in total, because a total conserves across two sites that each got the
	 * other's debit.
	 */
	@Test
	void everySettlementIsShortExactlyThePeopleItNamed() {
		List<GeneratedRegion.PendingFigure> pending = new ArrayList<>();

		for (int i = 0; i < 7; i++) {
			pending.add(new GeneratedRegion.PendingFigure(HALL, draft(i)));
		}

		for (int i = 7; i < 10; i++) {
			pending.add(new GeneratedRegion.PendingFigure(HAMLET,
					FigureDraft.living(FigureId.of(REGION, i), NAME, HUMAN, 100, MASON,
							Optional.of(HAMLET), Genome.EMPTY)));
		}

		committer().commit(new GeneratedRegion(HOME, REGION, true, OptionalInt.of(300),
				List.of(new SiteDraft(HALL, DWARF, VILLAGERS), new SiteDraft(HAMLET, HUMAN, VILLAGERS)),
				pending));

		assertEquals(7, pools.withdrawn(HALL));
		assertEquals(3, pools.withdrawn(HAMLET));
		assertEquals(10, ledger.size(), "every withdrawal is a figure and every figure a withdrawal");

		for (GeneratedRegion.PendingFigure figure : pending) {
			assertTrue(ledger.isRecorded(figure.draft().id()),
					figure.draft().id().display() + " was withdrawn from a settlement and is in no "
							+ "ledger; the headcount paid for nobody");
		}
	}

	/**
	 * And the dropped are not withdrawals. §S7.6's people — simulated, unremarkable, never recorded
	 * — stay in the scalar, so a pass that walks a thousand lives and keeps two costs the settlement
	 * two people rather than a thousand. That is the property that makes the anonymous layer worth
	 * having at all.
	 */
	@Test
	void nobodyIsTakenForAPersonTheWorldDidNotKeep() {
		List<GeneratedRegion.PendingFigure> pending = new ArrayList<>();
		pending.add(new GeneratedRegion.PendingFigure(HALL, draft(0)));

		for (int i = 1; i < 40; i++) {
			pending.add(new GeneratedRegion.PendingFigure(HALL,
					new FigureDraft(FigureId.of(REGION, i), NAME, DWARF, 100, OptionalInt.of(150),
							Optional.of(DeathCauses.OLD_AGE), MASON, Optional.of(HALL),
							Optional.empty(), DeedCounts.EMPTY, Genome.EMPTY)));
		}

		committer().commit(new GeneratedRegion(HOME, REGION, true, OptionalInt.of(300),
				List.of(new SiteDraft(HALL, DWARF, VILLAGERS)), pending));

		assertEquals(1, ledger.size(), "the thirty-nine who left no trace were kept");
		assertEquals(1, pools.withdrawn(HALL),
				"the settlement paid for people it never named; only the kept one is a withdrawal "
						+ "(§S7.6)");
	}

	private RegionCommitter committer() {
		ContentLedger content = new ContentLedger(new ContentLedgerData());

		return new RegionCommitter(ledger,
			Chronicle.inMemory(WorldHistory.EMPTY), content,
				new CopyLedger(content, new CopyLedgerData()),
				new ArtifactLedger(new ArtifactLedgerData()),
				new RelationLedger(new RelationLedgerData()),
				new MarriageQueue(new MarriageQueueData()),
				new ConceptionQueue(new ConceptionQueueData()),
				new PregnancyQueue(new PregnancyQueueData()), new ActorRosterData(), pools,
				NotabilityFilter.declaredBy(() -> DECLARED), RegionOwners.nobody());
	}

	private static FigureDraft draft(int ordinal) {
		return FigureDraft.living(FigureId.of(REGION, ordinal), NAME, DWARF, 100, MASON,
				Optional.of(HALL), Genome.EMPTY);
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}
}
