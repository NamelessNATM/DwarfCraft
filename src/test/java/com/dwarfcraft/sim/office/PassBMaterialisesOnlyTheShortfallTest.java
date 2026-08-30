package com.dwarfcraft.sim.office;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SeatId;
import com.dwarfcraft.sim.race.CivTemplate;
import com.dwarfcraft.sim.race.CivTemplates;
import com.dwarfcraft.sim.race.ShippedCivTemplates;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * V1.2's done-criteria (§4.2): an office with no seats gets them, an office with seats gets no
 * duplicates, an office whose threshold is unmet produces a seat no tier visits, and a superseded
 * office produces nothing and is invisible to every later tier.
 *
 * <p>The last two are the pair this pass exists to keep apart. Both are "the cascade never sees it",
 * and they are different absences: the inactive seat is a record with an identity that is retried
 * every year until its settlement grows, and the superseded office is a declaration that was never
 * materialised at all. A pass that produced no record in either case would pass three of these tests
 * and lose a seat's history the first time a town crossed a threshold.
 */
class PassBMaterialisesOnlyTheShortfallTest {
	private static final long SEED = 0x5EA7_0012L;

	private static final CivId MOUNTAINHOME = CivId.of(SEED, 0);
	private static final CivId NEIGHBOUR = CivId.of(SEED, 1);

	private static final RegionId REGION = RegionId.of(SEED, 4, -2);
	private static final FigureId KING = FigureId.of(REGION, 0);

	private static final Identifier THRONE = dwarfcraft("throne");
	private static final Identifier CAPTAIN = dwarfcraft("captain");
	private static final Identifier CLERK = dwarfcraft("clerk");

	/** The clerk needs five people, the captain ten; the throne is seated from the founding. */
	private static final Offices TABLE = table(new Office(THRONE, Office.MOST_SENIOR, 0),
			new Office(CAPTAIN, 40, 10), new Office(CLERK, 80, 5));

	private static final List<Identifier> ROSTER = List.of(CAPTAIN, THRONE, CLERK);

	private static final int A_FULL_TOWN = 20;

	/**
	 * <b>The criterion.</b> An entity whose offices have never been materialised comes out of one
	 * pass with a seat for each, all of them vacant, all of them on the queue, and in Pass A's order
	 * — the clerk's seat is the first one the cascade will be handed and the throne is last.
	 */
	@Test
	void anOfficeWithNoSeatsGetsThem() {
		SeatScan scan = scan(List.of(), A_FULL_TOWN);

		assertEquals(List.of(CLERK, CAPTAIN, THRONE), offices(scan.seats()));
		assertTrue(scan.seats().stream().allMatch(Seat::isVacant));
		assertFalse(scan.seats().stream().anyMatch(Seat::wasEverHeld));
		assertEquals(List.of(CLERK, CAPTAIN, THRONE), offices(scan.vacancies()));
		assertTrue(scan.receivedOffices());

		// And the seats are the ones the triple names, not a fresh identity per pass.
		assertEquals(SeatId.of(MOUNTAINHOME, THRONE, 0), scan.seatsOf(THRONE).getFirst().id());
	}

	/**
	 * <b>The second criterion.</b> The pass is annual, so the case that matters is the second year:
	 * every office already has its seat, the shortfall is zero, and what comes out is the same three
	 * records rather than three more.
	 */
	@Test
	void anOfficeWithSeatsGetsNoDuplicates() {
		SeatScan first = scan(List.of(), A_FULL_TOWN);
		SeatScan second = scan(first.seats(), A_FULL_TOWN);

		assertEquals(first.seats(), second.seats());
		assertEquals(1, second.seatsOf(THRONE).size());
		assertEquals(first.vacancies(), second.vacancies());
	}

	/**
	 * A seat somebody is sitting in is counted and dropped: no second seat is allocated beside the
	 * holder, and the office is not offered to a cascade that would seat a rival in it.
	 */
	@Test
	void anOccupiedSeatIsCountedAndDropped() {
		Seat held = Seat.materialised(MOUNTAINHOME, THRONE, 0).activated().install(KING);

		SeatScan scan = scan(List.of(held), A_FULL_TOWN);

		assertEquals(List.of(held), scan.seatsOf(THRONE));
		assertEquals(List.of(CLERK, CAPTAIN), offices(scan.vacancies()));
	}

