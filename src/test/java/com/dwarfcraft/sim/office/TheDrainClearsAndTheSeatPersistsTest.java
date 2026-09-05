package com.dwarfcraft.sim.office;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.figure.FigureView;
import com.dwarfcraft.sim.figure.Tombstone;
import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.EntityId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.GovernmentId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SeatId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.name.Name;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;

/**
 * V1.3's done-criteria (§4.3, §4.4): the queue clears every pass and does not accumulate, the empty
 * seat is what persists, and a departing holder the record can no longer produce degrades to empty
 * rather than throwing.
 *
 * <p>Every one of the three is asserted against {@link SeatFill#NOBODY} as well as against an arm
 * that fills things, and that pairing is the point. A walk that cleared its queue only when somebody
 * was found would pass a suite written against a full world and accumulate in exactly the years a
 * polity has nobody left — which is the state entry 59's five-hundred-year census says every
 * civilization ends in.
 */
class TheDrainClearsAndTheSeatPersistsTest {
	private static final long SEED = 0x5EA7_0013L;

	private static final RegionId REGION = RegionId.of(SEED, 4, -2);

	private static final CivId MOUNTAINHOME = CivId.of(SEED, 0);
	private static final CivId NEIGHBOUR = CivId.of(SEED, 1);
	private static final GovernmentId TOWN_HALL = GovernmentId.of(SiteId.of(REGION, 0), 0);

	private static final FigureId KING = FigureId.of(REGION, 0);
	private static final FigureId HEIR = FigureId.of(REGION, 1);
	private static final FigureId STRANGER = FigureId.of(REGION, 2);

	private static final Identifier THRONE = dwarfcraft("throne");
	private static final Identifier CAPTAIN = dwarfcraft("captain");
	private static final Identifier CLERK = dwarfcraft("clerk");

	/** The clerk needs five people, the captain ten; the throne is seated from the founding. */
	private static final Offices TABLE = table(new Office(THRONE, Office.MOST_SENIOR, 0),
			new Office(CAPTAIN, 40, 10), new Office(CLERK, 80, 5));

	private static final List<Identifier> ROSTER = List.of(CAPTAIN, THRONE, CLERK);

	private static final int A_FULL_TOWN = 20;
	private static final int YEAR = 40;

	/** Nobody is on file at all, which is the case the degrade is written for. */
	private static final SuccessionPass.Figures FORGOTTEN = id -> Optional.empty();

	/**
	 * <b>The first criterion.</b> Three seats fall empty, the arms find nobody for any of them, and
	 * the queue is gone anyway. Then a decade of passes over the same polity, still with nobody to
	 * seat, and there is never more than nothing on it.
	 */
	@Test
	void theQueueClearsEveryPassAndDoesNotAccumulate() {
		Polity vacated = vacate(seated(KING, HEIR, STRANGER), THRONE, CAPTAIN, CLERK);

		assertEquals(3, vacated.queue().size());

		SuccessionPass pass = run(vacated, SeatFill.NOBODY);

		assertTrue(pass.queue().isEmpty(), "the drain clears its queue however the entries went");
		assertEquals(3, pass.stillVacant().size(), "and what it did not fill is still empty");

		Polity polity = vacated;

		for (int year = YEAR; year < YEAR + 10; year++) {
			SuccessionPass annual = run(polity, SeatFill.NOBODY);

			polity = polity.after(annual, year + 1, A_FULL_TOWN);

			assertTrue(polity.queue().isEmpty(), "year " + year + " carried a queue entry forward");
			assertEquals(3, polity.seats().size(), "year " + year + " materialised a seat twice");
		}
	}

