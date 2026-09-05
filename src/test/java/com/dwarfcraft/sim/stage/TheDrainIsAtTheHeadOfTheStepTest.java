package com.dwarfcraft.sim.stage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.figure.DraftBook;
import com.dwarfcraft.sim.figure.FigureBook;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.figure.FigureView;
import com.dwarfcraft.sim.gene.Genome;
import com.dwarfcraft.sim.harness.TestRaces;
import com.dwarfcraft.sim.history.Chronicle;
import com.dwarfcraft.sim.history.Civilization;
import com.dwarfcraft.sim.history.FigureEntityLink;
import com.dwarfcraft.sim.history.WorldHistory;
import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.EntityId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.GovernmentId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SeatId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.office.Departure;
import com.dwarfcraft.sim.office.Office;
import com.dwarfcraft.sim.office.Offices;
import com.dwarfcraft.sim.office.Opening;
import com.dwarfcraft.sim.office.Polity;
import com.dwarfcraft.sim.office.Seat;
import com.dwarfcraft.sim.office.SeatFill;
import com.dwarfcraft.sim.office.Succession;
import com.dwarfcraft.sim.office.SuccessionPass;
import com.dwarfcraft.sim.race.Races;
import com.dwarfcraft.sim.random.RandomScope;
import com.dwarfcraft.sim.worklist.WorkListScope;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * V3.1's done-criterion (§5, §60.2): <b>a figure dying late in year N has their seat resolved early
 * in year N+1</b>, and the year between is produced by where two calls sit rather than by anything
 * that waits.
 *
 * <p>The assertion is on the year boundary and not on a stage index. That the succession pass is
 * listed above the deaths in {@link AnnualCycle} is not the claim — a build could reorder the list,
 * or move the drain, and still satisfy an ordering assertion while filling the throne in the same
 * breath as burying the king. What is asserted is what a world sees: the seat stands empty for the
 * whole of the year its holder died in, and is filled in the next one.
 *
 * <p><b>And it is asserted twice over, from two entities in two stores.</b> The dead king is his
 * civilization's monarch and his town's mayor; the two seats fall in one death walk and are
 * resolved at two different steps of the following year, through one body. That is F2.4's owed
 * second call, and the shape of the discharge is the point: {@link PerGovernmentStage} has no pass
 * of its own to keep in step with {@link PerCivStage}'s.
 */
class TheDrainIsAtTheHeadOfTheStepTest {
	private static final long SEED = 0x0DEA_D817_5EA7L;

	private static final RegionId REGION = RegionId.of(SEED, 3, -2);
	private static final SiteId HILLOCK = SiteId.of(REGION, 0);

	private static final CivId MOUNTAINHOME = CivId.of(SEED, 0);
	private static final GovernmentId TOWN_HALL = GovernmentId.of(HILLOCK, 0);

	/** Everybody is born in the same year, so the only age that matters is the king's. */
	private static final int BORN = 0;

	private static final FigureId KING = FigureId.of(REGION, 0);

	/**
	 * The year age alone kills the king, as the universal pass derives it (§A7.2). The fixture is
	 * built around it rather than around a year somebody chose: what is under test is a death the
	 * pass decided on, in a year nothing here wrote.
	 */
	private static final int REIGN = NaturalDeath.yearOf(KING, TestRaces.DWARVES, BORN);

	/**
	 * Four dwarves who outlive the king — his two successors, and two citizens who keep the
	 * civilization standing after he dies so that it is on the following year's list at all
	 * (§S3.6.1).
	 *
	 * <p>Chosen by their derived deadline rather than given a later birth year, because a people's
	 * band is what decides when somebody dies here and a fixture that moved a birth year to dodge it
	 * would be tuning the thing under test. The first four ordinals that outlast the king are as
	 * arbitrary as any four and are a function of the seed alone.
	 */
	private static final List<FigureId> OUTLIVERS = outlivers(4);

	private static final FigureId HEIR = OUTLIVERS.get(0);
	private static final FigureId DEPUTY = OUTLIVERS.get(1);
	private static final List<FigureId> CITIZENS = List.of(OUTLIVERS.get(2), OUTLIVERS.get(3));

	private static final Identifier THRONE = dwarfcraft("throne");
	private static final Identifier MAYORALTY = dwarfcraft("mayoralty");

