package com.dwarfcraft.sim.history;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.actor.ActorRoster;
import com.dwarfcraft.sim.harness.TestRaces;
import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.id.WarId;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.random.RandomScope;
import com.dwarfcraft.sim.stage.AnnualCycle;
import com.dwarfcraft.sim.stage.Stage;
import com.dwarfcraft.sim.stage.StageContext;
import com.dwarfcraft.sim.stage.StageMachine;
import com.dwarfcraft.sim.stage.StagePhase;
import com.dwarfcraft.sim.worklist.WorkListKeys;
import com.dwarfcraft.sim.worklist.WorkListScope;
import com.dwarfcraft.sim.region.RegionPos;

import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * §A8: world-scale state is written with spans and read by year.
 *
 * <p><b>The done criterion is the pair of runs below.</b> One world, one history, two passes: a
 * region catching up at year 40 and global history at year 300. Both ask the same object the same
 * questions through the same methods, and get the answers their own year had.
 */
class DatedWorldStateTest {
	private static final long SEED = 0x1234_5678_9ABC_DEF0L;
	private static final RegionId REGION = RegionId.of(SEED, 3, -2);

	private static final CivId MOUNTAINHOME = CivId.of(SEED, 0);
	private static final CivId THE_LOWLANDS = CivId.of(SEED, 1);
	private static final CivId LATECOMERS = CivId.of(SEED, 2);

	private static final FigureId OLD_KING = FigureId.of(REGION, 0);
	private static final FigureId YOUNG_KING = FigureId.of(REGION, 1);

	private static final WarId FIRST_WAR = WarId.of(SEED, 0);

	private static final Name NAME = new Name(id("dwarvish"), id("person"),
			List.of(new Name.Part(id("iron"), id("noun"))));

	/**
	 * The world these tests read. Founded early, one civ fallen, one founded late, two reigns and a
	 * war that ended — all of it between year 40 and year 300, so the two passes disagree about
	 * every question.
	 */
	private static final WorldHistory WORLD = WorldHistory.EMPTY
			.with(Civilization.founded(MOUNTAINHOME, TestRaces.MOUNTAIN, TestRaces.DWARF, NAME, 12))
			.with(Civilization.founded(THE_LOWLANDS, TestRaces.MOUNTAIN, TestRaces.DWARF, NAME, 20).fallen(120))
			.with(Civilization.founded(LATECOMERS, TestRaces.MOUNTAIN, TestRaces.DWARF, NAME, 250))
			.with(Reign.acceded(MOUNTAINHOME, OLD_KING, 30).ended(95))
			.with(Reign.acceded(MOUNTAINHOME, YOUNG_KING, 95))
			.with(War.declared(FIRST_WAR, MOUNTAINHOME, THE_LOWLANDS, 38).ended(120));

	/**
	 * <b>The done criterion.</b> The catching-up region and the present-day world run the same
	 * machine over the same history and resolve different worlds, because they are in different
	 * years.
	 */
	@Test
	void aRegionAtYearFortyResolvesTheWorldOfYearForty() {
		Resolved atForty = resolveDuringPass(40);
		Resolved atThreeHundred = resolveDuringPass(300);

		// Rulers: the old king in year 40, his successor by year 300.
		assertEquals(Optional.of(OLD_KING), atForty.ruler);
		assertEquals(Optional.of(YOUNG_KING), atThreeHundred.ruler);

		// Wars: running in year 40, long over by year 300.
		assertEquals(List.of(FIRST_WAR), atForty.wars);
		assertEquals(List.of(), atThreeHundred.wars);

		// Civilizations: the Lowlands still stood in year 40 and the Latecomers did not exist.
		assertEquals(List.of(MOUNTAINHOME, THE_LOWLANDS), sorted(atForty.civilizations));
		assertEquals(List.of(MOUNTAINHOME, LATECOMERS), sorted(atThreeHundred.civilizations));
	}

	/**
	 * And the year is the only difference. Same history object, same methods, same arguments but
	 * the year — there is no year-40 mode to be in (§A1).
	 */
	@Test
	void theOnlyDifferenceBetweenThePassesIsTheYearTheyWereGiven() {
		for (int year : new int[] {40, 300}) {
			Resolved throughThePass = resolveDuringPass(year);

			assertEquals(throughThePass.ruler, WORLD.rulerOf(MOUNTAINHOME, year).map(Reign::ruler),
				"the pass resolved a different ruler than a direct query for the same year");
			assertEquals(throughThePass.wars, WORLD.warsIn(year).stream().map(War::id).toList());
			assertEquals(sorted(throughThePass.civilizations),
				sorted(WORLD.civilizationsIn(year).stream().map(Civilization::id).toList()));
		}
	}

