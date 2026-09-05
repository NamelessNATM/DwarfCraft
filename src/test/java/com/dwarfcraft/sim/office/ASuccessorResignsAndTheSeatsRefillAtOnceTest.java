package com.dwarfcraft.sim.office;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * V2.3's done-criteria (§5): a general promoted to monarch leaves a generalship that is filled
 * inside the same call, the refills recurse depth-first across entities before the drain's next
 * entry, and the recursion terminates on a fixture built to make it three deep.
 *
 * <h2>What each half fails as</h2>
 *
 * <p>A promotion that does not resign leaves one figure holding two offices, which is not an
 * exception anywhere — it is a world where the monarch is still the general, and every later
 * question in the pass is answered against it: §7.2's pool of figures holding no office at all
 * counts one fewer candidate, and §7.4's rejection reads the wrong rank off them. Nothing throws and
 * nothing looks wrong; the generalship simply never opens.
 *
 * <p>A promotion that resigns and <em>enqueues</em> instead of refilling is the same shape as the
 * interregnum V2.2 was careful to keep, and here it is the opposite of right: the seat is empty from
 * the moment of the promotion, so a residue that spends this year's draws over a roster still
 * counting the promotee as seated is drawing in a world that no longer exists. The order the seats
 * are offered in is therefore asserted, not just the set of them — that is the bond-drift class, and
 * a test of totals would come out green either way.
 */
class ASuccessorResignsAndTheSeatsRefillAtOnceTest {
	private static final long SEED = 0x5EA7_0023L;

	private static final RegionId REGION = RegionId.of(SEED, 1, 1);

	private static final CivId MOUNTAINHOME = CivId.of(SEED, 0);
	private static final GovernmentId HILLOCKS = GovernmentId.of(SiteId.of(REGION, 0), 0);

	private static final FigureId KING = FigureId.of(REGION, 0);
	private static final FigureId THE_GENERAL = FigureId.of(REGION, 1);
	private static final FigureId THE_CAPTAIN = FigureId.of(REGION, 2);
	private static final FigureId A_RECRUIT = FigureId.of(REGION, 3);
	private static final FigureId A_CLERK = FigureId.of(REGION, 4);

	private static final Identifier THRONE = dwarfcraft("throne");
	private static final Identifier GENERAL = dwarfcraft("general");
	private static final Identifier CAPTAIN = dwarfcraft("captain");
	private static final Identifier GUARD = dwarfcraft("guard");
	private static final Identifier MAYOR = dwarfcraft("mayor");

	private static final List<Identifier> CIV_ROSTER = List.of(CAPTAIN, GENERAL, THRONE);
	private static final List<Identifier> CIV_ROSTER_WITH_A_GUARD =
			List.of(GUARD, CAPTAIN, GENERAL, THRONE);
	private static final List<Identifier> SITE_ROSTER = List.of(MAYOR);

	private static final SeatId THE_THRONE = SeatId.of(MOUNTAINHOME, THRONE, 0);
	private static final SeatId THE_GENERALSHIP = SeatId.of(MOUNTAINHOME, GENERAL, 0);
	private static final SeatId THE_CAPTAINCY = SeatId.of(MOUNTAINHOME, CAPTAIN, 0);
	private static final SeatId THE_GUARD_POST = SeatId.of(MOUNTAINHOME, GUARD, 0);
	private static final SeatId THE_MAYORALTY = SeatId.of(HILLOCKS, MAYOR, 0);

	private static final Offices TABLE = Offices.of(Map.of(
			THRONE, new Office(THRONE, Office.MOST_SENIOR, 0),
			GENERAL, new Office(GENERAL, 40, 0),
			CAPTAIN, new Office(CAPTAIN, 60, 0),
			GUARD, new Office(GUARD, 70, 0),
			MAYOR, new Office(MAYOR, 60, 0)));

	/** Nobody is on file, which is the degrade the drain already makes and this route makes too. */
	private static final SuccessionPass.Figures FORGOTTEN = id -> Optional.empty();

	private static final int A_FULL_TOWN = 20;
	private static final int YEAR = 40;