	/**
	 * A vacated seat is counted and enqueued — the same record, carrying the departed holder the heir
	 * arm searches from (§6), and not a fresh one materialised beside it.
	 */
	@Test
	void aVacatedSeatIsCountedAndEnqueued() {
		Seat.Vacant vacated = Seat.materialised(MOUNTAINHOME, THRONE, 0).activated().install(KING)
				.vacate();

		SeatScan scan = scan(List.of(vacated), A_FULL_TOWN);

		assertEquals(List.of(vacated), scan.seatsOf(THRONE));
		assertTrue(scan.vacancies().contains(vacated));
		assertEquals(1, scan.seatsOf(THRONE).size());
	}

	/**
	 * <b>The third criterion.</b> A hamlet of three meets the throne's requirement of nobody and
	 * neither of the other two: the clerk and the captain get seats, the seats exist, and no tier is
	 * handed them.
	 */
	@Test
	void anOfficeWhoseThresholdIsUnmetProducesASeatNoTierVisits() {
		SeatScan scan = scan(List.of(), 3);

		assertEquals(List.of(CLERK, CAPTAIN, THRONE), offices(scan.seats()));
		assertFalse(scan.seatsOf(CLERK).getFirst().active());
		assertFalse(scan.seatsOf(CAPTAIN).getFirst().active());
		assertTrue(scan.seatsOf(THRONE).getFirst().active());

		assertEquals(List.of(THRONE), offices(scan.vacancies()));
	}

	/**
	 * And it is the <em>same</em> seat that activates when the settlement grows, which is the reason
	 * the inactive record is materialised rather than withheld: a seat withheld until its threshold
	 * was met would be born in the year the town crossed it and would carry no last holder from
	 * before.
	 */
	@Test
	void theSeatThatWasWaitingIsTheSeatThatActivates() {
		SeatScan waiting = scan(List.of(), 3);
		SeatScan grown = scan(waiting.seats(), 6);

		assertEquals(waiting.seatsOf(CLERK).getFirst().id(), grown.seatsOf(CLERK).getFirst().id());
		assertTrue(grown.seatsOf(CLERK).getFirst().active());
		assertEquals(List.of(CLERK, THRONE), offices(grown.vacancies()));

		// §8.1: nothing un-qualifies. The town empties out again and the clerk keeps their seat.
		SeatScan shrunk = scan(grown.seats(), 0);

		assertTrue(shrunk.seatsOf(CLERK).getFirst().active());
		assertEquals(List.of(CLERK, THRONE), offices(shrunk.vacancies()));
	}

	/**
	 * <b>The fourth criterion.</b> A superseded office produces nothing: no seat, no queue entry, and
	 * not even the stamp when it is the only office there was.
	 */
	@Test
	void aSupersededOfficeProducesNothing() {
		SeatScan scan = SeatScan.of(MOUNTAINHOME, OfficeOrder.leastSeniorFirst(ROSTER, TABLE),
				List.of(), A_FULL_TOWN, Set.of(CAPTAIN));

		assertEquals(List.of(CLERK, THRONE), offices(scan.seats()));
		assertEquals(List.of(CLERK, THRONE), offices(scan.vacancies()));
		assertTrue(scan.seatsOf(CAPTAIN).isEmpty());

		SeatScan nothingButSuperseded = SeatScan.of(MOUNTAINHOME,
				OfficeOrder.leastSeniorFirst(List.of(CAPTAIN), TABLE), List.of(), A_FULL_TOWN,
				Set.of(CAPTAIN));

		assertTrue(nothingButSuperseded.seats().isEmpty());
		assertFalse(nothingButSuperseded.receivedOffices(),
				"an entity whose every office was retired received none of them");
	}

