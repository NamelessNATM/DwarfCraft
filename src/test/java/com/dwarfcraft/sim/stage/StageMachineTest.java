package com.dwarfcraft.sim.stage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.actor.ActorCategories;
import com.dwarfcraft.sim.actor.ActorRoster;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.random.RandomScope;
import com.dwarfcraft.sim.worklist.WorkListKey;
import com.dwarfcraft.sim.worklist.WorkListKeys;
import com.dwarfcraft.sim.worklist.WorkListProducer;
import com.dwarfcraft.sim.worklist.WorkListRegistry;
import com.dwarfcraft.sim.worklist.WorkListScope;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * §A4: the shipped stages in five phases, run in order, with the deferred ones declared as no-ops
 * and the year closed last.
 */
class StageMachineTest {
	private static final long SEED = 0x1234_5678_9ABC_DEF0L;
	private static final RegionId REGION = RegionId.of(SEED, 3, -2);

	private static final List<FigureId> FIGURES = List.of(
			FigureId.of(REGION, 0), FigureId.of(REGION, 1), FigureId.of(REGION, 2),
			FigureId.of(REGION, 3), FigureId.of(REGION, 4), FigureId.of(REGION, 5));

	private static final List<SiteId> SITES = List.of(SiteId.of(REGION, 0), SiteId.of(REGION, 1));

	@Test
	void theShippedMachineIsTwentyStagesInFivePhases() {
		StageMachine machine = AnnualCycle.machine();

		assertEquals(20, machine.stages().size());

		assertEquals(List.of("build_entity_lists", "build_actor_lists", "shuffle", "quota_top_up",
				"per_civ", "per_government", "per_site", "composition", "proposal", "finalisation",
				"birth_sweep", "conception", "birth", "per_religion", "actor_step",
				"aging_and_death", "widowhood", "dissolution", "validate", "advance_year"),
			machine.stages().stream().map(Stage::name).toList());

		assertEquals(Set.of(StagePhase.values()),
			Set.copyOf(machine.stages().stream().map(Stage::phase).toList()),
			"a phase of the year has no stage in it");
	}

	/** §A4.1: a slot with no system behind it exists and runs, rather than being left out. */
	@Test
	void theDeferredStagesAreDeclaredAndRunAsNoOps() {
		List<Stage> deferred = AnnualCycle.machine().stages().stream()
				.filter(stage -> stage instanceof DeferredStage)
				.toList();

		// per_civ left this list when the succession pass arrived at the head of it (V3.1); the
		// name did not, which is what kept every existing world's streams where they were (§S5.3).
		assertEquals(List.of("per_religion"), deferred.stream().map(Stage::name).toList());

		for (Stage stage : deferred) {
			assertFalse(((DeferredStage) stage).pending().isBlank(),
				stage.name() + " does not say what will fill it");
		}

		// And they run: a skipped no-op and a declared no-op are different facts (§A4.3).
		assertTrue(run(AnnualCycle.machine(), scope(ActorRoster.EMPTY), 1102).ran()
				.containsAll(deferred.stream().map(Stage::name).toList()));
	}

	@Test
	void stagesRunInTheOrderTheyWereDeclared() {
		List<String> order = new ArrayList<>();

		StageMachine machine = StageMachine.of(
				stage("first", StagePhase.BUILD, context -> order.add("first")),
				stage("second", StagePhase.STEP, context -> order.add("second")),
				stage("third", StagePhase.CLOSE, context -> order.add("third")),
				new AdvanceYearStage());

		run(machine, scope(ActorRoster.EMPTY), 1102);

		assertEquals(List.of("first", "second", "third"), order);
	}

	/** The phases are the shape of the year, not a label: a step stage before a build one is a bug. */
	@Test
	void aStageOutOfPhaseOrderIsRefused() {
		assertThrows(IllegalArgumentException.class, () -> StageMachine.of(
			stage("acts", StagePhase.STEP, context -> {}),
			stage("builds", StagePhase.BUILD, context -> {}),
			new AdvanceYearStage()));
	}

	@Test
	void twoStagesCannotShareAName() {
		assertThrows(IllegalArgumentException.class, () -> StageMachine.of(
			stage("census", StagePhase.BUILD, context -> {}),
			stage("census", StagePhase.STEP, context -> {}),
			new AdvanceYearStage()));
	}

	/** §A4.2: a machine that never closes the year would leave the scope owing a year it lived. */
	@Test
	void aMachineThatNeverAdvancesTheYearIsRefused() {
		assertThrows(IllegalArgumentException.class,
			() -> StageMachine.of(stage("acts", StagePhase.STEP, context -> {})));
	}