	/**
	 * <b>The second criterion.</b> The seat is what survives the drain, and it survives it whole: the
	 * same id, still vacant, still active, still naming the king who was carried out of it — which is
	 * the record the heir arm searches from next year and the year after.
	 */
	@Test
	void theEmptySeatIsWhatPersists() {
		Polity vacated = vacate(seated(KING, null, null), THRONE);
		SeatId throne = SeatId.of(MOUNTAINHOME, THRONE, 0);

		SuccessionPass pass = run(vacated, SeatFill.NOBODY);

		Seat.Vacant left = (Seat.Vacant) seat(pass, throne);

		assertTrue(left.isVacant());
		assertTrue(left.active());
		assertEquals(Optional.of(KING), left.lastHolder(), "the departed holder is what the seat is "
				+ "for; a queue entry that carried the vacancy would have taken them with it");

		// And it is offered again next year, out of the seat alone — nothing was pushed to make that
		// happen, because the queue is empty and the seat is the thing that persisted.
		Recorder second = new Recorder();

		run(vacated.after(pass, YEAR + 1, A_FULL_TOWN), second);

		assertEquals(List.of(SeatId.of(MOUNTAINHOME, CLERK, 0), SeatId.of(MOUNTAINHOME, CAPTAIN, 0),
				throne), second.cascade);
		assertEquals(List.of(), second.declaredRule, "nothing re-enqueued a seat that was already "
				+ "empty; the residue is how a vacancy is retried (§4.4)");
	}

	/**
	 * <b>The third criterion.</b> The ledger has forgotten the king entirely. The drain still runs
	 * the office's declared rule on the seat he left, hands it an empty departing holder, and the
	 * entity's year completes.
	 */
	@Test
	void aDepartingHolderTheRecordCanNoLongerProduceDegradesToEmpty() {
		Polity vacated = vacate(seated(KING, null, null), THRONE);
		Recorder arms = new Recorder();

		SuccessionPass pass = SuccessionPass.of(vacated, TABLE, FORGOTTEN, arms);

		assertEquals(List.of(SeatId.of(MOUNTAINHOME, THRONE, 0)), arms.declaredRule);
		assertEquals(List.of(Optional.empty()), arms.departing,
				"a figure the ledger cannot produce is the same input as a seat nobody ever held");
		assertEquals(3, pass.stillVacant().size());
	}

	/** And a holder the record can still produce, stripped to a stub, is handed over as one. */
	@Test
	void aDepartingHolderTheRecordStillHasIsHandedOver() {
		Tombstone stub = new Tombstone(KING, aName(), 1, OptionalInt.of(YEAR), Optional.empty());
		Polity vacated = vacate(seated(KING, null, null), THRONE);
		Recorder arms = new Recorder();

		SuccessionPass.of(vacated, TABLE, id -> Optional.of(stub), arms);

		assertEquals(List.of(Optional.of(stub)), arms.departing);
	}

	/**
	 * One declared-rule resolution per queue entry and none for anything else. The clerk's seat and
	 * the captain's are empty too and neither is offered the declared rule — a seat nothing pushed
	 * has no departing holder, and the arm that switches on one is not asked about it.
	 */
	@Test
	void theDrainRunsOneDeclaredRuleResolutionPerEntry() {
		Polity vacated = vacate(seated(KING, HEIR, null), THRONE, CAPTAIN);
		Recorder arms = new Recorder();

		SuccessionPass.of(vacated, TABLE, FORGOTTEN, arms);

		assertEquals(List.of(SeatId.of(MOUNTAINHOME, THRONE, 0), SeatId.of(MOUNTAINHOME, CAPTAIN, 0)),
				arms.declaredRule, "in the order they fell empty, not in Pass A's");
	}

	/**
	 * A seat the declared rule declines is not left for next year — it goes through the cascade in
	 * this same pass, which is what makes the cascade the main road rather than the fallback (§1.2).
	 */
	@Test
	void aSeatTheDrainDeclinesGoesThroughTheCascadeInTheSamePass() {
		Polity vacated = vacate(seated(KING, null, null), THRONE);
		SeatId throne = SeatId.of(MOUNTAINHOME, THRONE, 0);
		Recorder arms = new Recorder().cascadeSeats(Map.of(throne, STRANGER));

		SuccessionPass pass = SuccessionPass.of(vacated, TABLE, FORGOTTEN, arms);

		assertEquals(List.of(throne), arms.declaredRule);
		assertTrue(arms.cascade.contains(throne));
		assertEquals(List.of(STRANGER), pass.fills().stream().map(SuccessionPass.Fill::figure).toList());
		assertEquals(SuccessionPass.Route.CASCADE, pass.fills().getFirst().route());
	}