	/** No population threshold on either, so every seat this fixture materialises is active (§8.2). */
	private static final Offices TABLE = Offices.of(Map.of(
			THRONE, new Office(THRONE, Office.MOST_SENIOR, 0),
			MAYORALTY, new Office(MAYORALTY, 40, 0)));

	private static final SeatId THE_THRONE = SeatId.of(MOUNTAINHOME, THRONE, 0);
	private static final SeatId THE_MAYORALTY = SeatId.of(TOWN_HALL, MAYORALTY, 0);

	private static final int A_FULL_TOWN = 20;

	/**
	 * <b>The criterion.</b> The king is seated in both entities, dies of age in the universal pass of
	 * year {@code N} — after that year's steps have already run — and neither seat is filled that
	 * year. Both are filled at the head of their own entity's step in year {@code N + 1}, by the
	 * drain rather than by the residue, because the death is what pushed them.
	 */
	@Test
	void aKingWhoDiesLateInAYearIsSucceededEarlyInTheNext() {
		World world = new World();

		world.runYear(REIGN - 1);

		assertEquals(Optional.of(KING), world.holderOf(THE_THRONE), "the king was never seated, so "
				+ "there is no tenure for the death below to end");
		assertEquals(Optional.of(KING), world.holderOf(THE_MAYORALTY));

		// ---- Year N: he dies, and nothing is filled ----

		world.runYear(REIGN);

		assertTrue(world.isDead(KING), "the fixture's king outlived the year his people's band "
				+ "derives for him, so nothing about an interregnum is under test");

		assertEquals(Optional.empty(), world.holderOf(THE_THRONE),
			"the throne is still held in the year its holder died");
		assertEquals(Optional.empty(), world.holderOf(THE_MAYORALTY));

		assertEquals(Optional.of(KING), world.lastHolderOf(THE_THRONE), "the seat is what persists, "
				+ "and it keeps the man who was carried out of it (§4.3)");
		assertEquals(Optional.of(KING), world.lastHolderOf(THE_MAYORALTY));

		assertEquals(List.of(new Departure(THE_THRONE, KING)), world.queueOf(MOUNTAINHOME),
				"the death enqueued nothing, "
				+ "so next year's drain has nothing to resolve and the seat waits for the residue");
		assertEquals(List.of(new Departure(THE_MAYORALTY, KING)), world.queueOf(TOWN_HALL));

		assertEquals(List.of(), world.fillsIn(REIGN), "a seat was filled in the year its holder "
				+ "died; the interregnum is deleted by filling at the death site, which is the one "
				+ "way this mechanic goes wrong silently (§5)");

		// ---- Year N+1: both are resolved, at the head of their own entity's step ----

		world.runYear(REIGN + 1);

		assertEquals(Optional.of(HEIR), world.holderOf(THE_THRONE));
		assertEquals(Optional.of(DEPUTY), world.holderOf(THE_MAYORALTY));

		assertEquals(List.of(new Filled(THE_THRONE, HEIR, SuccessionPass.Route.DECLARED_RULE),
				new Filled(THE_MAYORALTY, DEPUTY, SuccessionPass.Route.DECLARED_RULE)),
			world.fillsIn(REIGN + 1),
			"the two seats were not resolved by the drain in the year after the death: an entry the "
					+ "death pushed is resolved by the office's declared rule, and a seat reached by "
					+ "the cascade instead is one the queue lost");

		assertEquals(List.of(), world.queueOf(MOUNTAINHOME), "the drain clears its queue (§4.3)");
		assertEquals(List.of(), world.queueOf(TOWN_HALL));
	}

	/**
	 * <b>And the interregnum is one year rather than however long the fixture is run.</b> The same
	 * world with the year after the death never run: the seats stay empty, the queues stay loaded,
	 * and nothing that happened in the year of the death resolved either of them. Asserted because
	 * "filled in year N+1" also passes in a build that fills in year N+5.
	 */
	@Test
	void theSeatStaysEmptyForExactlyTheYearOfTheDeath() {
		World world = new World();

		world.runYear(REIGN - 1);
		world.runYear(REIGN);

		assertTrue(world.isDead(KING));
		assertEquals(List.of(), world.fillsIn(REIGN));

		// Run the year of the death again, as a catch-up would: the queue is still loaded, the drain
		// still runs, and the seat is still filled — because a vacancy is a fact about the seat and
		// the pass is over the year it is handed (§A2). What produces the interregnum is that the
		// step for THIS year had already run when the king died, not that the drain refuses a year.
		world.runYear(REIGN);

		assertEquals(Optional.of(HEIR), world.holderOf(THE_THRONE),
			"a second pass over the same year did not drain the entry the death pushed");
	}

