package com.dwarfcraft.sim.office;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.harness.SourceScan;
import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.GovernmentId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SeatId;
import com.dwarfcraft.sim.id.SiteId;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * V2.4's done-criteria (§5): dissolving a civilization vacates its seats and the seats of the
 * governments it founded, and it does it without asking whether anybody is alive.
 *
 * <h2>The failure is an officer nothing can ever unseat</h2>
 *
 * <p>A fall that ends the civilization's own tenures and misses its hillocks leaves a mayor serving
 * a polity that no longer exists — and nothing comes for him afterwards, because a fallen entity is
 * never stepped again and his seat is never on a worklist. Nothing throws. The record simply keeps
 * saying he is mayor, for the remaining three centuries and in every query about them.
 *
 * <h2>And the liveness half is the standing correction, not a corner case</h2>
 *
 * <p>Six of DF's eight tenure-ending routes leave every roster member alive (§1.7), and dissolution
 * is one of them, so §2.8's rule — what makes a seat vacant is that a vacate was written to it — is
 * asserted here against a polity whose every officer is alive and stays alive. The route is handed
 * no liveness to read, and the scan below is what keeps it that way once somebody has one to hand.
 */
class ADissolutionEndsEveryTenureUnderItTest {
	private static final long SEED = 0x5EA7_0024L;

	private static final RegionId REGION = RegionId.of(SEED, 1, 1);

	private static final CivId MOUNTAINHOME = CivId.of(SEED, 0);
	private static final GovernmentId HILLOCKS = GovernmentId.of(SiteId.of(REGION, 0), 0);
	private static final GovernmentId FORTRESS = GovernmentId.of(SiteId.of(REGION, 1), 0);

	private static final FigureId THE_LAST_KING = FigureId.of(REGION, 0);
	private static final FigureId THE_LAST_GENERAL = FigureId.of(REGION, 1);
	private static final FigureId THE_LAST_MAYOR = FigureId.of(REGION, 2);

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

	private static final int A_FULL_TOWN = 20;
	private static final int YEAR = 40;

	/** Where the route lives. The scan below is only as good as this path. */
	private static final Path TENURE_END =
			Path.of("src/main/java/com/dwarfcraft/sim/office/TenureEnd.java");

	/**
	 * <b>The first criterion.</b> Every seat of the dissolving civilization is empty, and every one
	 * of them keeps the officer who was in it — a fall is not an erasure of who served (§A8.1).
	 */
	@Test
	void everySeatOfTheDissolvedCivilizationIsVacated() {
		Polity fallen = only(TenureEnd.byDissolution(List.of(civ())));

		assertTrue(fallen.seats().stream().allMatch(Seat::isVacant),
				"an officer left sitting in a fallen polity is one no instruction can ever reach");
		assertEquals(Optional.of(THE_LAST_KING), seat(fallen, THE_THRONE).lastHolder());
		assertEquals(Optional.of(THE_LAST_GENERAL), seat(fallen, THE_GENERALSHIP).lastHolder());
		assertEquals(3, fallen.seats().size(), "nothing deletes a seat");
	}

	/**
	 * <b>The second criterion.</b> The governments the civilization founded fall with it. They are
	 * separate entities in a separate store, and each is ended in its own record.
	 */
	@Test
	void theGovernmentsSeatsEndTooAndOnTheirOwnQueues() {
		List<Polity> fallen = TenureEnd.byDissolution(List.of(civ(), government()));

		assertEquals(List.of(MOUNTAINHOME, HILLOCKS), fallen.stream().map(Polity::id).toList(),
				"the entities come back in the order they were handed in, for the caller to store");
		assertTrue(seat(fallen.get(1), THE_MAYORALTY).isVacant());
		assertEquals(Optional.of(THE_LAST_MAYOR), seat(fallen.get(1), THE_MAYORALTY).lastHolder());
		assertEquals(List.of(new Departure(THE_MAYORALTY, THE_LAST_MAYOR)), fallen.get(1).queue(),
				"each entity's entry is pushed onto its own queue: there is no world queue");
	}

	/**
	 * <b>The third criterion (§2.8).</b> Nobody has died. Every officer in this world is alive, no
	 * liveness is handed in, and every tenure ends anyway — which is the whole of what six of DF's
	 * eight routes look like.
	 */
	@Test
	void theOfficersAreAliveAndEveryTenureEndsRegardless() {
		List<Polity> fallen = TenureEnd.byDissolution(List.of(civ(), government()));

		assertTrue(fallen.stream().flatMap(polity -> polity.seats().stream()).allMatch(Seat::isVacant),
				"a route that skipped a living holder would leave the last officers of a fallen "
						+ "polity serving forever");
	}

	/** And it could not read liveness if it wanted to: nothing in the route reaches for one. */
	@Test
	void theRouteReadsNoLiveness() {
		assertFalse(Pattern.compile("isDead|\\bLiveness\\b|isAlive").matcher(
				SourceScan.code(read(TENURE_END))).find(),
				"a tenure-ending route that consulted liveness would end the tenures of the dead and "
						+ "leave the living in seats of an entity that no longer exists (§2.8)");
	}

	/**
	 * The queue carries what fell, in the entity's own seat order, even though nothing will ever
	 * drain it. The push is not optional: it is the same call that wrote the seat empty (V2.1), and
	 * a route that suppressed it would be the second way to write half the pair.
	 */
	@Test
	void everyVacatedSeatIsQueuedThoughNothingWillDrainIt() {
		Polity fallen = only(TenureEnd.byDissolution(List.of(civ())));

		assertEquals(List.of(new Departure(THE_THRONE, THE_LAST_KING),
				new Departure(THE_GENERALSHIP, THE_LAST_GENERAL),
				new Departure(THE_GUARD_POST, THE_LAST_KING)), fallen.queue(),
				"one entry per seat that had a holder, in the entity's own seat order, each naming who "
						+ "was sitting in it");
	}

