package com.dwarfcraft.sim.history;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.DwarfCraft;
import com.dwarfcraft.sim.actor.ActorRoster;
import com.dwarfcraft.sim.ethics.ShippedRegistries;
import com.dwarfcraft.sim.figure.Figure;
import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.figure.FigureView;
import com.dwarfcraft.sim.figure.LedgerBook;
import com.dwarfcraft.sim.figure.RelationBook;
import com.dwarfcraft.sim.figure.Relations;
import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SeatId;
import com.dwarfcraft.sim.lexicon.ShippedLexicon;
import com.dwarfcraft.sim.name.ShippedNameTypes;
import com.dwarfcraft.sim.office.Offices;
import com.dwarfcraft.sim.office.Opening;
import com.dwarfcraft.sim.office.Polity;
import com.dwarfcraft.sim.office.SeatBookData;
import com.dwarfcraft.sim.office.SeatFill;
import com.dwarfcraft.sim.office.ShippedOffices;
import com.dwarfcraft.sim.office.Succession;
import com.dwarfcraft.sim.office.SuccessionPass;
import com.dwarfcraft.sim.race.Race;
import com.dwarfcraft.sim.race.Races;
import com.dwarfcraft.sim.race.ShippedCivTemplates;
import com.dwarfcraft.sim.race.ShippedRaces;
import com.dwarfcraft.sim.random.RandomScope;
import com.dwarfcraft.sim.region.RegionSurvey;
import com.dwarfcraft.sim.region.RegionTables;
import com.dwarfcraft.sim.region.TestGround;
import com.dwarfcraft.sim.site.SiteHoldings;
import com.dwarfcraft.sim.sizing.CivilizationCount;
import com.dwarfcraft.sim.sizing.WorldShape;
import com.dwarfcraft.sim.skeleton.Skeleton;
import com.dwarfcraft.sim.skeleton.SkeletonGenerator;
import com.dwarfcraft.sim.stage.AnnualCycle;
import com.dwarfcraft.sim.stage.StageMachine;
import com.dwarfcraft.sim.worklist.WorkListScope;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * V10.2: <b>the five-hundred-year measurement, re-taken now that seats are refilled</b> (§11).
 *
 * <p>{@code RulersDieOfAgeTest} used to end with {@code whatAFiveHundredYearWorldHoldsAtTheEnd},
 * which asserted that <em>every</em> civilization was gone by year 500 and said in its own message
 * that a survivor meant something had filled a vacancy and this measurement had not been revisited.
 * That was the correct output of a world in which nothing could: every scope inherited
 * {@link Succession#none()}, so a founding ruler died and his throne stayed empty until his last
 * citizen followed him.
 *
 * <p>§11 asks for it to be <b>revisited rather than silently inverted</b>, and the difference
 * matters. "At least one civilization survives" is the old assertion with its sign flipped: it goes
 * green on a world that limps to year 500 with one polity holding one seat, and it says nothing
 * about whether the pass is working. So what is asserted here is the <em>mechanism</em> — that seats
 * change hands, that everybody seated was old enough to be, that the standing polities are exactly
 * the ones with somebody left alive — and what is reported is the three numbers §11 names: reign
 * lengths, ages at seating, and how many polities are alive at 300 and at 500.
 *
 * <h2>The old world is the control rather than the deleted assertion</h2>
 *
 * <p>The same founding is run twice, once under {@link CivSuccession} and once under
 * {@link Succession#none()}, and <b>the old measurement is asserted on the control</b>: with no
 * succession this world still ends empty, exactly as it did before. That keeps the old fact in the
 * tree as a fact rather than as a fixture somebody edited, and it is what gives the new numbers a
 * denominator — a survivor is only a finding about the pass if the same world without the pass has
 * none. It is V7.4's shape for asserting an absence, applied to a measurement.
 *
 * <h2>Where the reigns come from</h2>
 *
 * <p>Nowhere in a store: {@code SuccessionStep} deliberately does not write an
 * {@link Incumbency} for a fill, because {@code Incumbency} is typed on a civilization and a
 * government's fill would have nowhere to go. So the tenures are observed as they happen, through a
 * {@link SeatFill} wrapper that records who took which seat in which year and decides nothing — the
 * same seam the succession census observes through, and for the same reason: the pass is production's
 * and the reading is beside it. A tenure ends at the earlier of its holder's death and the year the
 * seat was next filled, and one still standing at the end is measured to the end of the world.
 */
class TheFiveHundredYearMeasurementTest {
	private static final Logger LOGGER = LoggerFactory.getLogger(DwarfCraft.MOD_ID);

	/** The seed the censuses read, so a finding here and a finding there are about one world. */
	private static final long WORLD_SEED = 0x5EED_0F_DEC1_5105L;

	private static final int PRE_HISTORY_YEARS = 500;

	/** The year §11 asks for beside the end, and the span the succession census is taken over. */
	private static final int MIDPOINT = 300;

	private static final WorldShape SHAPE = WorldShape.DEFAULT;

	private static final RegionTables TABLES = RegionTables.of(
			ShippedLexicon.load(), ShippedNameTypes.load(), ShippedRaces.load());

	private static final Races PEOPLES = ShippedRaces.load();

	/**
	 * <b>The measurement.</b> Reign lengths, ages at seating, and the polities alive at 300 and 500,
	 * against the same world with no succession under it.
	 *
	 * <p>Reported rather than asserted as numbers — they are tuning outputs and a test that pinned
	 * them would go red on every deliberate change to an office template. What is asserted is that
	 * they are numbers about a world where the pass ran: seats changed hands, and they changed hands
	 * into people who could hold them.
	 */
	@Test
	void aFiveHundredYearWorldIsMeasuredRatherThanAssertedEmpty() {
		Run stepped = run(true);
		Run control = run(false);

		assertFalse(stepped.tenures.isEmpty(),
			"no seat changed hands in five hundred years; the per-civ step never found a succession "
					+ "to step and the numbers below would be a world with no pass in it (§4.2)");

		report(stepped, control);

		// The old measurement, kept as the control: with nothing able to fill a vacancy, every
		// civilization still falls with the last of its founders and the world still ends empty.
		assertEquals(List.of(), control.standingIn(PRE_HISTORY_YEARS),
			"a civilization outlived a five-hundred-year pre-history with no succession under it. "
					+ "Nothing in that world can fill a vacancy, so this is the same finding the old "
					+ "assertion reported: something filled one, and the measurement beside it has "
					+ "to be revisited rather than refreshed");

		assertNotEquals(control.standingIn(PRE_HISTORY_YEARS).size(),
			stepped.standingIn(PRE_HISTORY_YEARS).size(),
			"the world with succession ended exactly as the world without it did. Every seat the "
					+ "cascade filled left the polity standing no longer than its founders did, "
					+ "which is the pass running and changing nothing (§7)");
	}

	/**
	 * <b>Everybody the pass seated was old enough to hold the office.</b> Five hundred years of real
	 * fills against every people's own {@code adult_age}, which is the threshold the gate list reads
	 * (§6.2) and the one tier 2's pool filter reads (§7.2) — two rules that agree by sharing the
	 * number rather than by both being right.
	 *
	 * <p>The invariant worth asserting over a measurement, because a child on a throne is a defect
	 * whatever the reign lengths say, and because tier 3 mints its strangers with an age of its own
	 * ({@code AdultBand}) rather than through either of those two doors.
	 */
	@Test
	void nobodyWasSeatedBeforeTheirPeoplesAdulthood() {
		Run stepped = run(true);

		assertFalse(stepped.tenures.isEmpty(), "nothing was seated, so nothing is being checked");

		for (Tenure tenure : stepped.tenures) {
			FigureView record = stepped.ledger.resolve(tenure.figure()).orElseThrow();
			Race people = PEOPLES.get(((Figure) record).race()).orElseThrow();
			int age = tenure.from() - ((Figure) record).birthYear();

			assertTrue(people.isAdult(age),
				() -> "a " + people.id() + " was seated in " + tenure.office() + " at " + age
						+ ", below their people's adulthood at " + people.adultAge() + "; the gate "
						+ "list and tier 2's pool both read that threshold and tier 3 mints across "
						+ "the adult band, so a child in a seat is a hole in one of the three");

			assertTrue(age >= 0, () -> "somebody was seated in " + tenure.from() + ", before they "
					+ "were born in " + ((Figure) record).birthYear());
		}
	}

	/**
	 * <b>The record and the predicate agree about who is still standing.</b> §S3.6.1 is <em>dissolve
	 * iff no roster figure is alive</em>, and with the cascade minting new members into rosters for
	 * five centuries the two halves of that are written by different systems: the chronicle's spans
	 * by the dissolution stage, the rosters by tier 3's membership link.
	 *
	 * <p>So a civilization the record calls standing has to have somebody alive on it, and one it
	 * calls fallen has to have nobody. A world in which those disagree is one where a polity is
	 * being kept alive by a person nothing can find, or buried with its citizens still in it.
	 */
	@Test
	void aStandingCivilizationIsOneWithSomebodyStillAlive() {
		Run stepped = run(true);
		List<CivId> standing = stepped.standingIn(PRE_HISTORY_YEARS);

		for (CivId civ : stepped.civilizations()) {
			boolean alive = stepped.living(civ) > 0;

			assertEquals(standing.contains(civ), alive,
				() -> civ.display() + " is " + (standing.contains(civ) ? "standing" : "fallen")
						+ " at year " + PRE_HISTORY_YEARS + " with " + stepped.living(civ)
						+ " of its " + stepped.chronicle.state().rosterOf(civ).size()
						+ " roster figures alive; §S3.6.1 is dissolve iff nobody is");
		}
	}

	// ---- the run ----

	/** What the measurement is taken off. */
	private record Run(List<CivId> founded, Chronicle chronicle, FigureLedger ledger,
			SeatBookData seats, List<Tenure> tenures) {
		List<CivId> standingIn(int year) {
			List<CivId> standing = new ArrayList<>();

			for (Civilization civilization : chronicle.state().civilizationsIn(year)) {
				standing.add(civilization.id());
			}

			return standing;
		}

		List<CivId> civilizations() {
			return founded;
		}

		/** How many of {@code civ}'s roster the ledger still answers alive for. */
		int living(CivId civ) {
			int alive = 0;

			for (FigureId member : chronicle.state().rosterOf(civ)) {
				if (ledger.resolve(member).filter(view -> !view.isDead()).isPresent()) {
					alive++;
				}
			}

			return alive;
		}

		/** Seats standing held at the end, over seats standing at all. */
		int[] seated() {
			int standing = 0;
			int held = 0;

			for (SeatBookData.Standing entry : seats.entries()) {
				for (com.dwarfcraft.sim.office.Seat seat : entry.seats()) {
					standing++;
					held += seat.current().isPresent() ? 1 : 0;
				}
			}

			return new int[] {standing, held};
		}
	}

	/**
	 * One tenure as the run observed it: who took which seat, in which year, and when they stopped
	 * holding it.
	 *
	 * @param until the earlier of the holder's death and the year the seat was next filled, or the
	 *        end of the world for one still standing. Not read off a store, because a fill writes no
	 *        {@link Incumbency} (see the class note)
	 */
	private record Tenure(int from, SeatId seat, Identifier office, FigureId figure, int until) {
		int reign() {
			return until - from;
		}
	}

	/** A world founded through the production path and stepped for five hundred years. */
	private static Run run(boolean stepped) {
		Skeleton skeleton = SkeletonGenerator.generate(WORLD_SEED, SHAPE.over(PRE_HISTORY_YEARS));
		CivFounding.Roster placed = place(skeleton);
		FoundingCommit commit = FoundingCommit.of(placed);

		SeatBookData seats = new SeatBookData();
		Relations relations = new RelationBook();
		SiteHoldings holdings = new SiteHoldings(commit.sites(), commit.pools());
		Races races = ShippedRaces.load();

		List<Seating> seatings = new ArrayList<>();
		Succession succession = stepped
				? new Observed(new CivSuccession(commit.chronicle(), seats,
						ShippedCivTemplates.load(), ShippedOffices.load(), commit.ledger(),
						relations, races, holdings, commit.pools()::population,
						TABLES.requireLexicon(), TABLES.requireGrammar()), seatings)
				: Succession.none();

		WorkListScope scope = PreHistory.worldScope(commit.chronicle(), ActorRoster.EMPTY,
				new LedgerBook(() -> commit.chronicle().state().everyRosterFigure(), commit.ledger()),
				races, succession);

		StageMachine machine = AnnualCycle.machine();

		try (RandomScope world = RandomScope.root(WORLD_SEED, scope.name())) {
			for (int year = CivFounding.FOUNDING_YEAR; year <= PRE_HISTORY_YEARS; year++) {
				PreHistory.runYear(machine, scope, year, world);
			}
		}

		List<CivId> founded = new ArrayList<>();

		for (CivFounder.Founding founding : placed.founded()) {
			if (!founded.contains(founding.civilization().id())) {
				founded.add(founding.civilization().id());
			}
		}

		return new Run(founded, commit.chronicle(), commit.ledger(), seats,
				tenures(seatings, commit.ledger()));
	}

	/**
	 * The seatings closed into tenures.
	 *
	 * <p>A tenure ends at the earlier of two dates, because two things end one in this world: the
	 * holder dies (§5's first route), or the seat is filled again under them, which is what a
	 * promotion's resignation looks like from outside (§5's second). Whichever came first is when
	 * they stopped holding it; a holder still alive with nobody after them held it to the end.
	 */
	private static List<Tenure> tenures(List<Seating> seatings, FigureLedger ledger) {
		Map<SeatId, Integer> refilled = new LinkedHashMap<>();
		List<Tenure> tenures = new ArrayList<>();

		for (int index = seatings.size() - 1; index >= 0; index--) {
			Seating seating = seatings.get(index);
			Integer next = refilled.put(seating.seat(), seating.year());
			int died = ledger.resolve(seating.figure())
					.flatMap(view -> view.deathYear().isPresent()
							? Optional.of(view.deathYear().getAsInt())
							: Optional.<Integer>empty())
					.orElse(PRE_HISTORY_YEARS);

			tenures.add(new Tenure(seating.year(), seating.seat(), seating.office(),
					seating.figure(), Math.min(died, next == null ? PRE_HISTORY_YEARS : next - 1)));
		}

		return List.copyOf(tenures.reversed());
	}

	/** The placement, through the reject-and-re-roll loop the shipped founding runs it in (§S3.3). */
	private static CivFounding.Roster place(Skeleton skeleton) {
		int asked = CivilizationCount.defaultFor(SHAPE);

		return FoundingAttempts.found(WORLD_SEED, RejectPolicy.DEFAULT, FoundingAbort.never(),
				FoundingWatch.none(),
				(stream, attempt) -> CivFounding.place(WORLD_SEED, 0, asked, TABLES,
						ShippedCivTemplates.load(), ShippedRegistries.values(), skeleton.extent(),
						RegionSurvey.UNSURVEYED, TestGround.EVERYWHERE, stream),
				FoundingAttempts.Years.none()).world();
	}

	// ---- the reading ----

	/** Somebody took a seat: the three facts a tenure is closed out of. */
	private record Seating(int year, SeatId seat, Identifier office, FigureId figure) {
	}

	/**
	 * The production succession with every fill written down, and nothing else changed.
	 *
	 * <p>It decides nothing and spends nothing: the arms are the delegate's, the stream is handed
	 * through untouched, and the only thing that happens here is that an answer is noted on its way
	 * back. A wrapper that rebuilt an arm would be measuring reigns in another world.
	 */
	private record Observed(CivSuccession delegate, List<Seating> seatings) implements Succession {
		@Override
		public boolean isEmpty() {
			return delegate.isEmpty();
		}

		@Override
		public Optional<Polity> at(com.dwarfcraft.sim.id.EntityId entity, int year) {
			return delegate.at(entity, year);
		}

		@Override
		public void store(Polity polity) {
			delegate.store(polity);
		}

		@Override
		public Offices offices() {
			return delegate.offices();
		}

		@Override
		public SuccessionPass.Figures figures() {
			return delegate.figures();
		}

		@Override
		public SeatFill arms(RandomSource random) {
			SeatFill real = delegate.arms(random);

			return new SeatFill() {
				@Override
				public Optional<FigureId> byDeclaredRule(Opening opening,
						Optional<FigureView> departing) {
					return note(opening, real.byDeclaredRule(opening, departing));
				}

				@Override
				public Optional<FigureId> byCascade(Opening opening) {
					return note(opening, real.byCascade(opening));
				}

				private Optional<FigureId> note(Opening opening, Optional<FigureId> answer) {
					answer.ifPresent(figure -> seatings.add(new Seating(opening.year(),
							opening.seat().id(), opening.seat().office(), figure)));

					return answer;
				}
			};
		}
	}

	/** The three numbers §11 names, and what the world they were taken in looks like. */
	private static void report(Run stepped, Run control) {
		int[] seats = stepped.seated();

		LOGGER.info("the five-hundred-year measurement, seed 0x{}, {}",
			Long.toHexString(WORLD_SEED), SHAPE);
		LOGGER.info("  polities alive: {} of {} at year {}, {} at year {} — against {} and {} with "
				+ "no succession",
			stepped.standingIn(MIDPOINT).size(), stepped.civilizations().size(), MIDPOINT,
			stepped.standingIn(PRE_HISTORY_YEARS).size(), PRE_HISTORY_YEARS,
			control.standingIn(MIDPOINT).size(), control.standingIn(PRE_HISTORY_YEARS).size());
		LOGGER.info("  seats at year {}: {} standing, {} held", PRE_HISTORY_YEARS, seats[0],
			seats[1]);
		LOGGER.info("  tenures: {}", stepped.tenures.size());

		Map<Identifier, List<Integer>> reigns = new LinkedHashMap<>();
		Map<Identifier, List<Integer>> ages = new LinkedHashMap<>();

		for (Tenure tenure : stepped.tenures) {
			Figure record = (Figure) stepped.ledger.resolve(tenure.figure()).orElseThrow();

			reigns.computeIfAbsent(record.race(), race -> new ArrayList<>()).add(tenure.reign());
			ages.computeIfAbsent(record.race(), race -> new ArrayList<>())
					.add(tenure.from() - record.birthYear());
		}

		reigns.forEach((race, held) -> LOGGER.info("  reign, {}: {}", race, spread(held)));
		ages.forEach((race, aged) -> LOGGER.info("  age at seating, {}: {}", race, spread(aged)));

		Map<Identifier, Integer> byOffice = new LinkedHashMap<>();

		for (Tenure tenure : stepped.tenures) {
			byOffice.merge(tenure.office(), 1, Integer::sum);
		}

		LOGGER.info("  tenures per office: {}", byOffice);
	}

	/** Min, median and max, which is what a distribution says in one line. */
	private static String spread(List<Integer> values) {
		List<Integer> sorted = new ArrayList<>(values);
		sorted.sort(null);

		return sorted.getFirst() + " / " + sorted.get(sorted.size() / 2) + " / " + sorted.getLast()
				+ " over " + sorted.size();
	}
}
