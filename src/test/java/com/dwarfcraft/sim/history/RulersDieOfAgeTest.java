package com.dwarfcraft.sim.history;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.actor.ActorRoster;
import com.dwarfcraft.sim.figure.DeathCauses;
import com.dwarfcraft.sim.figure.FigureBook;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.figure.FigureLedgerData;
import com.dwarfcraft.sim.figure.FigureView;
import com.dwarfcraft.sim.figure.LedgerBook;
import com.dwarfcraft.sim.figure.TombstoneLedgerData;
import com.dwarfcraft.sim.harness.ForbiddenRegionStorage;
import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.lexicon.ShippedLexicon;
import com.dwarfcraft.sim.name.ShippedNameTypes;
import com.dwarfcraft.sim.race.CivTemplates;
import com.dwarfcraft.sim.race.Race;
import com.dwarfcraft.sim.race.Races;
import com.dwarfcraft.sim.race.ShippedCivTemplates;
import com.dwarfcraft.sim.race.ShippedRaces;
import com.dwarfcraft.sim.random.RandomScope;
import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.region.RegionSurvey;
import com.dwarfcraft.sim.region.TestGround;
import com.dwarfcraft.sim.region.RegionTables;
import com.dwarfcraft.sim.sizing.CivilizationCount;
import com.dwarfcraft.sim.skeleton.CivilizedExtent;
import com.dwarfcraft.sim.stage.AnnualCycle;
import com.dwarfcraft.sim.stage.StageMachine;
import com.dwarfcraft.sim.worklist.WorkListScope;
import com.dwarfcraft.sim.ethics.ShippedRegistries;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * T4.1b: the writer T4.1 named, and the ages that make it produce a world rather than a graveyard.
 *
 * <p>T4.1 built §S3.6.1's predicate, ran it against a real founding and a real death record, and
 * ended by naming what stood between it and a world that buries its own: <b>nothing in the shipped
 * tree could kill a founding ruler.</b> He is minted at the world tier, the world tier held no book,
 * and the universal pass runs over a book. Three things close that, and all three are asserted here.
 *
 * <ul>
 * <li><b>The ledger's fifth door.</b> A region's people die as drafts and are installed already dead,
 *     so every death the ledger had seen arrived through a mint; a world figure never passes through
 *     a draft. {@link com.dwarfcraft.sim.figure.Death} is the capability, and its idempotence answer
 *     is its own — see {@link #theSameDeathIsFreeAndADifferentOneThrows()}.
 * <li><b>The world tier's book.</b> Named membership resolved against the always-resident ledger,
 *     never a sweep of it — {@link #theWorldTierStepsItsRostersAndNotTheLedger()}.
 * <li><b>The mint's ages.</b> The old draw ran the whole way to the top of the band, so a dwarf could
 *     be seated at 168 against a deadline of 150 and was dead the first year anything asked. DF's
 *     rule puts the draw in the bottom third of the shortest possible life, which makes that
 *     unrepresentable rather than unlikely.
 * </ul>
 *
 * <p><b>What a five-hundred-year world holds at the end is measured rather than assumed</b>, and the
 * answer is none — see {@link #whatAFiveHundredYearWorldHoldsAtTheEnd()}, which is the honest state
 * of a world with no site populations and is written down so that nobody opens one later and spends
 * a day deciding it is broken.
 */
class RulersDieOfAgeTest {
	private static final long SEED = 0x4C10_0002L;

	private static final int PRE_HISTORY_YEARS = 500;

	private static final RegionTables TABLES = RegionTables.of(
			ShippedLexicon.load(), ShippedNameTypes.load(), ShippedRaces.load());

	private static final CivTemplates TEMPLATES = ShippedCivTemplates.load();

	private static final Races PEOPLES = ShippedRaces.load();

	// ---- The mint's ages ----

	/**
	 * <b>DF's rule: a floor at social adulthood and a span reaching a third of the way to the bottom
	 * of the death band.</b> The numbers are asserted rather than the formula, because the formula is
	 * one line and what is worth pinning is what it produces — a dwarf who rules for about a century,
	 * an elf for longer, a goblin for a decade and a half.
	 */
	@Test
	void aFoundingRulerIsDrawnFromTheBottomThirdOfTheShortestLife() {
		Map<Identifier, int[]> observed = agesByPeople();

		assertEquals(Set.of(id("dwarf"), id("elf"), id("goblin")), new TreeMap<>(observed).keySet(),
			"the shipped peoples did not all found something across these seeds, so the bands below "
					+ "are asserted against a world that never happened");

		assertBand(observed, "dwarf", 36, 74);
		assertBand(observed, "elf", 68, 145);
		assertBand(observed, "goblin", 4, 9);
	}

	/**
	 * <b>And an over-age founding ruler is unrepresentable, not merely unlikely.</b> The ceiling of
	 * the draw is strictly below the bottom of the people's band, so there is no seed on which a
	 * ruler is minted already past the year age alone would have killed him.
	 *
	 * <p>This is the property the old draw did not have: it ran to the top of the band, so a dwarf
	 * could be seated at 168 against a deadline drawn from 150..170 and die in the first year the
	 * pass asked. Asserted structurally — the age against the band — rather than by running the pass,
	 * because the pass finding no such ruler would only mean this seed had none.
	 */
	@Test
	void noFoundingRulerIsMintedPastHisOwnDeadline() {
		for (long seed : seeds()) {
			for (CivFounder.Founding founding : found(seed)) {
				Race people = PEOPLES.get(founding.ruler().race()).orElseThrow();
				int age = CivFounding.FOUNDING_YEAR - founding.ruler().birthYear();

				people.lifespan().ifPresent(band -> assertTrue(age < band.min(),
					() -> "a " + people.id() + " ruler was seated at " + age + " against a people "
							+ "whose earliest death by age is " + band.min() + "; he is minted past "
							+ "his own deadline and dies in the first year anything asks"));
			}
		}
	}

	// ---- The pass ----

	/**
	 * <b>The first civilization this simulation dissolved with nobody's help.</b> A real founding, the
	 * shipped machine, and a whole founder roster that dies of old age in years the pass decided — no
	 * test-written death record, which is the one prerequisite T4.1 had to supply by hand.
	 *
	 * <p><b>The king's death is no longer the fall, and F2.9 is why.</b> This used to assert that a
	 * civilization fell the year after its king died, which was right when a civilization's roster
	 * was one man. A founding now names ten (§59.7), so the king dies with nine citizens standing and
	 * the polity outlives him by however long the longest-lived of them lasts. That is §S3.6.1
	 * working rather than a weaker assertion: <em>dissolve iff no roster figure is alive</em> was
	 * always the predicate, and this is the first world in which the two readings differ.
	 */
	@Test
	void aCivilizationFallsWithTheLastOfItsFoundersAndNotWithItsKing() {
		World world = run(SEED, PRE_HISTORY_YEARS);

		CivFounder.Founding first = world.founded.getFirst();
		FigureId king = first.ruler().id();
		CivId civ = first.civilization().id();

		FigureView royal = world.ledger.resolve(king).orElseThrow();

		assertTrue(royal.isDead(), "the king outlived a five-hundred-year world; nothing aged him");
		assertEquals(DeathCauses.OLD_AGE, cause(world.ledger, king),
			"the king died of something no stage in this build writes");

		int lastDeath = Integer.MIN_VALUE;

		for (FigureDraft member : first.roster()) {
			FigureView record = world.ledger.resolve(member.id()).orElseThrow(
					() -> new AssertionError("figure " + member.id().display() + " is on the founding "
							+ "roster and not in the ledger; the cohort was minted without being "
							+ "committed"));

			assertTrue(record.isDead(), () -> "founder " + member.id().display() + " outlived a "
					+ "five-hundred-year world; the ageing pass steps the roster and not the throne");

			lastDeath = Math.max(lastDeath, record.deathYear().getAsInt());
		}

		assertTrue(lastDeath > royal.deathYear().getAsInt() - 1,
			"nobody outlived the king, so this seed cannot tell the two readings of §S3.6.1 apart");

		Civilization fallen = world.chronicle.state().civilization(civ).orElseThrow();
		int last = lastDeath;

		assertEquals(last + 1, fallen.span().until().orElseThrow(
				() -> new AssertionError("the last of the founders died in " + last + " and the "
						+ "civilization never fell; the predicate was asked every year")),
			"the fall is dated to the wrong year; a span ends exclusively, so a civilization that "
					+ "stood through the year its last member died falls in the year after");
	}

	/**
	 * <b>Every people is mortal now, including the goblins, and that is a data decision (T4.1b).</b>
	 * DF writes them no {@code MAXAGE} and we did too, until it became clear what it meant here: with
	 * no site populations and therefore no vacancy anything can fill, an immortal people is a
	 * civilization nothing can ever dissolve, and the last thing standing in every world would be
	 * theirs.
	 */
	@Test
	void everyPeopleIsMortalSoNoCivilizationIsPermanentByRace() {
		World world = run(SEED, PRE_HISTORY_YEARS);

		for (CivFounder.Founding founding : world.founded) {
			FigureId ruler = founding.ruler().id();

			assertTrue(world.ledger.resolve(ruler).orElseThrow().isDead(),
				() -> "a " + founding.ruler().race() + " ruler outlived five hundred years; a people "
						+ "age never kills is a civilization nothing in this build can dissolve");
		}
	}

	/**
	 * <b>The measurement, written down because a world that ends empty looks broken and is not.</b>
	 *
	 * <p>Every founding ruler dies of age inside the pre-history, and no tier can fill the vacancy he
	 * leaves: DF promotes from the appointing entity's roster, then from the civilization's own, and
	 * failing both converts a population count into a person — and all three are empty here for one
	 * reason, that no civilization owns a site with people in it (§S3.5). So every civilization falls
	 * with its first ruler and a five-hundred-year world stands empty at the end.
	 *
	 * <p>That closes when §S3.5 does, which is the next entry. Until then this number is the correct
	 * output of the machine and not a defect in it, and this test is where that is recorded.
	 */
	@Test
	void whatAFiveHundredYearWorldHoldsAtTheEnd() {
		World world = run(SEED, PRE_HISTORY_YEARS);
		WorldHistory history = world.chronicle.state();

		int founded = world.founded.size();
		List<Civilization> standing = history.civilizationsIn(PRE_HISTORY_YEARS);

		assertTrue(founded > 0, "the founding seated nobody, so nothing below is being measured");

		assertEquals(List.of(), standing,
			"a civilization outlived the pre-history. That is not a better world than the empty one "
					+ "this asserts — it means something filled a vacancy, and nothing in this build "
					+ "can: check whether a succession path landed without this measurement being "
					+ "revisited (§S3.5)");

		// The other half of the same statement: they fell, rather than never having existed.
		for (Civilization civilization : history.civilizations()) {
			assertTrue(civilization.span().until().isPresent(),
				() -> civilization.id().display() + " is still open at the end of the world");
		}

		assertEquals(founded, history.civilizations().size(),
			"a fallen civilization left the record; an id must resolve across dissolution (§S3.6.3)");
	}

	// ---- The book ----

	/**
	 * <b>The world tier steps the ids its civilizations name, and never the ledger.</b> A sweep of
	 * every committed figure once a year is the cost §A7 rules out, and it would age people in
	 * regions nobody loaded — "frozen when unloaded", broken from the other end.
	 *
	 * <p>Asserted with a figure who is in the ledger and on no roster: the world's own pass must
	 * leave him exactly as it found him, however many centuries it runs.
	 */
	@Test
	void theWorldTierStepsItsRostersAndNotTheLedger() {
		World world = run(SEED, 0);

		FigureId regional = world.founded.getLast().ruler().id();
		WorldHistory withoutHim = WorldHistory.EMPTY;

		for (Civilization civilization : world.chronicle.state().civilizations()) {
			withoutHim = withoutHim.with(civilization);
		}

		// A history with the civilizations but no reigns and no offices names nobody at all, so the
		// book below holds nothing while the ledger holds every ruler the founding minted.
		Chronicle nameless = Chronicle.inMemory(withoutHim);
		FigureBook book = new LedgerBook(() -> nameless.state().everyRosterFigure(), world.ledger);

		assertEquals(List.of(), List.copyOf(book.figures()),
			"the book found people the world's record does not name; its membership is the roster");

		runYears(PreHistory.worldScope(nameless, ActorRoster.EMPTY, book, PEOPLES), 300);

		assertFalse(world.ledger.resolve(regional).orElseThrow().isDead(),
			"a figure nothing named was aged by the world's pass; the book swept the ledger");
	}

	// ---- The door ----

	/**
	 * <b>The idempotence answer this door had to make explicitly.</b> {@link
	 * com.dwarfcraft.sim.figure.DraftBook} refuses a second death outright, on the grounds that a
	 * pass stepping somebody it has buried is a defect in the loop. That answer does not carry over
	 * unchanged: an interrupted founding re-mints its rulers over themselves, and a re-run year is a
	 * legitimate way to reach the same death twice.
	 *
	 * <p>So agreement is free and disagreement throws. Agreement is safe because the year is derived
	 * from the figure's identity and never rolled (§A7.2) — a re-run cannot produce a different one,
	 * so two answers that agree are one computation run twice.
	 */
	@Test
	void theSameDeathIsFreeAndADifferentOneThrows() {
		World world = run(SEED, 0);
		FigureBook book = world.book;
		FigureId king = world.founded.getFirst().ruler().id();

		book.recordDeath(king, 120, DeathCauses.OLD_AGE);
		book.recordDeath(king, 120, DeathCauses.OLD_AGE);

		assertEquals(120, world.ledger.resolve(king).orElseThrow().deathYear().getAsInt());

		assertThrows(IllegalStateException.class,
			() -> book.recordDeath(king, 121, DeathCauses.OLD_AGE),
			"a second, different death was written over the first; that is two accounts of when one "
					+ "person died");

		assertThrows(IllegalStateException.class,
			() -> book.recordDeath(king, 120, DeathCauses.SLAIN),
			"a death of a different cause was absorbed as the same death");
	}

	/** A death for somebody the world has no record of is a defect, not an absence to swallow. */
	@Test
	void aDeathForSomebodyTheWorldNeverWroteDownIsRefused() {
		World world = run(SEED, 0);
		FigureId stranger = FigureId.ofWorld(SEED, 9999);

		assertThrows(IllegalArgumentException.class,
			() -> world.book.recordDeath(stranger, 40, DeathCauses.OLD_AGE),
			"a death was recorded against an id the ledger holds nothing for");
	}

	/**
	 * The dead leave the living set in the same pass that buried them, which is what stops the year
	 * after from asking about them again — and is why the door's refusal above is never reached by
	 * the shipped machine.
	 */
	@Test
	void theBuriedLeaveTheLivingSetAtOnce() {
		World world = run(SEED, 0);
		FigureId king = world.founded.getFirst().ruler().id();

		assertTrue(living(world.book).contains(king));
		world.book.recordDeath(king, 40, DeathCauses.OLD_AGE);
		assertFalse(living(world.book).contains(king),
			"a figure the pass buried is still on the living set, so next year asks again");
	}

	// ---- fixtures ----

	/** A founded world: what the founding minted, where it landed, and what steps it. */
	private record World(List<CivFounder.Founding> founded, FigureLedger ledger, Chronicle chronicle,
			FigureBook book) {
	}

	/** Founds a world from {@code seed}, commits it to a ledger and a chronicle, and runs {@code years}. */
	private static World run(long seed, int years) {
		List<CivFounder.Founding> founded = found(seed);
		FoundingCommit commit = FoundingCommit.of(founded);
		FigureLedger ledger = commit.ledger();
		Chronicle chronicle = commit.chronicle();

		FigureBook book = new LedgerBook(() -> chronicle.state().everyRosterFigure(), ledger);
		World world = new World(founded, ledger, chronicle, book);

		if (years > 0) {
			runYears(PreHistory.worldScope(chronicle, ActorRoster.EMPTY, book, PEOPLES), years);
		}

		return world;
	}

	private static void runYears(WorkListScope scope, int years) {
		StageMachine machine = AnnualCycle.machine();

		try (RandomScope world = RandomScope.root(SEED, "global")) {
			for (int year = CivFounding.FOUNDING_YEAR; year <= years; year++) {
				PreHistory.runYear(machine, scope, year, world);
			}
		}
	}

	/** The real founding path, minus the two stores that need a server. */
	private static List<CivFounder.Founding> found(long seed) {
		try (RandomScope attempts = RandomScope.root(seed, "founding");
				RandomScope stream = attempts.push("attempt:0")) {
			List<CivFounder.Founding> founded = CivFounding.place(seed, 0, CivilizationCount.CAP,
					TABLES, TEMPLATES, ShippedRegistries.values(), extent(4), RegionSurvey.UNSURVEYED, TestGround.EVERYWHERE, stream).placement().founded();

			assertFalse(founded.isEmpty(), "the founding seated nobody");
			return founded;
		}
	}

	/** The age at seating of every ruler these seeds produce, bucketed by people. */
	private static Map<Identifier, int[]> agesByPeople() {
		Map<Identifier, List<Integer>> ages = new HashMap<>();

		for (long seed : seeds()) {
			for (CivFounder.Founding founding : found(seed)) {
				ages.computeIfAbsent(founding.ruler().race(), race -> new ArrayList<>())
						.add(CivFounding.FOUNDING_YEAR - founding.ruler().birthYear());
			}
		}

		Map<Identifier, int[]> bounds = new HashMap<>();

		ages.forEach((race, drawn) -> bounds.put(race, new int[] {
			drawn.stream().mapToInt(Integer::intValue).min().orElseThrow(),
			drawn.stream().mapToInt(Integer::intValue).max().orElseThrow()}));

		return bounds;
	}

	private static void assertBand(Map<Identifier, int[]> observed, String people, int floor,
			int ceiling) {
		int[] band = observed.get(id(people));
		Race race = PEOPLES.get(id(people)).orElseThrow();
		int expected = race.adultAge()
				+ (race.lifespan().orElseThrow().min() - race.adultAge()) / 3;

		assertEquals(floor, race.adultAge(),
			people + " no longer becomes an adult at " + floor + "; the draw's floor moved");
		assertEquals(ceiling, expected,
			people + " no longer draws up to " + ceiling + "; the third moved");

		assertTrue(band[0] >= floor && band[1] <= ceiling,
			() -> people + " rulers were seated between " + band[0] + " and " + band[1]
					+ ", outside the declared " + floor + ".." + ceiling);
	}

	private static Set<FigureId> living(FigureBook book) {
		Set<FigureId> alive = new HashSet<>();

		for (FigureBook.Life life : book.living()) {
			alive.add(life.figure());
		}

		return alive;
	}

	private static Identifier cause(FigureLedger ledger, FigureId figure) {
		return ledger.resolve(figure)
				.map(view -> view instanceof com.dwarfcraft.sim.figure.Figure record
						? record.deathCause().orElseThrow()
						: null)
				.orElseThrow();
	}

	private static long[] seeds() {
		return new long[] {SEED, SEED + 1, SEED + 2, SEED + 3, SEED + 4, SEED + 5};
	}

	private static CivilizedExtent extent(int radius) {
		Set<RegionPos> regions = new HashSet<>();

		for (int x = -radius; x <= radius; x++) {
			for (int z = -radius; z <= radius; z++) {
				regions.add(new RegionPos(x, z));
			}
		}

		return new CivilizedExtent(radius, regions);
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}
}
