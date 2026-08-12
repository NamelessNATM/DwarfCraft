package com.dwarfcraft.sim.stage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.actor.ActorRoster;
import com.dwarfcraft.sim.figure.DeathCauses;
import com.dwarfcraft.sim.figure.DraftBook;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.random.RandomScope;
import com.dwarfcraft.sim.worklist.WorkListScope;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * §A7: the universal pass. Every figure in scope, every year, for a subtraction and — for the few
 * old enough to be at risk — one roll.
 */
class AgingAndDeathTest {
	private static final long SEED = 0x1234_5678_9ABC_DEF0L;
	private static final RegionId REGION = RegionId.of(SEED, 3, -2);
	private static final SiteId SITE = SiteId.of(REGION, 0);

	private static final Identifier DWARF = Identifier.fromNamespaceAndPath("dwarfcraft", "dwarf");
	private static final Identifier MASON = Identifier.withDefaultNamespace("mason");

	private static final com.dwarfcraft.sim.name.Name NAME = new com.dwarfcraft.sim.name.Name(
			Identifier.fromNamespaceAndPath("dwarfcraft", "dwarvish"),
			Identifier.fromNamespaceAndPath("dwarfcraft", "person"),
			List.of(new com.dwarfcraft.sim.name.Name.Part(
					Identifier.fromNamespaceAndPath("dwarfcraft", "iron"),
					Identifier.fromNamespaceAndPath("dwarfcraft", "noun"))));

	/** Certain death the year someone reaches 60, and impossible before it. */
	private static final Mortality CERTAIN_AT_SIXTY = new Mortality(59, 60);

	/**
	 * <b>Done criterion, second half.</b> A death is recorded with the year the pass was running and
	 * the cause decided in it — neither is a span rolled when the figure was minted.
	 */
	@Test
	void aDeathCarriesTheYearItHappenedAndWhatCausedIt() {
		DraftBook book = new DraftBook();
		book.add(living(0, 1042));

		runYear(book, CERTAIN_AT_SIXTY, 1102);

		FigureDraft dead = book.draft(figure(0)).orElseThrow();

		assertEquals(OptionalInt.of(1102), dead.deathYear());
		assertEquals(Optional.of(DeathCauses.OLD_AGE), dead.deathCause());
		assertEquals(60, dead.ageIn(1102), "they died at the age the curve was asked about");
	}

	/** Nothing is decided at mint: a draft comes into the world alive and uncommitted to an end. */
	@Test
	void nobodyIsBornWithADeathYear() {
		FigureDraft born = living(0, 1042);

		assertEquals(OptionalInt.empty(), born.deathYear());
		assertEquals(Optional.empty(), born.deathCause());
		assertFalse(born.isDead());
	}

	/**
	 * And the year they die is a function of the history that ran, not of who they are: the same
	 * figure, same seed, same birth year, under a world whose curve differs, dies in a different
	 * year. A span rolled at mint could not do that.
	 */
	@Test
	void whenSomeoneDiesDependsOnTheYearsThatRanRatherThanOnIdentity() {
		assertEquals(1102, deathYearUnder(new Mortality(59, 60)));
		assertEquals(1122, deathYearUnder(new Mortality(79, 80)));
	}

	/** Below the curve's onset the pass kills nobody, however many centuries it runs. */
	@Test
	void theYoungDoNotDieOfAge() {
		DraftBook book = new DraftBook();
		book.add(living(0, 1042));

		for (int year = 1042; year < 1092; year++) {
			runYear(book, CERTAIN_AT_SIXTY, year);
		}

		assertFalse(book.draft(figure(0)).orElseThrow().isDead());
	}

	/**
	 * <b>The cheapness criterion.</b> A figure below the onset age costs a subtraction and a
	 * comparison — no draw at all. This is what makes {@code figures × years} affordable across a
	 * three-century founding pass, which commits all of it (§S7.4) — the cheapness is what pays for
	 * the years, not a filter afterwards.
	 */
	@Test
	void aFigureTooYoungToDieCostsNoRoll() {
		DraftBook young = new DraftBook();
		DraftBook old = new DraftBook();

		for (int ordinal = 0; ordinal < 100; ordinal++) {
			young.add(living(ordinal, 1092));
			old.add(living(ordinal, 1032));
		}

		// Draws are counted by how far the stream moved: a source that has taken n rolls agrees
		// with a fresh one wound forward n times, and disagrees with any other n.
		RandomSource idle = RandomSource.create(SEED);
		new AgingAndDeathStage(Mortality.DEFAULT).run(context(young, 1102, idle));

		assertEquals(wound(0).nextInt(), idle.nextInt(),
			"the pass rolled for figures too young for any curve to kill");

		RandomSource busy = RandomSource.create(SEED);
		new AgingAndDeathStage(Mortality.DEFAULT).run(context(old, 1102, busy));

		assertEquals(wound(100).nextInt(), busy.nextInt(),
			"the pass did not take exactly one roll for each of the hundred figures at risk");
	}