	/**
	 * <b>The first done-criterion.</b> The king is dead; the general takes the throne, and the
	 * generalship he was holding is open <em>and filled</em> when that one call returns.
	 */
	@Test
	void aGeneralPromotedToMonarchLeavesAGeneralshipFilledInTheSameCall() {
		Succession arms = new Succession(Map.of(THRONE, THE_GENERAL, GENERAL, A_RECRUIT));

		SuccessionPass pass = SuccessionPass.of(afterTheKingDied(court()), TABLE, FORGOTTEN, arms);

		assertEquals(Optional.of(THE_GENERAL), holderOf(pass, THE_THRONE));
		assertEquals(Optional.of(A_RECRUIT), holderOf(pass, THE_GENERALSHIP),
				"the generalship is open the moment the general is crowned, and it is filled here "
						+ "rather than a year from here (§5)");
		assertEquals(List.of(THE_GENERAL, A_RECRUIT), takers(pass));
		assertEquals(List.of(SuccessionPass.Route.DECLARED_RULE, SuccessionPass.Route.RESIGNATION),
				pass.fills().stream().map(SuccessionPass.Fill::route).toList(),
				"the crowning was the drain's; the generalship was on no worklist at all when the "
						+ "pass began, because somebody was sitting in it");
	}

	/**
	 * <b>The second done-criterion.</b> Three deep, on a fixture built to be: the general takes the
	 * throne, the captain takes the generalship, a recruit takes the captaincy, and the recruit holds
	 * nothing, so the walk stops there of its own accord.
	 */
	@Test
	void theRecursionRunsThreeDeepAndStopsWhereTheChainDoes() {
		Succession arms = new Succession(Map.of(
				THRONE, THE_GENERAL, GENERAL, THE_CAPTAIN, CAPTAIN, A_RECRUIT));

		SuccessionPass pass = SuccessionPass.of(afterTheKingDied(court()), TABLE, FORGOTTEN, arms);

		assertEquals(List.of(THE_THRONE, THE_GENERALSHIP, THE_CAPTAINCY), arms.asked,
				"each promotion is resolved before the seat it opened is looked at, and the chain is "
						+ "walked to its end");
		assertEquals(List.of(THE_GENERAL, THE_CAPTAIN, A_RECRUIT), takers(pass));
		assertEquals(Optional.of(THE_GENERAL), holderOf(pass, THE_THRONE));
		assertEquals(Optional.of(THE_CAPTAIN), holderOf(pass, THE_GENERALSHIP));
		assertEquals(Optional.of(A_RECRUIT), holderOf(pass, THE_CAPTAINCY));
		assertTrue(pass.stillVacant().isEmpty());
	}

	/**
	 * <b>The third done-criterion.</b> The whole chain runs before the drain's <em>next</em> entry:
	 * the king who died was his own guard captain, so two seats were queued, and the guard post is
	 * not asked about until the throne's succession has finished rearranging the court.
	 */
	@Test
	void theChainFinishesBeforeTheDrainsNextEntry() {
		Succession arms = new Succession(Map.of(
				THRONE, THE_GENERAL, GENERAL, THE_CAPTAIN, CAPTAIN, A_RECRUIT));
		Polity guarded = new Polity(MOUNTAINHOME, YEAR, CIV_ROSTER_WITH_A_GUARD,
				List.of(held(THRONE, KING), held(GENERAL, THE_GENERAL), held(CAPTAIN, THE_CAPTAIN),
						held(GUARD, KING)),
				A_FULL_TOWN, Set.of(), List.of());

		SuccessionPass.of(afterTheKingDied(guarded), TABLE, FORGOTTEN, arms);

		assertEquals(List.of(THE_THRONE, THE_GENERALSHIP, THE_CAPTAINCY, THE_GUARD_POST), arms.asked,
				"depth-first: the drain's second entry waits for everything the first one set off");
	}

