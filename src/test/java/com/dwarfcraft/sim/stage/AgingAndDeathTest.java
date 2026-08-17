package com.dwarfcraft.sim.stage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.actor.ActorCategories;
import com.dwarfcraft.sim.actor.ActorListProducer;
import com.dwarfcraft.sim.actor.ActorRoster;
import com.dwarfcraft.sim.figure.DeathCauses;
import com.dwarfcraft.sim.figure.DraftBook;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.gene.Genome;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.race.Race;
import com.dwarfcraft.sim.race.Races;
import com.dwarfcraft.sim.random.RandomScope;
import com.dwarfcraft.sim.worklist.WorkListKeys;
import com.dwarfcraft.sim.worklist.WorkListScope;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import org.junit.jupiter.api.Test;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * §A7: the universal pass. Every figure in scope, every year, for a subtraction and a comparison.
 *
 * <p>The deadline it compares against is derived rather than rolled (§A7.2), which is why nothing
 * here counts draws except the test that asserts there are none.
 */
class AgingAndDeathTest {
	private static final long SEED = 0x1234_5678_9ABC_DEF0L;
	private static final RegionId REGION = RegionId.of(SEED, 3, -2);
	private static final SiteId SITE = SiteId.of(REGION, 0);

	private static final Identifier DWARF = id("dwarf");
	private static final Identifier MASON = Identifier.withDefaultNamespace("mason");

	private static final Race DWARVES = new Race(DWARF, id("dwarvish"), 150, 170, 12);
	private static final Races PEOPLES = Races.of(Map.of(DWARF, DWARVES));
	private static final Race.Lifespan BAND = DWARVES.lifespan().orElseThrow();

	private static final Name NAME = new Name(id("dwarvish"), id("person"),
			List.of(new Name.Part(id("iron"), id("noun"))));

	/**
	 * <b>Done criterion, second half.</b> A death is recorded with the year the pass was running and
	 * the cause decided in it — and the year it happens is the derived one, reached by living to it.
	 */
	@Test
	void aDeathCarriesTheYearItHappenedAndWhatCausedIt() {
		DraftBook book = new DraftBook();
		book.add(living(0, 1000));

		int expected = NaturalDeath.yearOf(figure(0), DWARVES, 1000);
		runYears(book, 1000, expected);

		FigureDraft dead = book.draft(figure(0)).orElseThrow();

		assertEquals(OptionalInt.of(expected), dead.deathYear());
		assertEquals(Optional.of(DeathCauses.OLD_AGE), dead.deathCause());
		assertTrue(dead.ageIn(expected) >= BAND.min() && dead.ageIn(expected) <= BAND.max(),
			"they died at an age outside their people's declared range");
	}

	/** Nothing is written at mint: a draft comes into the world alive and carrying no end date. */
	@Test
	void nobodyIsBornWithADeathYear() {
		FigureDraft born = living(0, 1042);

		assertEquals(OptionalInt.empty(), born.deathYear());
		assertEquals(Optional.empty(), born.deathCause());
		assertFalse(born.isDead());
	}

	/** Before that year the pass kills nobody, however many centuries it runs. */
	@Test
	void nobodyDiesBeforeTheirYear() {
		DraftBook book = new DraftBook();
		book.add(living(0, 1000));

		int expected = NaturalDeath.yearOf(figure(0), DWARVES, 1000);
		runYears(book, 1000, expected - 1);

		assertFalse(book.draft(figure(0)).orElseThrow().isDead(),
			"somebody died before the year age alone would have killed them");
	}

	/**
	 * <b>The cheapness criterion, and §A7.2's first consequence.</b> The pass takes no draw at all —
	 * not one per figure, not one for the figures at risk. It compares years.
	 */
	@Test
	void thePassTakesNoDrawAtAll() {
		DraftBook book = new DraftBook();

		for (int ordinal = 0; ordinal < 100; ordinal++) {
			book.add(living(ordinal, 800 + ordinal));
		}

		// A stream is unmoved iff it still agrees with a fresh one on its next value.
		RandomSource stream = RandomSource.create(SEED);
		new AgingAndDeathStage().run(context(book, 1102, stream));

		assertEquals(RandomSource.create(SEED).nextInt(), stream.nextInt(),
			"the universal pass drew a random number; the death sweep compares years (§A7.2)");
	}

	/** Everyone in scope is stepped, not a sample of them. */
	@Test
	void everyFigureInScopeIsStepped() {
		DraftBook book = new DraftBook();

		for (int ordinal = 0; ordinal < 50; ordinal++) {
			book.add(living(ordinal, 1000));
		}

		// Past the oldest age any of them can reach, so every one of them is owed a death.
		runYears(book, 1000, 1000 + BAND.max());

		for (FigureDraft draft : book.drafts()) {
			assertTrue(draft.isDead(), draft.id().display() + " was skipped by the universal pass");
			assertEquals(OptionalInt.of(NaturalDeath.yearOf(draft.id(), DWARVES, 1000)),
				draft.deathYear(), draft.id().display() + " did not die in their derived year");
		}
	}