	/** Everyone in scope is stepped, not a sample of them. */
	@Test
	void everyFigureInScopeIsStepped() {
		DraftBook book = new DraftBook();

		for (int ordinal = 0; ordinal < 50; ordinal++) {
			book.add(living(ordinal, 1042));
		}

		runYear(book, CERTAIN_AT_SIXTY, 1102);

		for (FigureDraft draft : book.drafts()) {
			assertTrue(draft.isDead(), draft.id().display() + " was skipped by the universal pass");
			assertEquals(OptionalInt.of(1102), draft.deathYear());
		}
	}

	/** The dead are not stepped again — a second pass over the same year buries nobody twice. */
	@Test
	void theDeadAreNotStepped() {
		DraftBook book = new DraftBook();
		book.add(living(0, 1042));

		runYear(book, CERTAIN_AT_SIXTY, 1102);
		runYear(book, CERTAIN_AT_SIXTY, 1103);
		runYear(book, CERTAIN_AT_SIXTY, 1104);

		assertEquals(OptionalInt.of(1102), book.draft(figure(0)).orElseThrow().deathYear(),
			"the year of death moved; a buried figure is still being stepped");
	}

	/** Fail loudly: somebody in scope who is not born yet is a broken scope, not a very safe figure. */
	@Test
	void aFigureNotYetBornInThisYearIsRefused() {
		DraftBook book = new DraftBook();
		book.add(living(0, 1200));

		assertThrows(IllegalStateException.class, () -> runYear(book, Mortality.DEFAULT, 1102));
	}

	/** Reproducible: the same scope, seed and years produce the same deaths. */
	@Test
	void thePassIsReproducible() {
		assertEquals(deathYears(SEED), deathYears(SEED));
		assertNotEquals(deathYears(SEED), deathYears(SEED ^ 0xFFFFL));
	}

	/** The curve is a hazard: chance rises with age, is zero below onset and certain at full age. */
	@Test
	void theCurveRisesWithAge() {
		Mortality curve = new Mortality(50, 110);

		assertEquals(0f, curve.chance(49));
		assertEquals(0f, curve.chance(50));
		assertTrue(curve.chance(80) > curve.chance(60));
		assertTrue(curve.chance(109) < 1f);
		assertEquals(1f, curve.chance(110));
		assertEquals(1f, curve.chance(400));

		assertThrows(IllegalArgumentException.class, () -> new Mortality(60, 60));
	}

	/** The shipped machine runs it: the universal pass is not a class nothing calls. */
	@Test
	void theShippedMachineStepsEveryone() {
		DraftBook book = new DraftBook();
		book.add(living(0, 900));

		WorkListScope scope = WorkListScope.of("region:3,-2", book, List.of(), ActorRoster.EMPTY);
		StageMachine machine = AnnualCycle.machine();

		try (RandomScope root = RandomScope.root(SEED, "region:3,-2");
				RandomScope year = root.push("year:1102")) {
			machine.runYear(scope, 1102, year);
		}

		assertTrue(book.draft(figure(0)).orElseThrow().isDead(),
			"a 202-year-old survived the shipped curve");
	}

	private static int deathYearUnder(Mortality curve) {
		DraftBook book = new DraftBook();
		book.add(living(0, 1042));

		for (int year = 1042; year <= 1300; year++) {
			runYear(book, curve, year);

			OptionalInt died = book.draft(figure(0)).orElseThrow().deathYear();

			if (died.isPresent()) {
				return died.getAsInt();
			}
		}

		throw new AssertionError("nobody died in 258 years under " + curve);
	}

	private static List<Integer> deathYears(long seed) {
		DraftBook book = new DraftBook();

		for (int ordinal = 0; ordinal < 40; ordinal++) {
			book.add(living(ordinal, 1000 + ordinal));
		}

		for (int year = 1050; year <= 1200; year++) {
			runYear(book, Mortality.DEFAULT, year, seed);
		}

		List<Integer> years = new ArrayList<>();

		for (FigureDraft draft : book.drafts()) {
			years.add(draft.deathYear().orElse(-1));
		}

		return years;
	}

	private static void runYear(DraftBook book, Mortality curve, int year) {
		runYear(book, curve, year, SEED);
	}

	private static void runYear(DraftBook book, Mortality curve, int year, long seed) {
		try (RandomScope root = RandomScope.root(seed, "region:3,-2");
				RandomScope yearStream = root.push("year:" + year);
				RandomScope stage = yearStream.push("stage:" + AgingAndDeathStage.NAME)) {
			new AgingAndDeathStage(curve).run(context(book, year, stage.random()));
		}
	}

	private static StageContext context(DraftBook book, int year, RandomSource random) {
		return new StageContext(
			WorkListScope.of("region:3,-2", book, List.of(), ActorRoster.EMPTY), year,
			new YearLists(), random);
	}

	/** A stream that has already taken {@code draws} rolls of the kind the curve takes. */
	private static RandomSource wound(int draws) {
		RandomSource stream = RandomSource.create(SEED);

		for (int draw = 0; draw < draws; draw++) {
			stream.nextFloat();
		}

		return stream;
	}

	private static FigureDraft living(int ordinal, int birthYear) {
		return FigureDraft.living(figure(ordinal), NAME, DWARF, birthYear, MASON,
				Optional.of(SITE), Optional.empty());
	}

	private static FigureId figure(int ordinal) {
		return FigureId.of(REGION, ordinal);
	}

}
