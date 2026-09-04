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
import com.dwarfcraft.sim.figure.Counters;
import com.dwarfcraft.sim.figure.DeathCauses;
import com.dwarfcraft.sim.figure.DeedCounts;
import com.dwarfcraft.sim.figure.Deeds;
import com.dwarfcraft.sim.figure.Descent;
import com.dwarfcraft.sim.figure.ShippedCounters;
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

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;

/**
 * §S7.5: ancestry closes upward from the survivors before anything is minted.
 *
 * <p>The done criterion is the first test here, and it is a property rather than an example: after
 * committing a region full of mostly-forgettable lives, every parent id reachable from every
 * committed living figure resolves to something.
 */
class LineageClosureTest {
	private static final long WORLD_SEED = 0x1234_5678_9ABC_DEF0L;

	private static final RegionPos HOME = new RegionPos(0, 0);
	private static final RegionPos NEIGHBOUR = new RegionPos(1, 0);
	private static final RegionId REGION = HOME.id(WORLD_SEED);
	private static final SiteId SITE = SiteId.of(REGION, 0);

	private static final Identifier DWARF = id("dwarf");
	private static final Identifier MASON = id("mason");

	private static final Name NAME = new Name(id("dwarvish"), id("person"),
			List.of(new Name.Part(id("iron"), id("noun"))));

	private static final int VILLAGERS = 400;