	/**
	 * And an office superseded after it was seated keeps its seat, unvisited. The holder stays in the
	 * record — a demotion is a write the held setter makes, not something the skip does by omission —
	 * and no cascade is ever offered the seat again.
	 */
	@Test
	void aSupersededOfficeIsInvisibleToEveryLaterTier() {
		Seat.Vacant vacated = Seat.materialised(MOUNTAINHOME, CAPTAIN, 0).activated().install(KING)
				.vacate();

		SeatScan scan = SeatScan.of(MOUNTAINHOME, OfficeOrder.leastSeniorFirst(ROSTER, TABLE),
				List.of(vacated), A_FULL_TOWN, Set.of(CAPTAIN));

		assertEquals(List.of(vacated), scan.seatsOf(CAPTAIN), "a skipped office's seat is not deleted");
		assertEquals(List.of(CLERK, THRONE), offices(scan.vacancies()));
		assertFalse(scan.vacancies().contains(vacated));
	}

	/**
	 * A seat of an office the roster no longer names is carried through the same way. Nothing in this
	 * tree deletes a seat, and a pass that dropped what it did not recognise would lose the record of
	 * who last held an office a template stopped declaring.
	 */
	@Test
	void aSeatOfAnUndeclaredOfficeIsCarriedThroughRatherThanDropped() {
		Seat.Vacant retired = Seat.materialised(MOUNTAINHOME, dwarfcraft("standard_bearer"), 0)
				.activated().install(KING).vacate();

		SeatScan scan = scan(List.of(retired), A_FULL_TOWN);

		assertTrue(scan.seats().contains(retired));
		assertEquals(List.of(CLERK, CAPTAIN, THRONE), offices(scan.vacancies()));
	}

	/** Somebody else's seat is not this entity's shortfall, and being handed one is a bug at once. */
	@Test
	void aSeatOfAnotherEntityIsRefused() {
		Seat theirs = Seat.materialised(NEIGHBOUR, THRONE, 0);

		assertThrows(IllegalArgumentException.class, () -> scan(List.of(theirs), A_FULL_TOWN));
	}

	/**
	 * Two records at one index are one {@link SeatId} naming two seats, which no later pass could
	 * resolve. Refused where it is readable rather than at the fill that would pick one of them.
	 */
	@Test
	void twoSeatsAtOneIndexAreRefused() {
		Seat first = Seat.materialised(MOUNTAINHOME, THRONE, 0);
		Seat second = Seat.materialised(MOUNTAINHOME, THRONE, 0).install(KING);

		assertThrows(IllegalArgumentException.class, () -> scan(List.of(first, second), A_FULL_TOWN));
	}

	/**
	 * The shipped mountain roster through the real loaders: five offices, five seats, and the queue
	 * running from the diplomat to the throne.
	 */
	@Test
	void theShippedMountainRosterIsMaterialisedInFull() {
		CivTemplates templates = ShippedCivTemplates.load();
		Offices offices = ShippedOffices.load();
		CivTemplate mountain = templates.get(dwarfcraft("mountain")).orElseThrow();

		SeatScan scan = SeatScan.of(MOUNTAINHOME,
				OfficeOrder.leastSeniorFirst(mountain.positions(), offices), List.of(), A_FULL_TOWN,
				Set.of());

		assertEquals(List.of(dwarfcraft("diplomat"), dwarfcraft("broker"), dwarfcraft("hammerer"),
				dwarfcraft("general"), dwarfcraft("monarch")), offices(scan.vacancies()));
		assertEquals(mountain.lawMakingOffice(), scan.vacancies().getLast().office(),
				"the throne is the last seat the cascade is offered (§4.1)");
	}

	private static SeatScan scan(List<Seat> existing, int population) {
		return SeatScan.of(MOUNTAINHOME, OfficeOrder.leastSeniorFirst(ROSTER, TABLE), existing,
				population, Set.of());
	}

	private static List<Identifier> offices(List<? extends Seat> seats) {
		return seats.stream().map(Seat::office).toList();
	}

	private static Offices table(Office... entries) {
		Map<Identifier, Office> byId = new LinkedHashMap<>();

		for (Office entry : entries) {
			byId.put(entry.id(), entry);
		}

		return Offices.of(byId);
	}

	private static Identifier dwarfcraft(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}
}
