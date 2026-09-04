package com.dwarfcraft.sim.office;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.dwarfcraft.sim.figure.Figure;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.figure.FigureLedgerData;
import com.dwarfcraft.sim.figure.TombstoneLedgerData;
import com.dwarfcraft.sim.gene.Genome;
import com.dwarfcraft.sim.harness.PooledRegionStorage;
import com.dwarfcraft.sim.harness.TestRaces;
import com.dwarfcraft.sim.history.FigureEntityLink;
import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.population.PopulationPoolData;
import com.dwarfcraft.sim.profession.ProfessionMint;
import com.dwarfcraft.sim.quota.ActorDrafts;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * V4.1's done-criterion (§6, §1.6): the four properties of the heir arm's generational walk.
 *
 * <p>A dead child is consumed and unreachable through a second path. A disqualified child's children
 * are examined and a qualifying child's are not. Children and grandchildren never appear in the same
 * candidate set.
 *
 * <h2>The gate is a test predicate, and that is what makes these assertions mean anything</h2>
 *
 * <p>All four are properties of the <em>walk</em> — of where the stamp goes, where the two branches
 * push, and where the exit sits — and none of them changes if the gate list gains a gate or loses
 * one. Driving them through {@link CandidateGates} would fail a candidate for being nine, for being
 * a stranger, for being a priest or for already outranking the seat, and every assertion below would
 * then hold for either reason: the walk's, or the gate list's. {@link HeirGate} exists so the
 * fixture can refuse exactly the people it names and nobody else — the same seam
 * {@code SeatFill} put between the drain and the arms in V1.3, one layer down.
 *
 * <p>The people are still minted rather than assembled, because liveness is the one thing the walk
 * reads off the record itself and a figure built for the assertion could be dead in a way no mint
 * produces.
 */
class TheHeirWalkTakesOneGenerationAndConsumesTheDeadTest {
	private static final long SEED = 0x4A1_11EE5L;

	private static final RegionId REGION = RegionId.of(SEED, 1, -2);
	private static final SiteId ORIGIN = SiteId.of(REGION, 0);
	private static final CivId MOUNTAINHOME = CivId.of(SEED, 0);

	private static final int BORN = 100;
	private static final int DIED = 240;

	/**
	 * <b>A qualifying child ends the walk where it stands.</b> One of three children passes, and the
	 * answer is that child — with the lineage itself asserting that no child of anybody in that
	 * generation was ever asked for. The descendants of the child who qualified are not weighed
	 * against them, and neither are the descendants of the two who did not.
	 */
	@Test
	void aQualifyingChildEndsTheWalkAndItsOwnChildrenAreNeverExamined() {
		World world = new World();
		FigureId king = world.alive();
		FigureId heir = world.alive();
		FigureId refused = world.refused();
		FigureId alsoRefused = world.refused();

		world.begets(king, heir, refused, alsoRefused);
		world.begets(heir, world.alive());
		world.begets(refused, world.alive());

		assertEquals(List.of(heir), world.gather(king));
		assertEquals(List.of(king), world.asked,
				"the walk gathered a second generation after the first one answered. The exit is the "
						+ "moment the candidate list is non-empty, so the children of the child who "
						+ "qualified are never examined at all (§1.6)");
	}

	/**
	 * <b>And a disqualified child's children are.</b> The same tree with every child refused: the
	 * walk expands exactly the three failures and answers with the grandchild that passes.
	 */
	@Test
	void aDisqualifiedChildsChildrenAreExamined() {
		World world = new World();
		FigureId king = world.refused();
		FigureId son = world.refused();
		FigureId daughter = world.refused();
		FigureId grandchild = world.alive();

		world.begets(king, son, daughter);
		world.begets(son, world.refused());
		world.begets(daughter, grandchild);

		assertEquals(List.of(grandchild), world.gather(king));
		assertEquals(List.of(king, son, daughter), world.asked,
				"the second generation was not gathered off the children who failed the gate list. A "
						+ "failed candidate pushes its own children onto the next generation, which "
						+ "is the whole of how the search descends (§6)");
	}

