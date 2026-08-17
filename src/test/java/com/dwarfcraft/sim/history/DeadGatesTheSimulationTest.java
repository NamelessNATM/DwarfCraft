package com.dwarfcraft.sim.history;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.actor.ActorRoster;
import com.dwarfcraft.sim.ethics.Cultures;
import com.dwarfcraft.sim.ethics.EthicLayer;
import com.dwarfcraft.sim.ethics.EthicShift;
import com.dwarfcraft.sim.ethics.EthicTier;
import com.dwarfcraft.sim.harness.TestRaces;
import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.WarId;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.random.RandomScope;
import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.stage.AdvanceYearStage;
import com.dwarfcraft.sim.stage.AnnualCycle;
import com.dwarfcraft.sim.stage.BuildListsStage;
import com.dwarfcraft.sim.stage.StageMachine;
import com.dwarfcraft.sim.stage.ValidateStage;
import com.dwarfcraft.sim.worklist.WorkListConsumer;
import com.dwarfcraft.sim.worklist.WorkListKey;
import com.dwarfcraft.sim.worklist.WorkListKeys;
import com.dwarfcraft.sim.worklist.WorkListProducer;
import com.dwarfcraft.sim.worklist.WorkListRegistry;
import com.dwarfcraft.sim.worklist.WorkListScope;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * §S3.6.1a: dead gates the simulation, everywhere — audited against the surface that exists.
 *
 * <h2>What the audit found, and how big it is</h2>
 *
 * <p>DF tests a dead flag at 62 sites across 43 functions. <b>The counterpart surface here is
 * fourteen sites</b>, and the number is the finding rather than a preamble to it: a cross-cutting
 * audit that turns up two sites has not been done, and one that turns up sixty is auditing a
 * different world. Fourteen is what a tree with one entity kind, no site governments (§5 is out of
 * reach at T3.1b) and none of DF's eight live clocks has to gate. The three parts:
 *
 * <ul>
 * <li><b>Four iterate, and need no gate at all.</b> {@link CivListProducer#produce} (the build,
 *     which is also the filter every pass below it inherits), {@code ActorStepStage.drift} (the
 *     step), {@code ValidateStage.checkCivilizations} (the close), and the declared-empty
 *     {@code per_civ} economy-sweep slot, which steps nothing. Asserted here rather than assumed,
 *     which is the whole instruction: the tombstone doing the work is a property to be checked, not
 *     a reason to skip checking.
 * <li><b>Five resolve by id in a year, and carry DF's flag test as a resolve-and-check.</b>
 *     {@link WorldHistory#rulerOf}, {@link WorldHistory#holderOf}, {@link WorldHistory#officesOf}
 *     and {@link WorldHistory#atWar} return at the head; {@link WorldHistory#officesHeldBy}
 *     continues the loop. Both are DF's arms, in DF's polarity.
 *     {@link #everyDatedByIdQueryOnTheHistoryIsGated()} finds the head-returning four reflectively
 *     rather than by a list, so a fifth added later is audited on the commit that adds it.
 * <li><b>Five resolve by id and are deliberately ungated</b>, each for a reason that would make the
 *     gate a defect. {@link WorldHistory#civilization} is the tombstone read itself (§S3.6.3 — a
 *     tombstone that read as a missing entity turns every skip site into an error path);
 *     {@link WorldHistory#lineOf} is a line of succession rather than a point in time, so there is
 *     no year to test; {@code ValidateStage.civilizationOf} has to see fallen civilizations or the
 *     span checks it backs would stop checking the spans that ended; {@link CivEntityValues#valuesOf}
 *     derives a block that is a function of the id and of nothing else (§S3.1.2), so gating it on
 *     "stands now" would be the current-value path §A8.1 removes; and {@code /dwarfcraft region}
 *     names a claimant from its record, which is the readability a tombstone exists to keep.
 * </ul>
 *
 * <p>{@link WorldHistory#stoodIn} is not on that list because it is the gate — DF's flag test with
 * the flag replaced by a span, which is the same substitution §A8.1 makes everywhere else. A flag
 * answers about now; a span answers about the year it is asked, so a region catching up at year 40
 * and global history at 300 disagree about exactly the civilizations that fell in between.
 *
 * <p><b>What was audited and is not a site:</b> the stores keyed by {@code CivId} — {@code
 * Territory}, {@code Frontier}, {@code CultureBook}, {@code ArtifactLedger}'s claims. They hold no
 * dated question, so there is nothing in them for a gate to test; a fallen civilization's claim is
 * the same historical fact after the fall as before it, which is the append-only posture §S3.4
 * already commits to.
 *
 * <h2>Nothing can be dead yet, and that is the correct order</h2>
 *
 * <p>Phase 4 builds dissolution; this is the guard written before the thing it guards. So every
 * assertion below runs against a fixture — a civilization given a fall date by hand — and none of
 * them is evidence about a civilization the simulation dissolved on its own. <b>That check is owed
 * at T4.1</b> and is not discharged here.
 */
class DeadGatesTheSimulationTest {
	private static final long SEED = 0x0DEA_D0DE_ADD0_DEADL;
	private static final RegionId REGION = RegionId.of(SEED, 0, 0);

	private static final CivId MOUNTAINHOME = CivId.of(SEED, 0);

	/** Founded in year 20, fallen in 120. Everything below asks about it in year 300. */
	private static final CivId THE_LOWLANDS = CivId.of(SEED, 1);

	private static final FigureId KING = FigureId.of(REGION, 0);
	private static final FigureId HAMMERER = FigureId.of(REGION, 1);

	/**
	 * The standing civilization's king, and he is load-bearing rather than decoration: a civilization
	 * whose record names nobody has run out of people by §S3.6.1's reading, so without him the control
	 * below dissolves in the first year it is stepped and every absence this class asserts stops
	 * meaning anything.
	 */
	private static final FigureId MOUNTAIN_KING = FigureId.of(REGION, 2);
	private static final WarId THE_WAR = WarId.of(SEED, 0);

	private static final Identifier THRONE = id("monarch");

	private static final int FALL = 120;
	private static final int NOW = 300;

	private static final Name NAME = new Name(id("dwarvish"), id("person"),
			List.of(new Name.Part(id("iron"), id("noun"))));

	/**
	 * A world holding one standing civilization and one fallen one — and the fallen one's reign,
	 * office and war are all left <b>open</b>, running past the fall.
	 *
	 * <p>That is deliberate and it is the only fixture that can tell a gate from an accident. A
	 * dissolution that also closed every span would answer "nothing" to every dated query whether or
	 * not a gate existed, and the test would pass on a tree with no gate in it. Left open, the
	 * ungated answer is a king still reigning, a hammerer still seated and a war still running in a
	 * civilization that ended a hundred and eighty years ago — so every empty answer below is the
	 * gate, and nothing else.
	 *
	 * <p>It is also state {@link ValidateStage} refuses to let a year close on, which is asserted
	 * separately: the gate and the guard are two defences and this fixture is what distinguishes
	 * them.
	 */
	private static final WorldHistory WORLD = WorldHistory.EMPTY
			.with(Civilization.founded(MOUNTAINHOME, TestRaces.MOUNTAIN, TestRaces.DWARF, NAME,
					new RegionPos(0, 0), 12))
			.with(Civilization.founded(THE_LOWLANDS, TestRaces.MOUNTAIN, TestRaces.DWARF, NAME,
					new RegionPos(1, 0), 20).fallen(FALL))
			.with(Reign.acceded(MOUNTAINHOME, MOUNTAIN_KING, 12))
			.with(Reign.acceded(THE_LOWLANDS, KING, 25))
			.with(Incumbency.seated(THE_LOWLANDS, THRONE, HAMMERER, 25))
			.with(War.declared(THE_WAR, MOUNTAINHOME, THE_LOWLANDS, 38));

	// ---- The by-id sites: DF's flag test, as a resolve-and-check ----

	/**
	 * <b>The structural half of the criterion.</b> Every query on the history that names a
	 * civilization and a year answers as though the work were skipped, for a civilization that did
	 * not stand in that year.
	 *
	 * <p>Found by reflection rather than by a list, for the reason {@code DatedWorldStateTest}'s
	 * year-taking check is: a fifth dated by-id query added later, with the gate forgotten, fails
	 * here on the commit that adds it rather than the first time a world dissolves anything.
	 */
	@Test
	void everyDatedByIdQueryOnTheHistoryIsGated() throws Exception {
		List<String> ungated = new ArrayList<>();
		Set<String> audited = new LinkedHashSet<>();

		for (Method method : WorldHistory.class.getDeclaredMethods()) {
			if (!Modifier.isPublic(method.getModifiers()) || method.isSynthetic()) {
				continue;
			}

			List<Class<?>> parameters = List.of(method.getParameterTypes());

			if (!parameters.contains(CivId.class) || !parameters.contains(int.class)) {
				continue;
			}

			audited.add(method.getName());
			Object answer = method.invoke(WORLD, argumentsFor(parameters));

			if (!isSkipped(answer)) {
				ungated.add(method.getName() + " answered " + answer);
			}
		}

		assertEquals(List.of(), ungated,
			"a dated by-id query reported live state for a civilization that fell in year " + FALL
					+ "; §S3.6.1a's polarity is that dead means the work is skipped, and an id "
					+ "resolving across dissolution is exactly where DF's flag test has to survive");

		assertEquals(Set.of("stoodIn", "rulerOf", "holderOf", "officesOf", "atWar"), audited,
			"the dated by-id surface changed; the audit's count is part of its result, so a query "
					+ "arriving or leaving is a fact this test states rather than absorbs");
	}

	/**
	 * DF's other arm: a loop that continues on a dead entity rather than returning at the head.
	 * {@code officesHeldBy} is keyed by the holder, so it cannot gate before the loop — it reaches
	 * the civilization one record at a time, which is the shape DF's per-entity sweeps have.
	 */
	@Test
	void anOfficeOfAFallenCivilizationIsSkippedInTheLoopThatWalksItsHolder() {
		assertEquals(List.of(), WORLD.officesHeldBy(HAMMERER, NOW),
			"a hammerer of a civilization that ended in " + FALL + " was reported still seated in "
					+ NOW);

		assertEquals(1, WORLD.officesHeldBy(HAMMERER, 100).size(),
			"and the same tenure is reported in a year the civilization did stand, which is what "
					+ "makes the line above a gate rather than a broken query");
	}

	/**
	 * The tombstone posture, which is what pays for all of the above (§S3.6.3): an id held across
	 * dissolution still resolves, and what it resolves to reports dead.
	 *
	 * <p>Both halves matter. Resolving is what keeps 62 uniform skip sites from becoming 62 error
	 * paths; reporting dead is what keeps them skips. A record that vanished would fail the first,
	 * and one that answered "standing" would fail the second.
	 */
	@Test
	void anIdHeldAcrossDissolutionResolvesAndReportsDead() {
		Optional<Civilization> resolved = WORLD.civilization(THE_LOWLANDS);

		assertTrue(resolved.isPresent(),
			"an id held across dissolution failed to resolve; a tombstone that reads as a missing "
					+ "entity converts every skip site into an error path (§S3.6.3)");

		assertEquals(NAME, resolved.orElseThrow().name(),
			"the record resolved but had lost what makes it readable");
		assertFalse(resolved.orElseThrow().stoodIn(NOW), "a fallen civilization reported standing");
		assertFalse(WORLD.stoodIn(THE_LOWLANDS, NOW));
		assertTrue(WORLD.stoodIn(THE_LOWLANDS, 100), "and it did stand before it fell");
	}

	// ---- The iterating passes: free, and asserted rather than assumed ----

	/**
	 * The build (§A4 1). The year filter is what replaces DF's flag test for every pass downstream
	 * of it, so this is the one assertion the other three rest on.
	 */
	@Test
	void theYearsCivListLeavesOutTheCivilizationThatFell() {
		assertEquals(List.of(MOUNTAINHOME),
			List.copyOf(CivListProducer.INSTANCE.produce(scope(Cultures.none()), NOW)),
			"the fallen civilization was on the year's civ list; every iterating pass downstream "
					+ "would then step it, gate or no gate");

		assertTrue(CivListProducer.INSTANCE.produce(scope(Cultures.none()), 100)
				.contains(THE_LOWLANDS),
			"and it is on the list for a year it stood in — the list is read by year, not by a "
					+ "still-standing flag (§A8.1)");
	}

	/**
	 * The step (§A4 8). {@code ActorStepStage.drift} is the only stage in the shipped cycle that does
	 * per-civilization work, and it walks the list above — so a fallen civilization is never offered
	 * to it.
	 *
	 * <p>Run over every year from the fall to the present rather than one, because the drift itself
	 * is a one-in-{@code DRIFT_ODDS} roll: a single year proves nothing about a civ that would not
	 * have been drifted anyway. The standing civilization drifting at least once is what shows the
	 * stage was live while the fallen one was absent.
	 */
	@Test
	void noPerCivilizationStageStepsTheCivilizationThatFell() {
		DriftSpy spy = new DriftSpy();

		for (int year = FALL; year <= NOW; year++) {
			runShippedYear(spy, year);
		}

		assertFalse(spy.stepped.contains(THE_LOWLANDS),
			"the cultural drift stage stepped a civilization that fell in year " + FALL
					+ "; it iterates the year's civ list, and the tombstone is what should have "
					+ "removed it (§S3.6.1a)");

		assertTrue(spy.stepped.contains(MOUNTAINHOME),
			"no civilization drifted at all over " + (NOW - FALL + 1) + " years, so the line above "
					+ "asserts nothing; the stage has to have been live for its absence to mean "
					+ "anything");
	}

	// ---- The guards, written before the thing they guard ----

	/**
	 * The close (§A4 10). A fallen civilization reaching the civ list is a producer inventing
	 * membership, and the year does not close on it.
	 *
	 * <p>Driven through a producer that lies, because nothing in the shipped tree can produce this
	 * state — which is the point of having the check at all.
	 */
	@Test
	void theYearDoesNotCloseOnAFallenCivilizationThatReachedTheList() {
		WorkListRegistry registry = WorkListRegistry.builder()
				.produce(new AlwaysListsTheFallen())
				.consume(WorkListConsumer.of(ValidateStage.NAME, WorkListKeys.CIV))
				.build();

		StageMachine machine = StageMachine.of(
				new BuildListsStage("build_entity_lists", registry,
						List.<WorkListKey<?>>of(WorkListKeys.CIV)),
				new ValidateStage(),
				new AdvanceYearStage());

		IllegalStateException refused = assertThrows(IllegalStateException.class,
			() -> runYear(machine, scope(Cultures.none()), NOW));

		assertTrue(refused.getMessage().contains(THE_LOWLANDS.display()),
			"the year was refused without naming the civilization that did it: " + refused);
	}

	/**
	 * And the counterpart on the record side: an office may not outlive the civilization that
	 * declared it.
	 *
	 * <p>This is the guard the by-id gate needs in order to mean what it says. Without it, a tenure
	 * running past the fall is state the gate silently stops reporting — an absence of work and a
	 * loss of state look identical from the outside, and only this check tells them apart. Reigns
	 * were already held to it; offices arrived at T3.2 and were not.
	 *
	 * <p>Over a history holding the office alone rather than {@link #WORLD}, whose open reign and open
	 * war are refused first — a test that reads the first complaint out of three is testing the order
	 * of the loops.
	 */
	@Test
	void theYearDoesNotCloseOnAnOfficeThatOutlivesItsCivilization() {
		WorldHistory officeOnly = WorldHistory.EMPTY
				.with(Civilization.founded(THE_LOWLANDS, TestRaces.MOUNTAIN, TestRaces.DWARF, NAME,
						new RegionPos(1, 0), 20).fallen(FALL))
				.with(Incumbency.seated(THE_LOWLANDS, THRONE, HAMMERER, 25));

		StageMachine machine = StageMachine.of(new ValidateStage(), new AdvanceYearStage());

		IllegalStateException refused = assertThrows(IllegalStateException.class,
			() -> runYear(machine, scope(Cultures.none(), officeOnly), NOW));

		assertTrue(refused.getMessage().contains(THRONE.toString()),
			"the year was refused without naming the office that did it: " + refused);
	}

	// ---- fixtures ----

	/** Arguments for a reflective call: the fallen civ everywhere, and a year after its fall. */
	private static Object[] argumentsFor(List<Class<?>> parameters) {
		Object[] arguments = new Object[parameters.size()];

		for (int i = 0; i < parameters.size(); i++) {
			Class<?> parameter = parameters.get(i);

			if (parameter == CivId.class) {
				arguments[i] = THE_LOWLANDS;
			} else if (parameter == int.class) {
				arguments[i] = NOW;
			} else if (parameter == Identifier.class) {
				arguments[i] = THRONE;
			} else if (parameter == FigureId.class) {
				arguments[i] = HAMMERER;
			} else {
				throw new AssertionError("a dated by-id query takes a " + parameter.getSimpleName()
						+ " this audit cannot supply; teach it the type rather than skipping the "
						+ "method, or the query leaves the audit silently");
			}
		}

		return arguments;
	}

	/** What a skipped answer looks like, whatever the return type: absent, empty, or false. */
	private static boolean isSkipped(Object answer) {
		return switch (answer) {
			case Optional<?> optional -> optional.isEmpty();
			case Collection<?> collection -> collection.isEmpty();
			case Boolean flag -> !flag;
			case null, default -> false;
		};
	}

	private static void runShippedYear(Cultures cultures, int year) {
		// The shipped machine minus the close, which this fixture is deliberately invalid for — the
		// open spans that make the gate visible are the same ones ValidateStage refuses, and that
		// refusal is asserted on its own above rather than swallowed here.
		List<com.dwarfcraft.sim.stage.Stage> stages = new ArrayList<>();

		for (com.dwarfcraft.sim.stage.Stage stage : AnnualCycle.machine().stages()) {
			if (!stage.name().equals(ValidateStage.NAME)) {
				stages.add(stage);
			}
		}

		runYear(StageMachine.of(stages), scope(cultures), year);
	}

	private static void runYear(StageMachine machine, WorkListScope scope, int year) {
		try (RandomScope root = RandomScope.root(SEED, scope.name());
				RandomScope yearStream = root.push("year:" + year)) {
			machine.runYear(scope, year, yearStream);
		}
	}

	private static WorkListScope scope(Cultures cultures) {
		return scope(cultures, WORLD);
	}

	private static WorkListScope scope(Cultures cultures, WorldHistory history) {
		return new WorkListScope() {
			@Override
			public String name() {
				return "global";
			}

			@Override
			public ActorRoster actors() {
				return ActorRoster.EMPTY;
			}

			@Override
			public Cultures cultures() {
				return cultures;
			}

			@Override
			public Chronicle history() {
				return Chronicle.inMemory(history);
			}
		};
	}

	/** Records which civilizations the drift stage was actually handed. */
	private static final class DriftSpy implements Cultures {
		private final Set<CivId> stepped = new LinkedHashSet<>();

		@Override
		public Set<CivId> drifted() {
			return Set.copyOf(stepped);
		}

		@Override
		public EthicLayer layer(CivId civ) {
			return EthicLayer.empty(EthicTier.CULTURE);
		}

		@Override
		public List<EthicShift> shifts(CivId civ) {
			return List.of();
		}

		@Override
		public boolean drift(CivId civ, int year, RandomSource random) {
			stepped.add(civ);
			return false;
		}
	}

	/** A producer that reads a still-standing flag would behave like this one. Nothing shipped does. */
	private static final class AlwaysListsTheFallen implements WorkListProducer<CivId> {
		@Override
		public WorkListKey<CivId> produces() {
			return WorkListKeys.CIV;
		}

		@Override
		public Collection<CivId> produce(WorkListScope scope, int year) {
			return List.of(THE_LOWLANDS);
		}
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}
}