	/**
	 * The second step is the first step. Both stages consume their own list and call one body, and
	 * neither declares a pass, an office table or an arm of its own — which is what F2.4 was owed and
	 * what a second implementation would have failed to stay in step with (§4.1's sort direction is
	 * invisible in the output).
	 */
	@Test
	void bothStepsReachTheSameBody() {
		assertEquals(List.of(com.dwarfcraft.sim.worklist.WorkListKeys.CIV), PerCivStage.consumes());
		assertEquals(List.of(com.dwarfcraft.sim.worklist.WorkListKeys.GOVERNMENT),
			PerGovernmentStage.consumes());

		assertEquals(StagePhase.STEP, new PerCivStage().phase());
		assertEquals(StagePhase.STEP, new PerGovernmentStage().phase());

		assertFalse(AnnualCycle.registry().built().isEmpty());
		assertTrue(AnnualCycle.registry().built().contains(
				com.dwarfcraft.sim.worklist.WorkListKeys.GOVERNMENT.id()),
			"the government list is declared and consumed but nothing builds it, so the second step "
					+ "would iterate an absence rather than an empty list");
	}

	/** One seat changing hands, and which walk produced it. */
	private record Filled(SeatId seat, FigureId taker, SuccessionPass.Route route) {
	}

	/** The world under test: five dwarves, one civilization, one town hall, and a stage machine. */
	private static final class World {
		private final DraftBook people = new DraftBook();
		private final Chronicle chronicle;
		private final Court court = new Court();

		/** Every seat that changed hands, and the year the pass that filled it was running. */
		private final Map<Integer, List<Filled>> fills = new LinkedHashMap<>();

		private World() {
			people.add(draft(KING));
			people.add(draft(HEIR));
			people.add(draft(DEPUTY));

			for (FigureId citizen : CITIZENS) {
				people.add(draft(citizen));
			}

			WorldHistory history = WorldHistory.EMPTY.with(Civilization.founded(MOUNTAINHOME,
					TestRaces.MOUNTAIN, TestRaces.DWARF, name(0), 1));

			// The king belongs to both entities, and that is the walk the death route follows: this
			// tree ships no position link, so the entities asked about a dead figure's seats are the
			// ones they were a member of (§59.7).
			history = history.with(FigureEntityLink.member(KING, MOUNTAINHOME))
					.with(FigureEntityLink.member(KING, TOWN_HALL));

			// The citizens keep the civilization standing after its king dies, so it is on next
			// year's civ list and its step runs at all (§S3.6.1).
			for (FigureId citizen : CITIZENS) {
				history = history.with(FigureEntityLink.member(citizen, MOUNTAINHOME));
			}

			this.chronicle = Chronicle.inMemory(history);
		}

		private void runYear(int year) {
			try (RandomScope root = RandomScope.root(SEED, "global");
					RandomScope yearStream = root.push("year:" + year)) {
				AnnualCycle.machine().runYear(scope(), year, yearStream);
			}
		}

		private boolean isDead(FigureId figure) {
			return people.isDead(figure);
		}

		private Optional<FigureId> holderOf(SeatId seat) {
			return court.seat(seat).flatMap(Seat::current);
		}

		private Optional<FigureId> lastHolderOf(SeatId seat) {
			return court.seat(seat).flatMap(Seat::lastHolder);
		}

		private List<Departure> queueOf(EntityId entity) {
			return court.queueOf(entity);
		}

		private List<Filled> fillsIn(int year) {
			return fills.getOrDefault(year, List.of());
		}

		private WorkListScope scope() {
			return new WorkListScope() {
				@Override
				public String name() {
					return "global";
				}

				@Override
				public Collection<FigureId> figures() {
					return people.figures();
				}

				@Override
				public Collection<SiteId> sites() {
					return List.of(HILLOCK);
				}

				@Override
				public Collection<GovernmentId> governments() {
					return List.of(TOWN_HALL);
				}

				@Override
				public FigureBook book() {
					return people;
				}

				@Override
				public Races races() {
					return TestRaces.PEOPLES;
				}

				@Override
				public Chronicle history() {
					return chronicle;
				}

				@Override
				public Succession succession() {
					return court;
				}
			};
		}

