package com.dwarfcraft.sim.stage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.actor.ActorRoster;
import com.dwarfcraft.sim.figure.DraftBook;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.gene.Genome;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.race.Race;
import com.dwarfcraft.sim.race.Races;
import com.dwarfcraft.sim.race.ShippedRaces;
import com.dwarfcraft.sim.random.RandomScope;
import com.dwarfcraft.sim.time.WorldAge;
import com.dwarfcraft.sim.worklist.WorkListScope;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * §A7.3: a people that declares no lifespan does not die of age, and the draw is not made for them.
 *
 * <p><b>The absence is the mechanism.</b> DF writes no {@code MAXAGE} for goblins, and that is a
 * statement about goblins rather than a gap in their raws: they die of violence or they do not die.
 * T1.1 shipped 250–300 in its place because the schema had no way to say it, which silently turned
 * a civilization whose founder-ruler never vacates into one with dynastic turnover — a different
 * polity, arrived at by a stand-in number and reported by nothing.
 *
 * <p>Two halves, and the second is the one a stand-in would pass:
 *
 * <ul>
 * <li><b>Nobody of such a people dies of age</b>, across the longest pre-history the world supports.
 * <li><b>The path is not taken at all.</b> Not taken and given a large answer — the derivation
 * throws when asked, so a universal pass that reached it would fail loudly instead of returning a
 * year in the tens of thousands that happens to be past the horizon. The control below is the band
 * T1.1 actually shipped, and it kills them inside the same run.
 * </ul>
 */
class AbsentLifespanTest {
	private static final long SEED = 0x1234_5678_9ABC_DEF0L;
	private static final RegionId REGION = RegionId.of(SEED, 3, -2);
	private static final SiteId SITE = SiteId.of(REGION, 0);

	private static final Identifier GOBLIN = id("goblin");
	private static final Identifier LASHER = Identifier.withDefaultNamespace("mason");

	/**
	 * A people age never kills: an adulthood, and no lifespan at all.
	 *
	 * <p>Named for the goblins because that is the people this shape was built for, and it is no
	 * longer them — T4.1b gave every shipped people a mortal band, so the absence is now a shape a
	 * pack may declare rather than one the pack ships. A fixture rather than a load, so that the
	 * mechanism is tested whatever the data does next.
	 */
	private static final Race GOBLINS = new Race(GOBLIN, id("goblin"), 14);

	/** The stand-in T1.1 shipped, kept as a control so the run above is not merely a short one. */
	private static final Race CAPPED = new Race(GOBLIN, id("goblin"), 250, 300, 14);

	private static final Races PEOPLES = Races.of(Map.of(GOBLIN, GOBLINS));

	private static final Name NAME = new Name(id("goblin"), id("person"),
			List.of(new Name.Part(id("iron"), id("noun"))));

	/** The longest pre-history the world will run: a founding no goblin fails to outlive. */
	private static final int FOUNDING = WorldAge.MAX_PRE_HISTORY_YEARS;

	/**
	 * <b>The done criterion.</b> A people with no declared lifespan reaches the end of the longest
	 * founding the world supports with nobody dead of age — every one of them, not most.
	 */
	@Test
	void nobodyOfAPeopleWithNoLifespanDiesOfOldAge() {
		DraftBook book = new DraftBook();

		for (int ordinal = 0; ordinal < 20; ordinal++) {
			book.add(living(ordinal, WorldAge.FIRST_YEAR));
		}

		runYears(book, PEOPLES, WorldAge.FIRST_YEAR, FOUNDING);

		for (FigureDraft draft : book.drafts()) {
			assertFalse(draft.isDead(),
				draft.id().display() + " died of age at " + draft.ageIn(FOUNDING) + "; their people "
						+ "declares no lifespan, which is DF's goblins and means age kills nobody "
						+ "of them (§A7.3)");
		}
	}

	/**
	 * And the run is long enough to mean it: the same figures, the same years, with the 250–300 band
	 * T1.1 shipped put back — and all of them die. Without this the test above would pass on a race
	 * with a thousand-year band and a founding that stopped short of it.
	 */
	@Test
	void theBandT11ShippedWouldHaveKilledThemInsideTheSameRun() {
		DraftBook book = new DraftBook();

		for (int ordinal = 0; ordinal < 20; ordinal++) {
			book.add(living(ordinal, WorldAge.FIRST_YEAR));
		}

		runYears(book, Races.of(Map.of(GOBLIN, CAPPED)), WorldAge.FIRST_YEAR, FOUNDING);

		for (FigureDraft draft : book.drafts()) {
			assertTrue(draft.isDead(),
				draft.id().display() + " outlived a 250-300 band over " + FOUNDING + " years, so "
						+ "the founding proves nothing about the people who have no band");
		}
	}