	/**
	 * <b>§A7.2's second and third points, together.</b> A real cause landing first wins outright: the
	 * figure is dead of what killed them, in the year it killed them, and the pass never asks the
	 * derived question of them again. Nothing is written back and nothing is corrected — there is
	 * nothing to correct, because nothing recorded a prediction.
	 */
	@Test
	void aFigureKilledBySomethingElseIsNeverAskedAgain() {
		DraftBook book = new DraftBook();
		book.add(living(0, 1000));

		int derived = NaturalDeath.yearOf(figure(0), DWARVES, 1000);
		book.recordDeath(figure(0), 1034, DeathCauses.SLAIN);

		runYears(book, 1035, derived + 50);

		FigureDraft dead = book.draft(figure(0)).orElseThrow();

		assertEquals(OptionalInt.of(1034), dead.deathYear(),
			"the derived year overrode a death that had already happened");
		assertEquals(34, dead.ageIn(1034));
	}

	/**
	 * <b>A5's done criterion.</b> A beast passes the year age alone would have killed them and does
	 * not die — and the control beside them, same people, same birth year, no standing, does. The
	 * band is the ordinary dwarvish one for both, so what spared the beast is the routing and not a
	 * longer life.
	 */
	@Test
	void aBeastPassesItsDerivedYearWithoutDying() {
		DraftBook book = new DraftBook();
		book.add(living(0, 1000));
		book.add(living(1, 1000));

		int derived = NaturalDeath.yearOf(figure(0), DWARVES, 1000);
		runYears(book, 1000, 1000 + BAND.max(), beastSince(figure(0), 1000));

		assertFalse(book.draft(figure(0)).orElseThrow().isDead(),
			"a beast died of old age in a pass that is supposed to skip them entirely");
		assertTrue(1000 + BAND.max() > derived,
			"the pass stopped before the beast's derived year, so it proved nothing");
		assertTrue(book.draft(figure(1)).orElseThrow().isDead(),
			"the control outlived the same range, so the beast surviving says nothing about beasts");
	}

	/**
	 * And the exemption is not a long lifespan hiding in the race table: the beast's own derived year
	 * is an ordinary dwarvish one, inside the band, and the pass ran centuries past it.
	 */
	@Test
	void theExemptionIsRoutingRatherThanALongLife() {
		DraftBook book = new DraftBook();
		book.add(living(0, 1000));

		int derived = NaturalDeath.yearOf(figure(0), DWARVES, 1000);

		assertTrue(derived - 1000 <= BAND.max(),
			"the beast was given a band of its own; the exemption is meant to be a skip");

		runYears(book, 1000, derived + 300, beastSince(figure(0), 1000));

		assertFalse(book.draft(figure(0)).orElseThrow().isDead(),
			"a beast three centuries past its derived year eventually died of age");
	}

	/**
	 * The standing is read as of the year being run, like the beast work-list itself: before the
	 * promotion the figure is on no list and in the branch, and the branch kills them on time. A
	 * catch-up at year 40 does not exempt everyone the world will ever promote.
	 */
	@Test
	void aFigureIsExemptOnlyFromTheYearTheyBecomeABeast() {
		DraftBook book = new DraftBook();
		book.add(living(0, 1000));

		int derived = NaturalDeath.yearOf(figure(0), DWARVES, 1000);
		runYears(book, 1000, derived, beastSince(figure(0), derived + 10));

		assertEquals(OptionalInt.of(derived), book.draft(figure(0)).orElseThrow().deathYear(),
			"a standing that had not begun yet exempted a figure from a year it did not cover");
	}

	/**
	 * The two branches partition the year: exactly the figures the beast work-list emits are the ones
	 * the universal pass skips. Asserted against the producer rather than restating its rule, so the
	 * day one of them changes its mind about who is a beast in a given year, this fails.
	 */
	@Test
	void theSkippedFiguresAreTheOnesTheBeastListSteps() {
		DraftBook book = new DraftBook();

		for (int ordinal = 0; ordinal < 6; ordinal++) {
			book.add(living(ordinal, 1000));
		}

		ActorRoster roster = ActorRoster.EMPTY
				.with(figure(1), ActorCategories.BEAST, 1000)
				.with(figure(3), ActorCategories.BEAST, 1000)
				.with(figure(4), ActorCategories.CIV_ACTOR, 1000);

		int year = 1000 + BAND.max();
		runYears(book, 1000, year, roster);

		WorkListScope scope = WorkListScope.of("region:3,-2", book, List.of(), roster, PEOPLES);
		Collection<FigureId> beasts = new ActorListProducer(WorkListKeys.BEAST, ActorCategories.BEAST)
				.produce(scope, year);

		for (FigureDraft draft : book.drafts()) {
			assertEquals(!beasts.contains(draft.id()), draft.isDead(),
				draft.id().display() + " was on the wrong side of the split between the beast list "
						+ "and the aging branch");
		}
	}