		/**
		 * The two entities that declare offices, their seats between passes, and an arm that seats
		 * the next name on a fixed list.
		 *
		 * <p>The arm is a fixture and says so: the heir search and the cascade are V6's and V7's, and
		 * what is under test here is where the body is called from rather than who it finds. What it
		 * does record is the year the {@link Opening} was built for, which is the pass's year and the
		 * whole of what this test is asserting on.
		 */
		private final class Court implements Succession, SeatFill {
			private final Map<EntityId, List<Identifier>> rosters = Map.of(
					MOUNTAINHOME, List.of(THRONE), TOWN_HALL, List.of(MAYORALTY));

			private final Map<EntityId, List<Seat>> seats = new LinkedHashMap<>();
			private final Map<EntityId, List<Departure>> queues = new LinkedHashMap<>();

			/** Who takes each office, in order. The king first, then whoever succeeds him. */
			private final Map<Identifier, Deque<FigureId>> successors = Map.of(
					THRONE, new ArrayDeque<>(List.of(KING, HEIR)),
					MAYORALTY, new ArrayDeque<>(List.of(KING, DEPUTY)));

			@Override
			public boolean isEmpty() {
				return false;
			}

			@Override
			public Optional<Polity> at(EntityId entity, int year) {
				List<Identifier> roster = rosters.get(entity);

				if (roster == null) {
					return Optional.empty();
				}

				return Optional.of(new Polity(entity, year, roster,
						seats.getOrDefault(entity, List.of()), A_FULL_TOWN, Set.of(),
						queues.getOrDefault(entity, List.of())));
			}

			@Override
			public void store(Polity polity) {
				seats.put(polity.id(), polity.seats());
				queues.put(polity.id(), polity.queue());
			}

			@Override
			public Offices offices() {
				return TABLE;
			}

			@Override
			public SuccessionPass.Figures figures() {
				// The drain's degrade, taken deliberately: nothing here reads a departing holder, so
				// the arm below is handed the same empty input a forgotten figure would give it.
				return figure -> Optional.<FigureView>empty();
			}

			@Override
			public SeatFill arms(net.minecraft.util.RandomSource random) {
				return this;
			}

			@Override
			public Optional<FigureId> byDeclaredRule(Opening opening,
					Optional<FigureView> departing) {
				return take(opening, SuccessionPass.Route.DECLARED_RULE);
			}

			@Override
			public Optional<FigureId> byCascade(Opening opening) {
				return take(opening, SuccessionPass.Route.CASCADE);
			}

			private Optional<FigureId> take(Opening opening, SuccessionPass.Route route) {
				Deque<FigureId> waiting = successors.get(opening.seat().office());

				if (waiting == null || waiting.isEmpty()) {
					return Optional.empty();
				}

				FigureId taker = waiting.poll();

				fills.computeIfAbsent(opening.year(), year -> new ArrayList<>())
						.add(new Filled(opening.seat().id(), taker, route));

				return Optional.of(taker);
			}

			private Optional<Seat> seat(SeatId id) {
				for (List<Seat> held : seats.values()) {
					for (Seat seat : held) {
						if (seat.id().equals(id)) {
							return Optional.of(seat);
						}
					}
				}

				return Optional.empty();
			}

			private List<Departure> queueOf(EntityId entity) {
				return queues.getOrDefault(entity, List.of());
			}
		}
	}

	/** The first {@code many} figure ordinals whose derived deadline falls after the king's. */
	private static List<FigureId> outlivers(int many) {
		List<FigureId> found = new ArrayList<>(many);

		for (int ordinal = 1; found.size() < many; ordinal++) {
			FigureId candidate = FigureId.of(REGION, ordinal);

			if (NaturalDeath.yearOf(candidate, TestRaces.DWARVES, BORN) > REIGN + 1) {
				found.add(candidate);
			}
		}

		return List.copyOf(found);
	}

	private static FigureDraft draft(FigureId id) {
		return FigureDraft.living(id, name(id.hashCode()), TestRaces.DWARF, BORN,
				Identifier.withDefaultNamespace("mason"), Optional.of(HILLOCK), Genome.EMPTY);
	}

	private static Name name(int ordinal) {
		return new Name(dwarfcraft("dwarvish"), dwarfcraft("person"),
				List.of(new Name.Part(dwarfcraft("concept_" + ordinal), dwarfcraft("noun"))));
	}

	private static Identifier dwarfcraft(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}
}