	/**
	 * The resignation crosses entities, which is the shape it actually has: the general who takes the
	 * throne is also mayor of a hillock, and the mayoralty is a seat of a site government living in
	 * another store.
	 *
	 * <p>The order is the assertion that says <em>depth-first</em> rather than merely <em>all of
	 * them</em>: the generalship's own chain runs to its end before the mayoralty — the promotee's
	 * next resigned seat — is looked at.
	 */
	@Test
	void aPromotionReachesTheOtherEntitiesTheCallerNamed() {
		Succession arms = new Succession(Map.of(
				THRONE, THE_GENERAL, GENERAL, THE_CAPTAIN, CAPTAIN, A_RECRUIT, MAYOR, A_CLERK));

		SuccessionPass pass = SuccessionPass.of(afterTheKingDied(court()), TABLE, FORGOTTEN, arms,
				List.of(hillocks(SITE_ROSTER, Set.of())));

		assertEquals(List.of(THE_THRONE, THE_GENERALSHIP, THE_CAPTAINCY, THE_MAYORALTY), arms.asked);
		assertEquals(List.of(THE_GENERAL, THE_CAPTAIN, A_RECRUIT, A_CLERK), takers(pass));

		Polity government = only(pass.elsewhere());

		assertEquals(HILLOCKS, government.id());
		assertEquals(Optional.of(A_CLERK), seatOf(government, THE_MAYORALTY).current(),
				"the seat opened in the other entity is filled in the other entity, in this call");
		assertEquals(List.of(new Departure(THE_MAYORALTY, THE_GENERAL)), government.queue(),
				"and the vacate that opened it pushed onto that entity's own queue: there is no "
						+ "world queue (§5)");
	}

	/**
	 * <b>The reach is the caller's link walk and nothing wider.</b> The same promotion, with the
	 * government not handed in, leaves the new monarch mayor of the hillock — stated as a criterion
	 * because the alternative is a pass that finds a promotee's second office by scanning every
	 * polity in the world, which is the whole-world scan this project does not write (§5).
	 */
	@Test
	void anEntityTheCallerDidNotNameIsNotReached() {
		Succession arms = new Succession(Map.of(THRONE, THE_GENERAL));
		Polity government = hillocks(SITE_ROSTER, Set.of());

		SuccessionPass pass = SuccessionPass.of(afterTheKingDied(court()), TABLE, FORGOTTEN, arms);

		assertEquals(List.of(), pass.elsewhere());
		assertEquals(Optional.of(THE_GENERAL), seatOf(government, THE_MAYORALTY).current(),
				"the record the caller kept is untouched, and the mayoralty ends next time that "
						+ "government is stepped with the civilization beside it");
	}

	/**
	 * A resigned seat nobody takes stays vacant, keeps the entry the vacate pushed, and is carried
	 * forward. It is <b>not</b> in {@link SuccessionPass#stillVacant()} — that is Pass B's worklist,
	 * and Pass B saw somebody sitting in this seat — so the retry is next year's, where Pass B scans
	 * it and the drain and the residue both reach it.
	 */
	@Test
	void aResignedSeatNobodyTakesGoesForwardOnTheQueue() {
		Succession arms = new Succession(Map.of(THRONE, THE_GENERAL));
		Polity mourning = afterTheKingDied(court());

		SuccessionPass pass = SuccessionPass.of(mourning, TABLE, FORGOTTEN, arms);

		assertTrue(seatOf(pass, THE_GENERALSHIP).isVacant());
		assertEquals(Optional.of(THE_GENERAL), seatOf(pass, THE_GENERALSHIP).lastHolder(),
				"the promotee stays on the seat they left, which is what next year's heir search "
						+ "reads (§6)");
		assertEquals(List.of(new Departure(THE_GENERALSHIP, THE_GENERAL)), pass.queue(),
				"the entry the resignation pushed is the entity's to carry: it was offered once, at "
						+ "the moment it fell, and nothing consumed it");
		assertTrue(pass.stillVacant().isEmpty(), "Pass B saw the generalship occupied, so it is on "
				+ "neither worklist this year");

		Polity nextYear = mourning.after(pass, YEAR + 1, A_FULL_TOWN);
		Succession later = new Succession(Map.of(GENERAL, A_RECRUIT));

		assertEquals(Optional.of(A_RECRUIT),
				holderOf(SuccessionPass.of(nextYear, TABLE, FORGOTTEN, later), THE_GENERALSHIP),
				"and the year after, it is an ordinary vacancy");
	}