	@Test
	void theYearIsAdvancedOnceAndTheStageThatDoesItRunsLast() {
		List<String> order = new ArrayList<>();

		StageMachine machine = StageMachine.of(
				stage("acts", StagePhase.STEP, context -> order.add("acts")),
				new AdvanceYearStage(),
				stage("after", StagePhase.CLOSE, context -> {
					order.add("after");
					assertThrows(IllegalStateException.class, context::advanceYear,
						"the year was advanced twice in one pass");
				}));

		run(machine, scope(ActorRoster.EMPTY), 1102);

		assertEquals(List.of("acts", "after"), order);
	}

	/** §A4.3: a stage declares how often it runs, and the machine skips it in between. */
	@Test
	void aStageOnACadenceRunsOnlyWhenItIsDue() {
		List<Integer> ran = new ArrayList<>();

		Stage decennial = new Stage() {
			@Override
			public String name() {
				return "decennial";
			}

			@Override
			public StagePhase phase() {
				return StagePhase.STEP;
			}

			@Override
			public StageCadence cadence() {
				return StageCadence.every(10);
			}

			@Override
			public void run(StageContext context) {
				ran.add(context.year());
			}
		};

		StageMachine machine = StageMachine.of(decennial, new AdvanceYearStage());

		for (int year = 300; year <= 320; year++) {
			StageMachine.PassReport report = run(machine, scope(ActorRoster.EMPTY), year);

			assertEquals(year % 10 == 0 ? List.of() : List.of("decennial"), report.skipped());
		}

		assertEquals(List.of(300, 310, 320), ran);
	}

	/** A skipped stage does not skip the year: every pass still closes (§A4.2). */
	@Test
	void aCadenceNeverSkipsTheYearItself() {
		StageMachine machine = AnnualCycle.machine();

		for (int year = 1100; year <= 1105; year++) {
			assertEquals(year, run(machine, scope(ActorRoster.EMPTY), year).year());
		}
	}

	/** The build phase fills the lists the later phases read (§A3, §A4). */
	@Test
	void theBuildPhaseFillsTheListsTheLaterStagesRead() {
		ActorRoster roster = ActorRoster.EMPTY
				.with(FIGURES.get(0), ActorCategories.BEAST, 10)
				.with(FIGURES.get(1), ActorCategories.PLOTTER, 10);

		List<String> seen = new ArrayList<>();

		StageMachine machine = machineWith(stage("reader", StagePhase.STEP, context -> {
			seen.add("beasts=" + context.lists().get(WorkListKeys.BEAST).members());
			seen.add("sites=" + context.lists().get(WorkListKeys.SITE).size());
		}));

		run(machine, scope(roster), 40);

		assertEquals(List.of("beasts=[" + FIGURES.get(0) + "]", "sites=2"), seen);
	}

	/** And a stage that asks before the build phase is told so rather than handed an empty list. */
	@Test
	void aListReadBeforeItIsBuiltIsARefusal() {
		StageMachine machine = StageMachine.of(
				stage("early", StagePhase.BUILD,
					context -> context.lists().get(WorkListKeys.SITE)),
				new AdvanceYearStage());

		assertThrows(IllegalArgumentException.class, () -> run(machine, scope(ActorRoster.EMPTY), 40));
	}

	/** §A5: the lists are shuffled, and the shuffle is a pure function of scope, year and stage. */
	@Test
	void everyListIsShuffledAndTheShuffleIsReproducible() {
		ActorRoster roster = rosterOfEveryone();

		List<FigureId> once = civActorsSeenBy(roster, 40);
		List<FigureId> again = civActorsSeenBy(roster, 40);
		List<FigureId> nextYear = civActorsSeenBy(roster, 41);

		assertEquals(once, again, "the same scope and year shuffled differently");
		assertEquals(Set.copyOf(once), Set.copyOf(nextYear), "the shuffle changed who is on the list");
		assertNotEquals(FIGURES, once, "the list came back in mint order; nothing shuffled it");
		assertNotEquals(once, nextYear, "two years drew the same order; they share a stream");
	}

	/** §A8.3: the pass asserts its own invariants before the year closes. */
	@Test
	void validationCatchesAFigureOnTwoActorLists() {
		FigureId doubled = FIGURES.get(0);

		WorkListRegistry registry = WorkListRegistry.builder()
				.produce(fixed(WorkListKeys.BEAST, List.of(doubled)))
				.produce(fixed(WorkListKeys.CIV_ACTOR, List.of(doubled)))
				.consume(com.dwarfcraft.sim.worklist.WorkListConsumer.of("validate",
						WorkListKeys.BEAST, WorkListKeys.CIV_ACTOR))
				.build();

		StageMachine machine = StageMachine.of(
				new BuildListsStage("build_actor_lists", registry,
						List.<WorkListKey<?>>of(WorkListKeys.BEAST, WorkListKeys.CIV_ACTOR)),
				new ValidateStage(),
				new AdvanceYearStage());

		IllegalStateException failure = assertThrows(IllegalStateException.class,
			() -> run(machine, scope(ActorRoster.EMPTY), 40));

		assertTrue(failure.getMessage().contains(doubled.display()));
	}

