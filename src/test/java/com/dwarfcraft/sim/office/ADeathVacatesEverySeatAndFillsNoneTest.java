package com.dwarfcraft.sim.office;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.figure.FigureView;
import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.GovernmentId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SeatId;
import com.dwarfcraft.sim.id.SiteId;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * V2.2's done-criteria (§5): a figure dying holding two seats vacates both, and the fill has not
 * happened yet in that year.
 *
 * <h2>Both halves are failures that look like nothing</h2>
 *
 * <p>A death that vacates one seat and misses the other leaves a dead dwarf serving as general —
 * an incumbent no pass can unseat, because the drain is only ever handed seats something pushed and
 * the residue only ever walks seats that are <em>vacant</em>. Nothing throws; the office simply
 * never opens again.
 *
 * <p>A death that fills as it goes produces the opposite and reads even better: every seat stays
 * occupied, every succession is instantaneous, and the year of vacancy DF has is gone with nothing
 * anywhere recording that it was skipped (§5). So the interregnum is asserted here as an absence of
 * a fill at the death site, and the pass that does fill is run afterwards to show the vacancy was
 * real and survived to be resolved by the drain.
 */
class ADeathVacatesEverySeatAndFillsNoneTest {
	private static final long SEED = 0x5EA7_0022L;

	private static final RegionId REGION = RegionId.of(SEED, 1, 1);

	private static final CivId MOUNTAINHOME = CivId.of(SEED, 0);
	private static final GovernmentId HILLOCKS = GovernmentId.of(SiteId.of(REGION, 0), 0);

	private static final FigureId KING = FigureId.of(REGION, 0);
	private static final FigureId CAPTAIN_OF_THE_GUARD = FigureId.of(REGION, 1);
	private static final FigureId THE_HEIR = FigureId.of(REGION, 2);

	private static final Identifier THRONE = dwarfcraft("throne");
	private static final Identifier GENERAL = dwarfcraft("general");
	private static final Identifier GUARD = dwarfcraft("guard");
	private static final Identifier MAYOR = dwarfcraft("mayor");

	private static final List<Identifier> CIV_ROSTER = List.of(GUARD, GENERAL, THRONE);
	private static final List<Identifier> SITE_ROSTER = List.of(MAYOR);

	private static final SeatId THE_THRONE = SeatId.of(MOUNTAINHOME, THRONE, 0);
	private static final SeatId THE_GENERALSHIP = SeatId.of(MOUNTAINHOME, GENERAL, 0);
	private static final SeatId THE_GUARD_POST = SeatId.of(MOUNTAINHOME, GUARD, 0);
	private static final SeatId THE_MAYORALTY = SeatId.of(HILLOCKS, MAYOR, 0);

	private static final Offices TABLE = Offices.of(Map.of(
			THRONE, new Office(THRONE, Office.MOST_SENIOR, 0),
			GENERAL, new Office(GENERAL, 40, 0),
			GUARD, new Office(GUARD, 60, 0),
			MAYOR, new Office(MAYOR, 60, 0)));

	private static final int A_FULL_TOWN = 20;
	private static final int YEAR = 40;

	/**
	 * <b>The first criterion, in one entity.</b> A king who is also his own general leaves both
	 * seats — DF's kings hold their own generalship, so this is the ordinary case rather than the
	 * corner one.
	 */
	@Test
	void aFigureHoldingTwoSeatsOfOneEntityVacatesBoth() {
		Polity mourning = only(TenureEnd.byDeath(KING, List.of(civ())));

		assertTrue(seat(mourning, THE_THRONE).isVacant());
		assertTrue(seat(mourning, THE_GENERALSHIP).isVacant());
		assertEquals(Optional.of(KING), seat(mourning, THE_THRONE).lastHolder(),
				"the departing figure stays on the seat: it is what next year's heir search reads");
		assertEquals(Optional.of(KING), seat(mourning, THE_GENERALSHIP).lastHolder());
	}

	/** And both are queued, because a vacate that did not push is a vacancy nothing resolves. */
	@Test
	void bothSeatsAreOnTheQueue() {
		Polity mourning = only(TenureEnd.byDeath(KING, List.of(civ())));

		assertEquals(List.of(new Departure(THE_THRONE, KING), new Departure(THE_GENERALSHIP, KING)),
				mourning.queue(),
				"one entry per seat, pushed in the entity's own seat order, so a death is as "
						+ "reproducible as the record it walked");
	}

	/**
	 * <b>The same criterion across entities</b>, which is the shape a death actually has: the seats
	 * a dwarf holds are in a civilization and in the government of a site, two stores that cannot
	 * see each other's records.
	 */
	@Test
	void aFigureHoldingSeatsInTwoEntitiesVacatesBoth() {
		List<Polity> mourning = TenureEnd.byDeath(KING, List.of(civ(), government()));

		assertEquals(List.of(MOUNTAINHOME, HILLOCKS), mourning.stream().map(Polity::id).toList(),
				"the entities come back in the order they were handed in, for the caller to store");
		assertTrue(seat(mourning.get(0), THE_THRONE).isVacant());
		assertTrue(seat(mourning.get(1), THE_MAYORALTY).isVacant());
		assertEquals(List.of(new Departure(THE_MAYORALTY, KING)), mourning.get(1).queue(),
				"each entity's entry is pushed onto its own queue: there is no world queue");
	}