	/**
	 * A promotion reaching into an entity does not get to fill a seat that entity's own pass would
	 * not have visited. The office being dropped from the roster and the office being superseded are
	 * the same absence, and it is Pass B's list of skips read at the door (§4.2).
	 */
	@Test
	void aSeatOfAnOfficeItsOwnEntityWouldSkipIsResignedAndNotOffered() {
		for (Polity government : List.of(hillocks(List.of(), Set.of()),
				hillocks(SITE_ROSTER, Set.of(MAYOR)))) {
			Succession arms = new Succession(Map.of(THRONE, THE_GENERAL, MAYOR, A_CLERK));

			SuccessionPass pass = SuccessionPass.of(afterTheKingDied(court()), TABLE, FORGOTTEN, arms,
					List.of(government));

			Polity stepped = only(pass.elsewhere());

			assertFalse(arms.asked.contains(THE_MAYORALTY), government + ": an arm was asked about a "
					+ "seat of an office its own entity skips");
			assertTrue(seatOf(stepped, THE_MAYORALTY).isVacant(), government + ": the tenure ends "
					+ "even so — a figure left in a seat nothing visits is an incumbent nothing can "
					+ "ever unseat");
			assertEquals(List.of(new Departure(THE_MAYORALTY, THE_GENERAL)), stepped.queue());
		}
	}

	/**
	 * A seat resigned twice in one pass is refused, loudly. It is the shape a cycle arrives in — the
	 * arms handing the seats back and forth between two figures — and it is also the one bound the
	 * recursion has that does not depend on the arms behaving: each level consumes a seat out of a
	 * fixed set, so the depth cannot exceed it.
	 */
	@Test
	void aSeatResignedTwiceInOnePassIsRefused() {
		Succession arms = new Succession(Map.of(
				THRONE, THE_GENERAL, GENERAL, THE_CAPTAIN, CAPTAIN, THE_GENERAL));

		assertThrows(IllegalStateException.class,
				() -> SuccessionPass.of(afterTheKingDied(court()), TABLE, FORGOTTEN, arms));
	}

	/** The ordinary case: a successor who held nothing resigns nothing and moves no other record. */
	@Test
	void aPromoteeHoldingNothingElseChangesNothing() {
		Succession arms = new Succession(Map.of(THRONE, A_RECRUIT));
		Polity government = hillocks(SITE_ROSTER, Set.of());

		SuccessionPass pass = SuccessionPass.of(afterTheKingDied(court()), TABLE, FORGOTTEN, arms,
				List.of(government));

		assertEquals(List.of(A_RECRUIT), takers(pass));
		assertTrue(pass.queue().isEmpty(), "nothing was resigned, so nothing is carried forward");
		assertSame(government, only(pass.elsewhere()),
				"an entity no resignation touched comes back the record it was handed");
	}

	/** The entity being stepped cannot also be handed in beside itself: two records, one storable. */
	@Test
	void theEntityBeingSteppedCannotAlsoBeNamedElsewhere() {
		Polity mourning = afterTheKingDied(court());

		assertThrows(IllegalArgumentException.class, () -> SuccessionPass.of(mourning, TABLE,
				FORGOTTEN, SeatFill.NOBODY, List.of(mourning)));
	}

	/**
	 * <b>The route on its own</b> (§5): the seat the promotion was into is kept and every other seat
	 * the figure holds, in every entity handed in, is vacated and queued.
	 */
	@Test
	void theRouteKeepsTheSeatJustTakenAndVacatesTheRest() {
		Polity court = new Polity(MOUNTAINHOME, YEAR, CIV_ROSTER,
				List.of(held(THRONE, THE_GENERAL), held(GENERAL, THE_GENERAL),
						held(CAPTAIN, THE_CAPTAIN)),
				A_FULL_TOWN, Set.of(), List.of());
		Polity government = hillocks(SITE_ROSTER, Set.of());

		TenureEnd.Resigned resigned =
				TenureEnd.byPromotion(THE_GENERAL, THE_THRONE, List.of(court, government));

		assertEquals(List.of(THE_GENERALSHIP, THE_MAYORALTY), resigned.seats(),
				"entity by entity as handed in, each in its own seat order");
		assertEquals(Optional.of(THE_GENERAL), seatOf(resigned.polities().get(0), THE_THRONE).current(),
				"the seat the promotion was into is the one thing held back");
		assertTrue(seatOf(resigned.polities().get(0), THE_GENERALSHIP).isVacant());
		assertEquals(List.of(new Departure(THE_GENERALSHIP, THE_GENERAL)),
				resigned.polities().get(0).queue());
		assertEquals(List.of(new Departure(THE_MAYORALTY, THE_GENERAL)),
				resigned.polities().get(1).queue());
		assertEquals(Optional.of(THE_CAPTAIN), seatOf(resigned.polities().get(0), THE_CAPTAINCY)
				.current(), "nobody else's tenure ends");
	}