	/**
	 * A seat that was already empty is not pushed again. It fell earlier — a death the year before,
	 * a resignation this year — and its entry is already where it belongs; a second one would be the
	 * double-push §4.3 exists to have none of.
	 */
	@Test
	void aSeatThatWasAlreadyEmptyIsNotQueuedASecondTime() {
		Polity mourning = only(TenureEnd.byDeath(THE_LAST_KING, List.of(civ())));
		Polity fallen = only(TenureEnd.byDissolution(List.of(mourning)));

		assertEquals(List.of(new Departure(THE_THRONE, THE_LAST_KING),
				new Departure(THE_GUARD_POST, THE_LAST_KING),
				new Departure(THE_GENERALSHIP, THE_LAST_GENERAL)), fallen.queue(),
				"the two seats the king's death pushed keep their one entry each, in the order the "
						+ "death found them, and the fall appends only the generalship it actually "
						+ "emptied");
	}

	/** An entity nobody was sitting in comes back the record it was handed, not a copy of it. */
	@Test
	void anEntityWithNobodySeatedIsUnchanged() {
		Polity fortress = fortress();

		assertSame(fortress, only(TenureEnd.byDissolution(List.of(fortress))));
	}

	/**
	 * An inactive seat, and a seat of an office the entity has superseded, end the same way. The
	 * pass cannot see either to offer it, so a holder left in one is unreachable forever — and the
	 * entity is not going to have another pass in any case.
	 */
	@Test
	void aSeatThePassCannotSeeIsVacatedTheSame() {
		Seat throne = Seat.materialised(MOUNTAINHOME, THRONE, 0).install(THE_LAST_KING);
		Seat generalship =
				Seat.materialised(MOUNTAINHOME, GENERAL, 0).activated().install(THE_LAST_GENERAL);
		Polity retired = new Polity(MOUNTAINHOME, YEAR, CIV_ROSTER, List.of(throne, generalship),
				A_FULL_TOWN, Set.of(GENERAL), List.of());

		Polity fallen = only(TenureEnd.byDissolution(List.of(retired)));

		assertTrue(seat(fallen, THE_THRONE).isVacant(), "the inactive seat");
		assertTrue(seat(fallen, THE_GENERALSHIP).isVacant(), "the superseded one");
		assertEquals(List.of(new Departure(THE_THRONE, THE_LAST_KING),
				new Departure(THE_GENERALSHIP, THE_LAST_GENERAL)), fallen.queue());
	}

	/** Nothing is filled and nothing is dated. There is no next year for this entity to have one in. */
	@Test
	void nothingIsFilledAndTheYearDoesNotMove() {
		Polity fallen = only(TenureEnd.byDissolution(List.of(civ())));

		assertEquals(YEAR, fallen.year(), "a vacate is not dated; when the fall happened is the "
				+ "calling stage's to record");
		assertTrue(fallen.seats().stream().noneMatch(seat -> seat.current().isPresent()));
	}

	/**
	 * One entity handed in twice is refused, for {@link TenureEnd#byDeath}'s reason: both copies are
	 * vacated from the state before the fall and only one of them can be stored.
	 */
	@Test
	void theSameEntityTwiceIsRefused() {
		assertThrows(IllegalArgumentException.class,
				() -> TenureEnd.byDissolution(List.of(civ(), civ())));
	}

	/** The civilization at its fall: three offices, three officers, all of them alive. */
	private static Polity civ() {
		Seat throne = Seat.materialised(MOUNTAINHOME, THRONE, 0).activated().install(THE_LAST_KING);
		Seat generalship =
				Seat.materialised(MOUNTAINHOME, GENERAL, 0).activated().install(THE_LAST_GENERAL);
		Seat guard = Seat.materialised(MOUNTAINHOME, GUARD, 0).activated().install(THE_LAST_KING);

		return new Polity(MOUNTAINHOME, YEAR, CIV_ROSTER, List.of(throne, generalship, guard),
				A_FULL_TOWN, Set.of(), List.of());
	}

	/** The government of a hillock it founded: a second entity, in a second store. */
	private static Polity government() {
		Seat mayoralty = Seat.materialised(HILLOCKS, MAYOR, 0).activated().install(THE_LAST_MAYOR);

		return new Polity(HILLOCKS, YEAR, SITE_ROSTER, List.of(mayoralty), A_FULL_TOWN, Set.of(),
				List.of());
	}

	/** A fortress government, which inherits no offices at all and therefore seats nobody (§S3.5). */
	private static Polity fortress() {
		return Polity.of(FORTRESS, YEAR, List.of(), A_FULL_TOWN);
	}

	private static Polity only(List<Polity> polities) {
		assertEquals(1, polities.size());

		return polities.get(0);
	}

	private static Seat seat(Polity polity, SeatId id) {
		return polity.seats().stream().filter(seat -> seat.id().equals(id)).findFirst().orElseThrow();
	}

	private static String read(Path file) {
		try {
			return Files.readString(file);
		} catch (IOException failure) {
			throw new UncheckedIOException("cannot read " + file.toAbsolutePath(), failure);
		}
	}

	private static Identifier dwarfcraft(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}
}