	/** Nobody else's tenure ends. A death is not a write to every seat of every entity somebody was in. */
	@Test
	void theSeatsOfTheLivingAreUntouched() {
		Polity before = civ();
		Polity mourning = only(TenureEnd.byDeath(KING, List.of(before)));

		assertSame(seat(before, THE_GUARD_POST), seat(mourning, THE_GUARD_POST),
				"the seat of a figure who did not die is the record it was, not a copy of it");
		assertEquals(Optional.of(CAPTAIN_OF_THE_GUARD), seat(mourning, THE_GUARD_POST).current());
	}

	/** An entity the dead figure held nothing in is handed back as it stands. */
	@Test
	void anEntityTheFigureHeldNothingInIsUnchanged() {
		Polity government = government();

		assertSame(government, only(TenureEnd.byDeath(CAPTAIN_OF_THE_GUARD, List.of(government))));
	}

	/**
	 * <b>The second criterion.</b> Nothing is filled at the death site — not by an arm, not by the
	 * seat's last holder falling back into it, not at all.
	 */
	@Test
	void nothingIsFilledInTheYearOfTheDeath() {
		Polity mourning = only(TenureEnd.byDeath(KING, List.of(civ())));

		assertEquals(YEAR, mourning.year(), "a vacate is not dated and does not advance the year");
		assertTrue(mourning.seats().stream().filter(seat -> seat.wasEverHeld())
				.filter(seat -> seat.lastHolder().equals(Optional.of(KING)))
				.allMatch(Seat::isVacant), "a seat the dead king left is empty at the close of his year");
	}

	/**
	 * And the fill is the drain's, in the entity's next step: the entry the death pushed is what the
	 * heir takes the throne through in year N+1 (§4.3). Run with an arm that would have seated
	 * somebody in the year of the death, had anything asked it.
	 */
	@Test
	void theFillIsTheNextYearsDrain() {
		Polity mourning = only(TenureEnd.byDeath(KING, List.of(civ())));
		SeatFill anHeirForTheThrone = new SeatFill() {
			@Override
			public Optional<FigureId> byDeclaredRule(Opening opening, Optional<FigureView> departed) {
				return opening.seat().office().equals(THRONE) ? Optional.of(THE_HEIR)
						: Optional.empty();
			}

			@Override
			public Optional<FigureId> byCascade(Opening opening) {
				return Optional.empty();
			}
		};

		Polity stepping = new Polity(MOUNTAINHOME, YEAR + 1, CIV_ROSTER, mourning.seats(),
				A_FULL_TOWN, Set.of(), mourning.queue());
		Polity nextYear = stepping.after(
				SuccessionPass.of(stepping, TABLE, id -> Optional.empty(), anHeirForTheThrone),
				YEAR + 1, A_FULL_TOWN);

		assertEquals(Optional.of(THE_HEIR), seat(nextYear, THE_THRONE).current(),
				"the entry the death pushed is what the heir takes the throne through, a year later");
		assertTrue(seat(nextYear, THE_GENERALSHIP).isVacant(),
				"and a seat the arms answer nobody for is still empty, unparked and unflagged (§7.5)");
		assertTrue(nextYear.queue().isEmpty(), "the entries the death pushed are consumed by that pass");
	}

	/**
	 * An inactive seat's holder is carried out too. The pass cannot see such a seat to offer it, and
	 * the vacate refuses an empty one — so a dead figure left sitting there would be an incumbent
	 * with no instruction anywhere that could ever unseat him.
	 */
	@Test
	void aHolderOfAnInactiveSeatIsVacatedTheSame() {
		Seat throne = Seat.materialised(MOUNTAINHOME, THRONE, 0).install(KING);
		Polity young = new Polity(MOUNTAINHOME, YEAR, CIV_ROSTER, List.of(throne), 1, Set.of(),
				List.of());

		Polity mourning = only(TenureEnd.byDeath(KING, List.of(young)));

		assertTrue(seat(mourning, THE_THRONE).isVacant());
		assertEquals(List.of(new Departure(THE_THRONE, KING)), mourning.queue());
	}

	/**
	 * One entity handed in twice is refused. Both copies would be vacated from the state before the
	 * death and the caller can store only one, so the entries pushed onto the other are lost with
	 * nothing saying so.
	 */
	@Test
	void theSameEntityTwiceIsRefused() {
		assertThrows(IllegalArgumentException.class,
				() -> TenureEnd.byDeath(KING, List.of(civ(), civ())));
	}

	/** The civilization: a king who is his own general, and a guard captain who is not dying. */
	private static Polity civ() {
		Seat throne = Seat.materialised(MOUNTAINHOME, THRONE, 0).activated().install(KING);
		Seat generalship = Seat.materialised(MOUNTAINHOME, GENERAL, 0).activated().install(KING);
		Seat guard = Seat.materialised(MOUNTAINHOME, GUARD, 0).activated()
				.install(CAPTAIN_OF_THE_GUARD);

		return new Polity(MOUNTAINHOME, YEAR, CIV_ROSTER, List.of(throne, generalship, guard),
				A_FULL_TOWN, Set.of(), List.of());
	}

	/** The site government the same king is mayor of. A second entity, in a second store. */
	private static Polity government() {
		Seat mayoralty = Seat.materialised(HILLOCKS, MAYOR, 0).activated().install(KING);

		return new Polity(HILLOCKS, YEAR, SITE_ROSTER, List.of(mayoralty), A_FULL_TOWN, Set.of(),
				List.of());
	}

	private static Polity only(List<Polity> polities) {
		assertEquals(1, polities.size());

		return polities.get(0);
	}

	private static Seat seat(Polity polity, SeatId id) {
		return polity.seats().stream().filter(seat -> seat.id().equals(id)).findFirst().orElseThrow();
	}

	private static Identifier dwarfcraft(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}
}