	/** And a seat the declared rule fills is not offered to the cascade at all. */
	@Test
	void aSeatTheDrainFilledIsNotOfferedToTheCascade() {
		Polity vacated = vacate(seated(KING, null, null), THRONE);
		SeatId throne = SeatId.of(MOUNTAINHOME, THRONE, 0);
		Recorder arms = new Recorder().declaredSeats(Map.of(throne, HEIR));

		SuccessionPass pass = SuccessionPass.of(vacated, TABLE, FORGOTTEN, arms);

		assertFalse(arms.cascade.contains(throne));
		assertEquals(SuccessionPass.Route.DECLARED_RULE, pass.fills().getFirst().route());
		assertEquals(Optional.of(HEIR), seat(pass, throne).current());
	}

	/**
	 * The residue walks Pass A's order — least senior first, the throne last — whatever order the
	 * queue was in. This is the order that decides which seat spends the pass's first draw (§10), so
	 * it is asserted against a queue written the other way round on purpose.
	 */
	@Test
	void theResidueWalksLeastSeniorFirstWhateverOrderTheQueueWasIn() {
		Polity vacated = vacate(seated(KING, HEIR, STRANGER), THRONE, CAPTAIN, CLERK);
		Recorder arms = new Recorder();

		SuccessionPass.of(vacated, TABLE, FORGOTTEN, arms);

		assertEquals(List.of(SeatId.of(MOUNTAINHOME, CLERK, 0), SeatId.of(MOUNTAINHOME, CAPTAIN, 0),
				SeatId.of(MOUNTAINHOME, THRONE, 0)), arms.cascade);
	}

	/**
	 * A queue entry for a superseded office is consumed and no arm is asked. The office is invisible
	 * to the whole cascade (§4.2), and the entry that named it dies with the pass rather than sitting
	 * on the queue forever waiting for an office that is never coming back.
	 */
	@Test
	void aSupersededOfficesQueueEntryIsConsumedWithoutAnArmBeingAsked() {
		Polity vacated = vacate(seated(KING, null, null), THRONE);
		Polity retired = new Polity(MOUNTAINHOME, YEAR, ROSTER, vacated.seats(), A_FULL_TOWN,
				Set.of(THRONE), vacated.queue());
		Recorder arms = new Recorder();

		SuccessionPass pass = SuccessionPass.of(retired, TABLE, FORGOTTEN, arms);

		assertEquals(List.of(), arms.declaredRule);
		assertFalse(arms.cascade.contains(SeatId.of(MOUNTAINHOME, THRONE, 0)));
		assertTrue(pass.queue().isEmpty());
	}

	/** The same for a seat whose office's threshold the settlement no longer meets on arrival. */
	@Test
	void anInactiveSeatsQueueEntryIsConsumedWithoutAnArmBeingAsked() {
		Seat.Vacant unmet = Seat.materialised(MOUNTAINHOME, CLERK, 0);
		Polity hamlet = new Polity(MOUNTAINHOME, YEAR, ROSTER, List.of(unmet), 3, Set.of(),
				List.of(new Departure(unmet.id(), KING)));
		Recorder arms = new Recorder();

		SuccessionPass pass = SuccessionPass.of(hamlet, TABLE, FORGOTTEN, arms);

		assertEquals(List.of(), arms.declaredRule);
		assertEquals(List.of(SeatId.of(MOUNTAINHOME, THRONE, 0)), arms.cascade,
				"the throne asks nobody and is the only active seat in a hamlet of three");
		assertTrue(pass.queue().isEmpty());
	}