	/** The registry the filter reads. Loaded once: {@code leftATrace} asks per figure. */
	private static final Counters DECLARED = ShippedCounters.load();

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
			new PregnancyQueue(new PregnancyQueueData()), new ActorRosterData(), pools,
			NotabilityFilter.declaredBy(() -> DECLARED), RegionOwners.nobody());

	/**
	 * The pass's web of links, which is where descent is and the only place it is (§5.2). Every
	 * region built here carries it, because the closure and the ancestry check both read it.
	 */
	private final RelationBook descent = new RelationBook();

	/**
	 * Twenty families, six generations deep, of whom only the last generation is alive and nobody
	 * ever did anything worth writing down. Everyone dead and childless is dropped; every ancestor
	 * of a survivor is kept, however far back.
	 */
	@Test
	void noCommittedLivingFigureHasAParentThatResolvesToNothing() {
		Families families = families(20, 6);

		CommitReport report = committer.commit(region(families.everyone()));

		// Per family: the survivor, plus both parents in each of the five generations above them.
		int kept = 20 * (1 + 2 * 5);

		assertEquals(kept, report.figuresMinted(), "an ancestor of a survivor was dropped");
		assertEquals(families.everyone().size() - kept, report.figuresDropped());
		assertEquals(80, report.figuresDropped(), "the batch must contain people who are dropped");

		for (PendingFigure figure : families.everyone()) {
			if (figure.draft().deathYear().isPresent()) {
				continue;
			}

			assertTrue(ledger.resolve(figure.draft().id()).isPresent(),
				"a living figure was not committed at all");

			for (FigureId ancestor : ancestryOf(figure.draft(), families.byId())) {
				assertTrue(ledger.resolve(ancestor).isPresent(),
					"living figure " + figure.draft().id().display() + " descends from "
							+ ancestor.display() + ", which resolves to nothing");
			}
		}
	}

	@Test
	void anAncestorIsKeptEvenThoughNothingAboutThemQualifies() {
		Families families = families(1, 4);
		committer.commit(region(families.everyone()));

		for (PendingFigure figure : families.everyone()) {
			FigureDraft draft = figure.draft();
			boolean survivorOrAncestor = draft.deathYear().isEmpty() || families.hasLivingDescendant(draft);

			assertEquals(survivorOrAncestor, ledger.resolve(draft.id()).isPresent(),
				draft.id().display() + " was kept if and only if it should have been");
		}
	}

	/** A parent recorded by an earlier commit resolves, so their descendant needs nothing further. */
	@Test
	void aParentAlreadyInTheLedgerSatisfiesTheClosure() {
		FigureDraft mother = dead(REGION, 0);
		FigureDraft father = dead(REGION, 1);

		committer.commit(region(List.of(notable(mother), notable(father))));
		assertEquals(2, ledger.size());

		FigureDraft child = descendant(living(REGION, 2), mother.id(), father.id());
		CommitReport second = committer.commit(region(List.of(pending(child))));

		assertEquals(1, second.figuresMinted());
		assertTrue(ledger.resolve(mother.id()).isPresent());
	}

	/**
	 * The pass cannot produce a lineage it does not produce the ancestors for. A parent link is only written
	 * when both parents were figures (§S3.2), so a parent nobody has is a defect in the pass — it
	 * fails loudly, and before anything is installed.
	 *
	 * <p>Read off the region's own links now that descent is nowhere else (§5.2).
	 */
	@Test
	void aLineageThatWouldResolveToNothingIsRefusedAndInstallsNothing() {
		FigureId stranger = FigureId.of(NEIGHBOUR.id(WORLD_SEED), 7);
		FigureDraft orphan = descendant(living(REGION, 0), stranger, FigureId.of(REGION, 1));

		assertThrows(IllegalStateException.class,
			() -> committer.commit(region(List.of(pending(orphan), pending(dead(REGION, 1))))));

		assertEquals(0, ledger.size());
		assertEquals(0, pools.siteCount(), "a refused region established sites on its way out");
	}

	/** The dead unremarkable parent of a dead unremarkable child is dropped with them, not kept. */
	@Test
	void aLineageWithNoSurvivorIsDroppedWholesale() {
		FigureDraft mother = dead(REGION, 0);
		FigureDraft father = dead(REGION, 1);
		FigureDraft child = descendant(dead(REGION, 2), mother.id(), father.id());

		CommitReport report = committer.commit(
			region(List.of(pending(mother), pending(father), pending(child))));

		assertEquals(0, report.figuresMinted());
		assertEquals(3, report.figuresDropped());
		assertEquals(VILLAGERS, pools.population(SITE), "dropping someone must not cost a headcount");
	}

	/**
	 * {@code count} families {@code depth} generations deep, each ending in one living descendant,
	 * plus a handful of forgettable neighbours per family for the filter to drop.
	 */
	private Families families(int count, int depth) {
		List<PendingFigure> everyone = new ArrayList<>();
		Map<FigureId, FigureDraft> byId = new HashMap<>();
		int ordinal = 0;

		for (int family = 0; family < count; family++) {
			FigureId mother = null;
			FigureId father = null;

			for (int generation = 0; generation < depth; generation++) {
				boolean youngest = generation == depth - 1;
				FigureDraft one = base(ordinal++, youngest);
				FigureDraft two = base(ordinal++, false);

				if (mother != null) {
					one = descendant(one, mother, father);
				}

				everyone.add(pending(one));
				everyone.add(pending(two));
				byId.put(one.id(), one);
				byId.put(two.id(), two);

				mother = one.id();
				father = two.id();
			}

			// Neighbours who lived, worked and died in a century nobody watched. Nothing descends
			// from them and nothing points at them, so nothing keeps them.
			for (int forgotten = 0; forgotten < 3; forgotten++) {
				FigureDraft nobody = dead(REGION, ordinal++);
				everyone.add(pending(nobody));
				byId.put(nobody.id(), nobody);
			}
		}

		return new Families(List.copyOf(everyone), Map.copyOf(byId));
	}

	private FigureDraft base(int ordinal, boolean alive) {
		return alive ? living(REGION, ordinal) : dead(REGION, ordinal);
	}

	private GeneratedRegion region(List<PendingFigure> figures) {
		return new GeneratedRegion(HOME, REGION, true, OptionalInt.of(300),
			List.of(new SiteDraft(SITE, DWARF, VILLAGERS)), figures,
			List.of(), List.of(), List.of(), descent.all());
	}

	/**
	 * Every ancestor of {@code draft}, transitively, within the batch that produced it — walked over
	 * the links, because a draft says nothing about who it was born to (§5.2).
	 */
	private Set<FigureId> ancestryOf(FigureDraft draft, Map<FigureId, FigureDraft> byId) {
		Set<FigureId> ancestors = new HashSet<>();
		Deque<FigureDraft> pending = new ArrayDeque<>();
		pending.add(draft);

		while (!pending.isEmpty()) {
			for (FigureId parent : Descent.parents(descent, pending.removeFirst().id())) {
				if (ancestors.add(parent) && byId.containsKey(parent)) {
					pending.add(byId.get(parent));
				}
			}
		}

		return ancestors;
	}

	private static FigureDraft living(RegionId region, int ordinal) {
		return FigureDraft.living(FigureId.of(region, ordinal), NAME, DWARF, 100, MASON,
			Optional.of(SITE), Genome.EMPTY);
	}

	private static FigureDraft dead(RegionId region, int ordinal) {
		return new FigureDraft(FigureId.of(region, ordinal), NAME, DWARF, 100, OptionalInt.of(160),
			Optional.of(DeathCauses.OLD_AGE), MASON, Optional.of(SITE), Optional.empty(),
			DeedCounts.EMPTY, Genome.EMPTY);
	}

	/** The draft unchanged, and its descent written where descent lives (§5.2). */
	private FigureDraft descendant(FigureDraft draft, FigureId mother, FigureId father) {
		Descent.record(descent, draft.id(), mother, father, draft.birthYear());
		return draft;
	}

	private static PendingFigure pending(FigureDraft draft) {
		return new PendingFigure(SITE, draft);
	}

	/** Someone the filter keeps on their own account, so a later batch can descend from them. */
	private static PendingFigure notable(FigureDraft draft) {
		return pending(new FigureDraft(draft.id(), draft.name(), draft.race(), draft.birthYear(),
			draft.deathYear(), draft.deathCause(), draft.profession(), draft.homeSite(),
			draft.primaryEntity(), DeedCounts.of(Deeds.SLEW_BEAST, 1), Genome.EMPTY));
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}

	private class Families {
		private final List<PendingFigure> everyone;
		private final Map<FigureId, FigureDraft> byId;

		private Families(List<PendingFigure> everyone, Map<FigureId, FigureDraft> byId) {
			this.everyone = everyone;
			this.byId = byId;
		}

		private List<PendingFigure> everyone() {
			return everyone;
		}

		private Map<FigureId, FigureDraft> byId() {
			return byId;
		}

		private boolean hasLivingDescendant(FigureDraft ancestor) {
			for (PendingFigure figure : everyone) {
				if (figure.draft().deathYear().isEmpty()
						&& ancestryOf(figure.draft(), byId).contains(ancestor.id())) {
					return true;
				}
			}

			return false;
		}
	}
}