	/**
	 * <b>No second code path.</b> Every query on the history takes the year it is asking about —
	 * there is no {@code currentRuler()}, no {@code isAtWar()}, no "now" overload — so asking about
	 * the present is the same method with a different argument (§A8.2).
	 *
	 * <p>This is the structural half of the criterion. A current-value accessor added later would
	 * fail here, on the commit that added it, because it could not take a year.
	 */
	@Test
	void everyQueryTakesTheYearItAsksAbout() {
		List<String> yearless = new ArrayList<>();

		for (Method method : WorldHistory.class.getDeclaredMethods()) {
			if (!Modifier.isPublic(method.getModifiers()) || method.isSynthetic()) {
				continue;
			}

			// Writes and identity lookups are not state-in-time questions: `with` records something,
			// and `war(id)`/`civilization(id)` fetch a record whenever it ran. Everything that
			// answers "what was true" must say when. `rosterOf` joins `lineOf` on those terms and for
			// the same reason: membership is cumulative and keeps its dead, so "who has this
			// civilization ever named" has no year in it — and a roster filtered to a year would drop
			// exactly the people §S3.6.1 asks whether anybody outlived.
			boolean identity = method.getName().equals("with")
					|| method.getName().equals("war")
					|| method.getName().equals("civilization")
					|| method.getName().equals("lineOf")
					|| method.getName().equals("rosterOf")
					// And its union, on exactly the terms rosterOf is on: it is the membership the
					// world tier's book steps (T4.1b), derived from rosterOf, so a year here would
					// make the pass that ages a world disagree with the roster it ages.
					|| method.getName().equals("everyRosterFigure")
					|| method.getName().equals("isEmpty")
					|| method.getName().equals("civilizations")
					|| method.getName().equals("reigns")
					|| method.getName().equals("incumbencies")
					|| method.getName().equals("wars")
					// The link list and the read of one figure's slice of it, on rosterOf's terms:
					// a membership is what puts somebody on a roster, so it is cumulative and keeps
					// its dead for the same reason. A DEITY link has no year in it either — nothing
					// in the build ends one, and a founder worships until they die (§59.7).
					|| method.getName().equals("links")
					|| method.getName().equals("linksOf")
					|| method.getName().equals("equals")
					|| method.getName().equals("hashCode")
					|| method.getName().equals("toString");

			if (identity) {
				continue;
			}

			boolean takesYear = List.of(method.getParameterTypes()).contains(int.class);

			if (!takesYear) {
				yearless.add(method.getName());
			}
		}

		assertEquals(List.of(), yearless,
			"a world-state query answers without being told which year; that is the current-value "
					+ "path §A8.1 removes, and a region catching up would silently get the present");
	}

	/** Current state is the same lookup: ask the spans about now. */
	@Test
	void nowIsJustAnotherYear() {
		int now = 300;

		assertEquals(WORLD.rulerOf(MOUNTAINHOME, now), WORLD.rulerOf(MOUNTAINHOME, 300));
		assertTrue(WORLD.stoodIn(MOUNTAINHOME, now));
		assertFalse(WORLD.stoodIn(THE_LOWLANDS, now), "a fallen civ does not stand now");
		assertTrue(WORLD.stoodIn(THE_LOWLANDS, 40), "and it did stand then");
	}

	/** A span is inclusive at its start and exclusive at its end, so successions are unambiguous. */
	@Test
	void adjacentReignsDoNotOverlap() {
		assertEquals(Optional.of(OLD_KING), WORLD.rulerOf(MOUNTAINHOME, 94).map(Reign::ruler));
		assertEquals(Optional.of(YOUNG_KING), WORLD.rulerOf(MOUNTAINHOME, 95).map(Reign::ruler),
			"the year a reign ends belongs to the successor, or both would answer");
		assertEquals(Optional.empty(), WORLD.rulerOf(MOUNTAINHOME, 29),
			"before the first accession there is no ruler, which is an ordinary answer");
	}

	/** §A8.3: two rulers of one civilization at once is refused where the record is built. */
	@Test
	void oneCivilizationCannotHaveTwoRulersAtOnce() {
		assertThrows(IllegalArgumentException.class, () -> WorldHistory.EMPTY
			.with(Reign.acceded(MOUNTAINHOME, OLD_KING, 30))
			.with(Reign.acceded(MOUNTAINHOME, YOUNG_KING, 40)));

		// Two civs may of course have rulers in the same year.
		assertEquals(2, WorldHistory.EMPTY
			.with(Reign.acceded(MOUNTAINHOME, OLD_KING, 30))
			.with(Reign.acceded(THE_LOWLANDS, YOUNG_KING, 30))
			.reigns().size());
	}