	@Test
	void validationCatchesAnActorTheScopeCannotSee() {
		FigureId elsewhere = FigureId.of(RegionId.of(SEED, 40, 40), 0);

		WorkListRegistry registry = WorkListRegistry.builder()
				.produce(fixed(WorkListKeys.BEAST, List.of(elsewhere)))
				.consume(com.dwarfcraft.sim.worklist.WorkListConsumer.of("validate", WorkListKeys.BEAST))
				.build();

		StageMachine machine = StageMachine.of(
				new BuildListsStage("build_actor_lists", registry,
						List.<WorkListKey<?>>of(WorkListKeys.BEAST)),
				new ValidateStage(),
				new AdvanceYearStage());

		assertThrows(IllegalStateException.class, () -> run(machine, scope(ActorRoster.EMPTY), 40));
	}

	/** Fail loudly: a broken year surfaces, it does not become a quiet gap in the record. */
	@Test
	void aStageThatThrowsFailsThePass() {
		StageMachine machine = StageMachine.of(
				stage("broken", StagePhase.STEP, context -> {
					throw new IllegalStateException("no");
				}),
				new AdvanceYearStage());

		assertThrows(IllegalStateException.class, () -> run(machine, scope(ActorRoster.EMPTY), 40));
	}

	/** §S5.3 at stage granularity: adding a stage must not re-roll the ones already there. */
	@Test
	void addingAStageDoesNotChangeWhatTheOthersRoll() {
		List<Integer> alone = new ArrayList<>();
		List<Integer> beside = new ArrayList<>();
		List<Integer> added = new ArrayList<>();

		run(StageMachine.of(roller("census", alone), new AdvanceYearStage()),
			scope(ActorRoster.EMPTY), 40);
		run(StageMachine.of(roller("census", beside), roller("wars", added), new AdvanceYearStage()),
			scope(ActorRoster.EMPTY), 40);

		assertEquals(alone, beside);
		assertNotEquals(beside, added, "two stages in one year drew from the same stream");
	}

	private static List<FigureId> civActorsSeenBy(ActorRoster roster, int year) {
		List<FigureId> seen = new ArrayList<>();

		run(machineWith(stage("reader", StagePhase.STEP,
				context -> seen.addAll(context.lists().get(WorkListKeys.CIV_ACTOR).members()))),
			scope(roster), year);

		return seen;
	}

	private static ActorRoster rosterOfEveryone() {
		ActorRoster roster = ActorRoster.EMPTY;

		for (FigureId figure : FIGURES) {
			roster = roster.with(figure, ActorCategories.CIV_ACTOR, 1);
		}

		return roster;
	}

	/** The shipped build and close stages, with one stage of the caller's between them. */
	private static StageMachine machineWith(Stage inserted) {
		WorkListRegistry registry = AnnualCycle.registry();
		List<Stage> stages = new ArrayList<>();

		for (Stage stage : AnnualCycle.machine(registry).stages()) {
			if (stage.phase() == StagePhase.STEP && stages.stream()
					.noneMatch(existing -> existing.name().equals(inserted.name()))) {
				stages.add(inserted);
			}

			stages.add(stage);
		}

		return StageMachine.of(stages);
	}

	private static StageMachine.PassReport run(StageMachine machine, WorkListScope scope, int year) {
		try (RandomScope root = RandomScope.root(SEED, scope.name());
				RandomScope yearStream = root.push("year:" + year)) {
			return machine.runYear(scope, year, yearStream);
		}
	}

	private static WorkListScope scope(ActorRoster actors) {
		return WorkListScope.of("region:3,-2", FIGURES, SITES, actors);
	}

	private static Stage stage(String name, StagePhase phase, Consumer<StageContext> body) {
		return new Stage() {
			@Override
			public String name() {
				return name;
			}

			@Override
			public StagePhase phase() {
				return phase;
			}

			@Override
			public void run(StageContext context) {
				body.accept(context);
			}
		};
	}

	private static Stage roller(String name, List<Integer> draws) {
		return stage(name, StagePhase.STEP,
			context -> draws.add(context.random().nextInt(Integer.MAX_VALUE)));
	}

	private static <T> WorkListProducer<T> fixed(WorkListKey<T> key, List<T> members) {
		return new WorkListProducer<>() {
			@Override
			public WorkListKey<T> produces() {
				return key;
			}

			@Override
			public Collection<T> produce(WorkListScope scope, int year) {
				return members;
			}
		};
	}
}