	/**
	 * A seat pushed twice — a holder who resigned and then died in the same year, say — resolves
	 * once. The second entry finds the seat held and is consumed without an arm, because there is no
	 * expression that offers an occupied seat to anything (§3).
	 */
	@Test
	void aSecondEntryForASeatAlreadyFilledIsConsumedWithoutAnArm() {
		Polity vacated = vacate(seated(KING, null, null), THRONE);
		SeatId throne = SeatId.of(MOUNTAINHOME, THRONE, 0);

		// Two routes reaching the same seat in one year — a resignation and then a death — is two
		// pushes of one id. Assembled here rather than vacated twice, because the second vacate is
		// refused: the seat is already empty, and the first push is the one that names it.
		Polity twice = new Polity(MOUNTAINHOME, YEAR, ROSTER, vacated.seats(), A_FULL_TOWN, Set.of(),
				List.of(new Departure(throne, KING), new Departure(throne, KING)));
		Recorder arms = new Recorder().declaredSeats(Map.of(throne, HEIR));

		SuccessionPass pass = SuccessionPass.of(twice, TABLE, FORGOTTEN, arms);

		assertEquals(2, twice.queue().size());
		assertEquals(List.of(throne), arms.declaredRule);
		assertEquals(1, pass.fills().size());
	}

	/**
	 * Every arm is handed the seats as they stand at the moment it is asked, which is what makes
	 * §7.2's pool filter — a candidate must hold no office at all — answerable at all. The figure the
	 * drain seated is holding an office by the time the residue asks about the next seat.
	 */
	@Test
	void aFigureSeatedEarlierInThePassIsVisibleToEveryLaterArm() {
		Polity vacated = vacate(seated(KING, null, null), THRONE);
		Recorder arms = new Recorder()
				.declaredSeats(Map.of(SeatId.of(MOUNTAINHOME, THRONE, 0), HEIR));

		SuccessionPass.of(vacated, TABLE, FORGOTTEN, arms);

		Opening last = arms.openings.getLast();

		assertEquals(CAPTAIN, last.seat().office(), "the throne would be the last seat the cascade "
				+ "sees (§4.1) and the drain has already filled it, so the captain's is");
		assertTrue(last.seats().stream().anyMatch(seat -> seat.current().equals(Optional.of(HEIR))),
				"the heir the drain seated is invisible to the pool the next seat is drawn from");
		assertEquals(YEAR, last.year());
	}

	/**
	 * A queue naming a seat this entity has no record of is a queue belonging to somebody else, and
	 * dropping it quietly would leave a real seat unresolved in the entity it does belong to.
	 */
	@Test
	void aQueueEntryNamingASeatTheEntityDoesNotHaveIsRefused() {
		Polity theirs = new Polity(MOUNTAINHOME, YEAR, ROSTER, List.of(), A_FULL_TOWN, Set.of(),
				List.of(new Departure(SeatId.of(NEIGHBOUR, THRONE, 0), KING)));

		assertThrows(IllegalArgumentException.class,
				() -> SuccessionPass.of(theirs, TABLE, FORGOTTEN, SeatFill.NOBODY));
	}

	/**
	 * <b>The reason the body takes a bare entity.</b> A site government is stepped through the same
	 * call, with the same table, the same order and the same drain — the pass has no branch on what
	 * kind of thing declared the roster, and the only difference in the output is whose seats they
	 * are.
	 */
	@Test
	void aSiteGovernmentIsSteppedThroughTheSameCall() {
		SuccessionPass civ = run(Polity.of(MOUNTAINHOME, YEAR, ROSTER, A_FULL_TOWN), SeatFill.NOBODY);
		SuccessionPass government = run(Polity.of(TOWN_HALL, YEAR, ROSTER, A_FULL_TOWN),
				SeatFill.NOBODY);

		assertEquals(offices(civ.seats()), offices(government.seats()));
		assertEquals(offices(civ.stillVacant()), offices(government.stillVacant()));
		assertTrue(government.seats().stream().allMatch(seat -> seat.entity().equals(TOWN_HALL)));
	}