	/**
	 * A promotion whose figure is not sitting in the seat it names is refused. The seat being kept is
	 * the whole of what this route holds back, so a call that cannot find it would vacate everything
	 * the figure holds — the death route, wearing this one's name.
	 */
	@Test
	void theRouteRefusesAFigureNotSittingInTheSeatItNames() {
		assertThrows(IllegalArgumentException.class,
				() -> TenureEnd.byPromotion(THE_CAPTAIN, THE_THRONE, List.of(court())));
	}

	/** And one entity handed in twice, for {@link TenureEnd#byDeath}'s reason. */
	@Test
	void theRouteRefusesTheSameEntityTwice() {
		Polity court = court();

		assertThrows(IllegalArgumentException.class,
				() -> TenureEnd.byPromotion(KING, THE_THRONE, List.of(court, court)));
	}

	/** The civilization: a king, his general, and the general's captain. */
	private static Polity court() {
		return new Polity(MOUNTAINHOME, YEAR, CIV_ROSTER,
				List.of(held(THRONE, KING), held(GENERAL, THE_GENERAL), held(CAPTAIN, THE_CAPTAIN)),
				A_FULL_TOWN, Set.of(), List.of());
	}

	/** The site government the general is also mayor of — a second entity, in a second store. */
	private static Polity hillocks(List<Identifier> roster, Set<Identifier> superseded) {
		Seat mayoralty = Seat.materialised(HILLOCKS, MAYOR, 0).activated().install(THE_GENERAL);

		return new Polity(HILLOCKS, YEAR, roster, List.of(mayoralty), A_FULL_TOWN, superseded,
				List.of());
	}

	/** The throne vacant and queued, by the route that put it there (§5, V2.2). */
	private static Polity afterTheKingDied(Polity polity) {
		return only(TenureEnd.byDeath(KING, List.of(polity)));
	}

	private static Seat held(Identifier office, FigureId holder) {
		return Seat.materialised(MOUNTAINHOME, office, 0).activated().install(holder);
	}

	private static List<FigureId> takers(SuccessionPass pass) {
		return pass.fills().stream().map(SuccessionPass.Fill::figure).toList();
	}

	private static Optional<FigureId> holderOf(SuccessionPass pass, SeatId id) {
		return seatOf(pass, id).current();
	}

	private static Seat seatOf(SuccessionPass pass, SeatId id) {
		return pass.seats().stream().filter(seat -> seat.id().equals(id)).findFirst().orElseThrow();
	}

	private static Seat seatOf(Polity polity, SeatId id) {
		return polity.seats().stream().filter(seat -> seat.id().equals(id)).findFirst().orElseThrow();
	}

	private static <T> T only(List<T> values) {
		assertEquals(1, values.size());

		return values.get(0);
	}

	private static Identifier dwarfcraft(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}

	/**
	 * A declared rule that seats a named figure per office, recording what it was asked and in which
	 * order. The order is the point: this test is about when a seat is resolved, not about how many
	 * are.
	 */
	private static final class Succession implements SeatFill {
		private final Map<Identifier, FigureId> successors;

		private final List<SeatId> asked = new ArrayList<>();

		private Succession(Map<Identifier, FigureId> successors) {
			this.successors = new LinkedHashMap<>(successors);
		}

		@Override
		public Optional<FigureId> byDeclaredRule(Opening opening, Optional<FigureView> departing) {
			asked.add(opening.seat().id());

			return Optional.ofNullable(successors.get(opening.seat().office()));
		}

		@Override
		public Optional<FigureId> byCascade(Opening opening) {
			return Optional.empty();
		}
	}
}