	/**
	 * A beast never reaches the natural-death check, so it never needs the band that check reads —
	 * and the refusal guarding that band does not fire on one. The skip is above the lookup on
	 * purpose; a control of the same undescribed people still fails loudly.
	 */
	@Test
	void aBeastOfAnUndeclaredPeopleIsNotRefused() {
		DraftBook beastOnly = new DraftBook();
		beastOnly.add(living(0, 1000));

		runYear(beastOnly, 1102, beastSince(figure(0), 1000), Races.EMPTY);

		assertFalse(beastOnly.draft(figure(0)).orElseThrow().isDead());

		DraftBook withControl = new DraftBook();
		withControl.add(living(1, 1000));

		assertThrows(IllegalStateException.class,
			() -> runYear(withControl, 1102, ActorRoster.EMPTY, Races.EMPTY));
	}

	/** Fail loudly: somebody in scope who is not born yet is a broken scope, not a very safe figure. */
	@Test
	void aFigureNotYetBornInThisYearIsRefused() {
		DraftBook book = new DraftBook();
		book.add(living(0, 1200));

		assertThrows(IllegalStateException.class, () -> runYear(book, 1102));
	}

	/**
	 * And so is a people the scope cannot describe. The quiet version of this is a figure nothing can
	 * ever decide the death of — an immortal, discovered three centuries later.
	 */
	@Test
	void aFigureOfAnUndeclaredPeopleIsRefused() {
		DraftBook book = new DraftBook();
		book.add(living(0, 1000));

		assertThrows(IllegalStateException.class, () -> {
			try (RandomScope root = RandomScope.root(SEED, "region:3,-2")) {
				new AgingAndDeathStage().run(new StageContext(
					WorkListScope.of("region:3,-2", book, List.of(), ActorRoster.EMPTY, Races.EMPTY),
					1102, new YearLists(), root.random()));
			}
		});
	}

	/** The shipped machine runs it: the universal pass is not a class nothing calls. */
	@Test
	void theShippedMachineStepsEveryone() {
		DraftBook book = new DraftBook();
		book.add(living(0, 900));

		WorkListScope scope = WorkListScope.of("region:3,-2", book, List.of(), ActorRoster.EMPTY,
				PEOPLES);
		StageMachine machine = AnnualCycle.machine();

		try (RandomScope root = RandomScope.root(SEED, "region:3,-2");
				RandomScope year = root.push("year:1102")) {
			machine.runYear(scope, 1102, year);
		}

		assertTrue(book.draft(figure(0)).orElseThrow().isDead(),
			"a 202-year-old outlived a range that ends at " + BAND.max());
	}

	/** A roster standing {@code figure} as a beast from {@code year} on, and nobody else as anything. */
	private static ActorRoster beastSince(FigureId figure, int year) {
		return ActorRoster.EMPTY.with(figure, ActorCategories.BEAST, year);
	}

	private static void runYears(DraftBook book, int from, int to) {
		runYears(book, from, to, ActorRoster.EMPTY);
	}

	private static void runYears(DraftBook book, int from, int to, ActorRoster actors) {
		for (int year = from; year <= to; year++) {
			runYear(book, year, actors, PEOPLES);
		}
	}

	private static void runYear(DraftBook book, int year) {
		runYear(book, year, ActorRoster.EMPTY, PEOPLES);
	}

	private static void runYear(DraftBook book, int year, ActorRoster actors, Races races) {
		try (RandomScope root = RandomScope.root(SEED, "region:3,-2");
				RandomScope yearStream = root.push("year:" + year);
				RandomScope stage = yearStream.push("stage:" + AgingAndDeathStage.NAME)) {
			new AgingAndDeathStage().run(context(book, year, stage.random(), actors, races));
		}
	}

	private static StageContext context(DraftBook book, int year, RandomSource random) {
		return context(book, year, random, ActorRoster.EMPTY, PEOPLES);
	}

	private static StageContext context(DraftBook book, int year, RandomSource random,
			ActorRoster actors, Races races) {
		return new StageContext(
			WorkListScope.of("region:3,-2", book, List.of(), actors, races), year,
			new YearLists(), random);
	}

	private static FigureDraft living(int ordinal, int birthYear) {
		return FigureDraft.living(figure(ordinal), NAME, DWARF, birthYear, MASON, Optional.of(SITE), Genome.EMPTY);
	}

	private static FigureId figure(int ordinal) {
		return FigureId.of(REGION, ordinal);
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}
}