	/** And a civilization cannot be at war with itself — the self-referential state DF hard-fails on. */
	@Test
	void aCivilizationCannotFightItself() {
		assertThrows(IllegalArgumentException.class,
			() -> War.declared(FIRST_WAR, MOUNTAINHOME, MOUNTAINHOME, 40));
	}

	/** Ending something is a second date on the record, not a replacement of it. */
	@Test
	void endingSomethingKeepsWhenItBegan() {
		Reign ended = Reign.acceded(MOUNTAINHOME, OLD_KING, 30).ended(95);

		assertEquals(30, ended.span().from());
		assertTrue(ended.ruledIn(94));
		assertFalse(ended.ruledIn(95));
		assertThrows(IllegalStateException.class, () -> ended.ended(120),
			"an end recorded twice is two accounts of when something stopped");
	}

	/** The spans survive a save, because a world reopened must still answer about year 40. */
	@Test
	void theHistorySurvivesASave() {
		WorldHistoryData data = new WorldHistoryData();
		data.update(WORLD);

		WorldHistoryData loaded = WorldHistoryData.CODEC
				.parse(NbtOps.INSTANCE,
					WorldHistoryData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow())
				.getOrThrow();

		assertEquals(Optional.of(OLD_KING), loaded.history().rulerOf(MOUNTAINHOME, 40).map(Reign::ruler));
		assertEquals(WORLD, loaded.history());
	}

	/** The civ list is the spans, read for that year — A1's declared-empty slot, now filled (§A3). */
	@Test
	void theCivListHoldsWhoStoodInThatYear() {
		assertEquals(List.of(MOUNTAINHOME, THE_LOWLANDS), sorted(resolveDuringPass(40).civListed));
		assertEquals(List.of(MOUNTAINHOME, LATECOMERS), sorted(resolveDuringPass(300).civListed));
	}

	/** What one pass resolved about the world it was running in. */
	private record Resolved(Optional<FigureId> ruler, List<WarId> wars, List<CivId> civilizations,
			List<CivId> civListed) {
	}

	/**
	 * Runs one year of the shipped machine over {@code year} and reports what a stage inside it saw.
	 * The stage asks {@code context.scope().history()} with {@code context.year()} and nothing else.
	 */
	private static Resolved resolveDuringPass(int year) {
		List<Resolved> seen = new ArrayList<>();

		Stage reader = new Stage() {
			@Override
			public String name() {
				return "resolve";
			}

			@Override
			public StagePhase phase() {
				return StagePhase.STEP;
			}

			@Override
			public void run(StageContext context) {
				WorldHistory history = context.scope().history().state();
				int now = context.year();

				seen.add(new Resolved(
						history.rulerOf(MOUNTAINHOME, now).map(Reign::ruler),
						history.warsIn(now).stream().map(War::id).toList(),
						history.civilizationsIn(now).stream().map(Civilization::id).toList(),
						List.copyOf(context.lists().get(WorkListKeys.CIV).members())));
			}
		};

		List<Stage> stages = new ArrayList<>();

		for (Stage stage : AnnualCycle.machine().stages()) {
			if (stage.phase() == StagePhase.STEP && stages.stream()
					.noneMatch(existing -> existing.name().equals("resolve"))) {
				stages.add(reader);
			}

			stages.add(stage);
		}

		WorkListScope scope = new WorkListScope() {
			@Override
			public String name() {
				return "region:3,-2";
			}

			@Override
			public Collection<SiteId> sites() {
				return List.of(SiteId.of(REGION, 0));
			}

			@Override
			public ActorRoster actors() {
				return ActorRoster.EMPTY;
			}

			@Override
			public Chronicle history() {
				return Chronicle.inMemory(WORLD);
			}
		};

		try (RandomScope root = RandomScope.root(SEED, "region:3,-2");
				RandomScope yearStream = root.push("year:" + year)) {
			StageMachine.of(stages).runYear(scope, year, yearStream);
		}

		return seen.getFirst();
	}

	private static List<CivId> sorted(List<CivId> ids) {
		List<CivId> copy = new ArrayList<>(ids);
		copy.sort(java.util.Comparator.comparing(CivId::uuid));
		List<CivId> order = new ArrayList<>(List.of(MOUNTAINHOME, THE_LOWLANDS, LATECOMERS));
		order.retainAll(copy);
		return order;
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}
}