	/**
	 * <b>The load-bearing half: the draw is not made.</b> Asked of a people with no lifespan, the
	 * derivation throws — there is no year to return, and the alternative shape is the sentinel this
	 * whole entry exists to avoid. A pass that reached this for a goblin is broken, and this is what
	 * makes it say so instead of handing back a number past the horizon.
	 */
	@Test
	void theDerivationRefusesRatherThanReturningALargeNumber() {
		IllegalStateException refused = assertThrows(IllegalStateException.class,
			() -> NaturalDeath.ageOf(figure(0), GOBLINS));

		assertTrue(refused.getMessage().contains(GOBLIN.toString()),
			() -> "the refusal does not name the people: " + refused.getMessage());
	}

	/**
	 * The skip is above the derivation, not a comparison against a year that came back large: the
	 * pass never asks. Asserted by running the whole founding with the derivation live — if the
	 * branch reached it, the throw above would come out of the pass rather than out of a test.
	 */
	@Test
	void theUniversalPassNeverAsksTheQuestionOfThem() {
		DraftBook book = new DraftBook();
		book.add(living(0, WorldAge.FIRST_YEAR));

		// No assertThrows: the run completing is the assertion. Stated because a reader would
		// otherwise look for one.
		runYears(book, PEOPLES, WorldAge.FIRST_YEAR, FOUNDING);

		assertFalse(book.draft(figure(0)).orElseThrow().isDead());
	}

	/**
	 * <b>No shipped people declares an absent lifespan any more, and that is a data decision rather
	 * than the mechanism going away</b> (T4.1b). The goblins carried §A7.3's absence until this
	 * entry, on the grounds that DF writes them no {@code MAXAGE}; a world in which one people cannot
	 * die of age is a world whose last standing civilizations are always theirs, and the decision was
	 * to make every shipped people mortal and keep the absence as something a pack may declare.
	 *
	 * <p>So this asserts the shipped bands, and every other test in this class asserts the mechanism
	 * over {@link #GOBLINS}, a fixture built here. That is the right split: the absence is a shape
	 * the loader, the mint and the universal pass must handle, and whether anything shipped uses it
	 * is a separate question that a pack can answer differently tomorrow.
	 */
	@Test
	void everyShippedPeopleIsMortalAndTheAbsenceIsStillAShapeAPackMayDeclare() {
		Races shipped = ShippedRaces.load();

		assertEquals(Optional.of(new Race.Lifespan(150, 170)),
			shipped.get(id("dwarf")).orElseThrow().lifespan());
		assertEquals(Optional.of(new Race.Lifespan(300, 320)),
			shipped.get(id("elf")).orElseThrow().lifespan());
		assertEquals(Optional.of(new Race.Lifespan(20, 23)),
			shipped.get(GOBLIN).orElseThrow().lifespan(),
			"the shipped goblin lost its lifespan again; T4.1b made every people mortal, and a "
					+ "people age never kills is a civilization nothing can ever dissolve");

		assertEquals(Optional.empty(), GOBLINS.lifespan(),
			"the fixture the rest of this class runs on is no longer the case under test");
	}

	/** Adulthood is unaffected: it is a threshold, and every age is reachable when none is fatal. */
	@Test
	void adulthoodStillArrivesForAPeopleAgeNeverKills() {
		assertFalse(GOBLINS.isAdult(13));
		assertTrue(GOBLINS.isAdult(14));
	}

	private static void runYears(DraftBook book, Races races, int from, int to) {
		for (int year = from; year <= to; year++) {
			try (RandomScope root = RandomScope.root(SEED, "region:3,-2");
					RandomScope yearStream = root.push("year:" + year);
					RandomScope stage = yearStream.push("stage:" + AgingAndDeathStage.NAME)) {
				new AgingAndDeathStage().run(new StageContext(
					WorkListScope.of("region:3,-2", book, List.of(), ActorRoster.EMPTY, races), year,
					new YearLists(), stage.random()));
			}
		}
	}

	private static FigureDraft living(int ordinal, int birthYear) {
		return FigureDraft.living(figure(ordinal), NAME, GOBLIN, birthYear, LASHER,
				Optional.of(SITE), Genome.EMPTY);
	}

	private static FigureId figure(int ordinal) {
		return FigureId.of(REGION, ordinal);
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}
}