	/**
	 * <b>Children or grandchildren, never both.</b> One child passes, one is refused, and the
	 * refused one's child would pass — and does not appear. A pool holding both would put a
	 * grandchild in a uniform draw against a living son.
	 */
	@Test
	void childrenAndGrandchildrenNeverShareACandidateSet() {
		World world = new World();
		FigureId king = world.alive();
		FigureId heir = world.alive();
		FigureId refused = world.refused();
		FigureId grandchild = world.alive();

		world.begets(king, heir, refused);
		world.begets(refused, grandchild);

		assertEquals(List.of(heir), world.gather(king));
	}

	/** And when the whole generation fails, the answer is the whole of the next one. */
	@Test
	void aGenerationThatAllFailsAnswersWithEverySurvivingGrandchild() {
		World world = new World();
		FigureId king = world.refused();
		FigureId son = world.refused();
		FigureId daughter = world.refused();
		FigureId first = world.alive();
		FigureId second = world.alive();

		world.begets(king, son, daughter);
		world.begets(son, first);
		world.begets(daughter, second);

		assertEquals(List.of(first, second), world.gather(king),
				"a generation is walked whole before the exit is tested, so two qualifying "
						+ "grandchildren are two candidates and the draw is over both (§10.2)");
	}

	/**
	 * <b>The dead child is consumed.</b> It is stamped before it is asked whether it is alive, so
	 * the second path down to it — its parents are siblings, and both lines reach it — finds it
	 * already spent and does not reconsider it. Measured as the number of times the world was asked
	 * to produce the figure at all: stamping after the liveness test would resolve it twice, and the
	 * walk's answer would depend on how many ways down the tree happen to reach somebody.
	 */
	@Test
	void aDeadChildIsConsumedAndUnreachableThroughASecondPath() {
		World world = new World();
		FigureId king = world.refused();
		FigureId son = world.refused();
		FigureId daughter = world.refused();
		FigureId dead = world.dead();

		world.begets(king, son, daughter);
		world.begets(son, dead);
		world.begets(daughter, dead);

		assertEquals(List.of(), world.gather(king),
				"a dead figure was seated. Liveness is the walk's own test and not a gate (§6.2)");
		assertEquals(1, world.resolutions(dead),
				"the dead child was reached twice. The stamp goes on before the liveness test, so "
						+ "the first path consumes them and every later path finds them spent (§1.6)");
	}

	/**
	 * A dead child contributes nothing, their own children included: the two dispositions are passed
	 * and failed, and the dead reach neither. The line through a predeceased child is cut rather
	 * than walked around — a stated reading of the finding, asserted so that changing it is a
	 * decision rather than a drift.
	 */
	@Test
	void aDeadChildsOwnChildrenAreNotExamined() {
		World world = new World();
		FigureId king = world.refused();
		FigureId dead = world.dead();

		world.begets(king, dead);
		world.begets(dead, world.alive());

		assertEquals(List.of(), world.gather(king));
		assertEquals(List.of(king), world.asked,
				"the walk descended through a dead child. A dead figure is skipped where it stands, "
						+ "not expanded (§1.6)");
	}

	/**
	 * The departing holder is seeded <em>and</em> stamped, so a lineage that loops back to them
	 * terminates here rather than relying on the guard that refuses to write one (§5.2).
	 */
	@Test
	void theDepartingHolderIsStampedWithTheSeed() {
		World world = new World();
		FigureId king = world.alive();
		FigureId child = world.refused();

		world.begets(king, child);
		world.begets(child, king);

		assertEquals(List.of(), world.gather(king),
				"the departing holder was offered their own seat back, or the walk looped");
	}