	/** Pass A and Pass B still run over an entity with an empty queue: the residue is the whole pass. */
	@Test
	void anEntityWithNothingQueuedIsStillMaterialisedAndScanned() {
		Recorder arms = new Recorder();

		SuccessionPass pass = SuccessionPass.of(Polity.of(MOUNTAINHOME, YEAR, ROSTER, A_FULL_TOWN),
				TABLE, FORGOTTEN, arms);

		assertTrue(pass.receivedOffices());
		assertEquals(List.of(), arms.declaredRule);
		assertEquals(3, arms.cascade.size());
		assertEquals(3, pass.seats().size());
	}

	/** The seat a pass returns is the seat the next pass is handed, and it is the same record. */
	private static Seat seat(SuccessionPass pass, SeatId id) {
		return pass.seats().stream().filter(seat -> seat.id().equals(id)).findFirst().orElseThrow();
	}

	private static SuccessionPass run(Polity polity, SeatFill fill) {
		return SuccessionPass.of(polity, TABLE, FORGOTTEN, fill);
	}

	/** An entity whose three offices are held, or held by nobody where the holder is null. */
	private static Polity seated(FigureId onThrone, FigureId inCommand, FigureId atTheDesk) {
		List<Seat> seats = new ArrayList<>();

		seats.add(hold(THRONE, onThrone));
		seats.add(hold(CAPTAIN, inCommand));
		seats.add(hold(CLERK, atTheDesk));

		return new Polity(MOUNTAINHOME, YEAR, ROSTER, seats, A_FULL_TOWN, Set.of(), List.of());
	}

	private static Seat hold(Identifier office, FigureId holder) {
		Seat.Vacant seat = Seat.materialised(MOUNTAINHOME, office, 0).activated();

		return holder == null ? seat : seat.install(holder);
	}

	/**
	 * §5's push: the named offices' holders leave, in the order given, through {@link Polity#vacate}
	 * and nothing else — the fixture is the shipped instruction, so a drain criterion cannot be met
	 * against a queue this file assembled by hand.
	 */
	private static Polity vacate(Polity polity, Identifier... offices) {
		Polity vacated = polity;

		for (Identifier office : offices) {
			vacated = vacated.vacate(SeatId.of(polity.id(), office, 0));
		}

		return vacated;
	}

	private static List<Identifier> offices(List<? extends Seat> seats) {
		return seats.stream().map(Seat::office).toList();
	}

	private static Name aName() {
		return new Name(dwarfcraft("dwarvish"), dwarfcraft("person"),
				List.of(new Name.Part(dwarfcraft("iron"), dwarfcraft("noun"))));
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

	/**
	 * The two arms, as a note of what they were asked and a script of what they answer. Everything
	 * V1.3 owns is a property of the walk rather than of the choice, so what the arms are is a
	 * fixture — and {@link SeatFill#NOBODY} is the same fixture with an empty script.
	 */
	private static final class Recorder implements SeatFill {
		private final List<SeatId> declaredRule = new ArrayList<>();
		private final List<SeatId> cascade = new ArrayList<>();
		private final List<Optional<FigureView>> departing = new ArrayList<>();
		private final List<Opening> openings = new ArrayList<>();

		private Map<SeatId, FigureId> declaredSeats = Map.of();
		private Map<SeatId, FigureId> cascadeSeats = Map.of();

		private Recorder declaredSeats(Map<SeatId, FigureId> takers) {
			declaredSeats = takers;
			return this;
		}

		private Recorder cascadeSeats(Map<SeatId, FigureId> takers) {
			cascadeSeats = takers;
			return this;
		}

		@Override
		public Optional<FigureId> byDeclaredRule(Opening opening, Optional<FigureView> departed) {
			declaredRule.add(opening.seat().id());
			departing.add(departed);
			openings.add(opening);

			return Optional.ofNullable(declaredSeats.get(opening.seat().id()));
		}

		@Override
		public Optional<FigureId> byCascade(Opening opening) {
			cascade.add(opening.seat().id());
			openings.add(opening);

			return Optional.ofNullable(cascadeSeats.get(opening.seat().id()));
		}
	}
}