	/** A holder the world can no longer produce is skipped, which is the drain's degrade (§S2.3). */
	@Test
	void aChildTheWorldCannotProduceIsSkipped() {
		World world = new World();
		FigureId king = world.alive();
		FigureId forgotten = FigureId.of(REGION, 4096);
		FigureId heir = world.alive();

		world.begets(king, forgotten, heir);

		assertEquals(List.of(heir), world.gather(king));
	}

	/** A line that runs out answers empty, which is the fall-through to the by-position arm (§6). */
	@Test
	void aChildlessHolderAnswersEmpty() {
		World world = new World();

		assertEquals(List.of(), world.gather(world.alive()));
		assertEquals(List.of(), HeirArm.gather(FigureId.of(REGION, 1), figure -> Optional.empty(),
				Lineage.none(), candidate -> true));
	}

	/**
	 * The tree, the ledger and both seams. People are minted; who is refused is named by the fixture
	 * and read by nothing but {@link HeirGate}, so every assertion above is about the walk.
	 */
	private final class World implements Candidates, Lineage {
		private static final Name NAME = new Name(dwarfcraft("dwarvish"), dwarfcraft("person"),
				List.of(new Name.Part(dwarfcraft("iron"), dwarfcraft("noun"))));

		private final PopulationPoolData pools = new PopulationPoolData();
		private final FigureLedger figures;
		private final Map<FigureId, Candidate> known = new HashMap<>();
		private final Map<FigureId, List<FigureId>> children = new HashMap<>();
		private final Map<FigureId, Integer> resolutions = new HashMap<>();
		private final Set<FigureId> refused = new LinkedHashSet<>();

		/** Whose children were gathered, in order — how "never examined" is asserted. */
		private final List<FigureId> asked = new ArrayList<>();

		private int minted;

		private World() {
			pools.establish(ORIGIN, TestRaces.DWARF, 4096);
			figures = new FigureLedger(new FigureLedgerData(), new TombstoneLedgerData(),
					new PooledRegionStorage(pools));
		}

		@Override
		public Optional<Candidate> at(FigureId figure) {
			resolutions.merge(figure, 1, Integer::sum);
			return Optional.ofNullable(known.get(figure));
		}

		@Override
		public List<FigureId> childrenOf(FigureId figure) {
			asked.add(figure);
			return children.getOrDefault(figure, List.of());
		}

		private List<FigureId> gather(FigureId departing) {
			return HeirArm.gather(departing, this, this, candidate -> !refused.contains(candidate.id()));
		}

		private void begets(FigureId parent, FigureId... born) {
			children.put(parent, List.of(born));
		}

		private int resolutions(FigureId figure) {
			return resolutions.getOrDefault(figure, 0);
		}

		/** Somebody the fixture's gate admits. */
		private FigureId alive() {
			return mint(FigureDraft.living(next(), NAME, TestRaces.DWARF, BORN,
					ActorDrafts.UNEXPLAINED, Optional.of(ORIGIN), Genome.EMPTY));
		}

		/** Somebody the fixture's gate refuses, for no reason the gate list would recognise. */
		private FigureId refused() {
			FigureId figure = alive();
			refused.add(figure);
			return figure;
		}

		private FigureId dead() {
			return mint(FigureDraft.living(next(), NAME, TestRaces.DWARF, BORN,
					ActorDrafts.UNEXPLAINED, Optional.of(ORIGIN), Genome.EMPTY)
					.died(DIED, dwarfcraft("old_age")));
		}

		private FigureId mint(FigureDraft draft) {
			Figure figure = new ProfessionMint(figures).professionTaken(ORIGIN, draft);
			known.put(figure.id(),
					new Candidate(figure, List.of(FigureEntityLink.member(figure.id(), MOUNTAINHOME))));
			return figure.id();
		}

		private FigureId next() {
			return FigureId.of(REGION, minted++);
		}
	}

	private static Identifier dwarfcraft(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}
}
