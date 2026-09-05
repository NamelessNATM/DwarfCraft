package com.dwarfcraft.sim.office;

import com.dwarfcraft.sim.figure.FigureView;
import com.dwarfcraft.sim.id.EntityId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SeatId;

import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * The succession pass: four steps, in DF's order, on one body handed a bare entity (§60.2).
 *
 * <p>Pass A sorts ({@link OfficeOrder}), Pass B materialises and scans ({@link SeatScan}), the drain
 * walks the queue pushed at vacate time (§4.3), and the residue walks whatever is still empty
 * (§4.4). The per-civilization step and the per-site-government step call this and nothing else —
 * see {@link Polity} for why that is the point rather than a tidiness.
 *
 * <h2>The drain and the residue are one body because the difference between them is two lines</h2>
 *
 * <p>They walk different worklists in different orders and ask different arms, and everything else
 * about them is the same: resolve the seat as it stands <em>now</em>, refuse it if some earlier
 * entry has already filled it, offer it, install what comes back. Splitting them would put the
 * mid-pass seat state on both sides of a boundary, and the whole reason §7.2's pool builder can say
 * "holding no office at all" is that the figure the drain seated three entries ago is holding one by
 * the time the residue asks.
 *
 * <h2>A promotion is resolved where it happens, and that is the one recursion here</h2>
 *
 * <p>Taking a seat ends every other tenure the taker was serving (§5, {@link TenureEnd#byPromotion}),
 * and those seats are refilled <em>immediately</em> — depth-first, across entities, before the walk
 * that seated them reaches its next entry. So the install below is not the end of a step: it is the
 * top of one, and a monarch's succession can open a generalship, whose successor opens a mayoralty
 * in a different entity, all inside the drain's first queue entry.
 *
 * <p><b>Immediate rather than enqueued, and the difference is not tidiness.</b> An office whose
 * holder was promoted away is vacant from the moment of the promotion, and every later question in
 * this same pass — §7.2's pool of figures holding no office at all, §7.4's rejection of anyone
 * already outranking the seat — is asked against the state the promotion left. Deferring the refill
 * to next year would be a different world, not a slower one: the residue would spend this year's
 * draws over a roster that still counted the promotee as seated.
 *
 * <p><b>The recursion terminates because a seat is resigned once per pass.</b> Each level consumes
 * at least one seat out of a fixed set — the seats of the entities in the room — so the depth is
 * bounded by that set and nothing about the arms is relied on for it. A seat reached a second time
 * is refused loudly rather than walked: it would be a tenure with no year in it, and a pass that
 * quietly allowed it would be one whose only bound is that the arms eventually run out of people.
 *
 * <h2>The queue clears every pass, and it clears whether or not anybody was found</h2>
 *
 * <p>Every entry is consumed: one declared-rule resolution, and then the entry is gone. It is gone
 * when the arm answered with nobody, gone when the seat was already filled by an earlier entry, and
 * gone when the office was superseded out from under it. <b>What persists is the seat</b>, which is
 * still vacant, still active, still carrying the holder who left it, and still first in line for the
 * residue in this same pass and for the drain-less residue in every pass after.
 *
 * <p>That is the whole of the difference between the two models, and it is why the empty seat had to
 * be a record before this could be written (§2.1). A queue that carried the vacancy would have to
 * keep an entry alive across years to retry it, and an entry that survives its pass is an entry that
 * can be pushed twice — a seat empty for forty years arriving at year 41 as forty entries naming it.
 * A seat that carries its own vacancy is retried by <em>existing</em>, and there is nothing to
 * accumulate.
 *
 * <h2>It writes nothing and it chooses nobody</h2>
 *
 * <p>Nothing here mutates its arguments and nothing is stored: the sort is recomputed, the scan is
 * recomputed, and what comes back is a new seat list for the caller to store. Every choice of a
 * person is behind {@link SeatFill}, and no randomness is spent in this file at all — which is what
 * lets §11's draw-count parity be a measurement of the arms rather than of the walk.
 *
 * @param seats every seat the entity holds at the close of the pass — the ones it arrived with, the
 *        ones Pass B materialised, and the ones this pass filled, in Pass B's order. What the caller
 *        stores back
 * @param queue what the entity carries into next year, which is <b>empty unless a promotion opened
 *        a seat mid-pass</b> (§5). Every entry the pass was handed is consumed however it went, and
 *        it is a field rather than an instruction in prose because the clear is a write the
 *        <em>caller</em> makes when it stores the result (see {@link Polity#after}) — a caller that
 *        stored the seats and kept the old queue is the accumulating queue this pass is written to
 *        rule out. There is nothing for a later pass to do with a drained entry: the seat it named
 *        is in {@link #seats()}, filled or vacant, and either answer is complete. What can be here
 *        is the other kind of entry: a seat a successor resigned during this pass, pushed by the one
 *        vacate and offered once at the moment it fell. Filled or not, it goes forward — the drain
 *        that meets it next year consumes it doing nothing if somebody is sitting there, and a seat
 *        still empty is one Pass B will scan into the residue anyway. Each entry carries the figure
 *        who left the seat as well as the seat ({@link Departure}), which is where the drain's
 *        departing holder comes from
 * @param fills who took a seat and through which arm, in the order it happened — the drain's fills
 *        first, in queue order, then the residue's, least senior first. This is the pass's whole
 *        output apart from the seats: the incumbency, the succession event (§1.8) and the membership
 *        are the caller's writes, because a body that recorded them could not be run over a
 *        speculative year
 * @param stillVacant every seat that was offered to an arm and came back empty, in Pass A's order.
 *        Tier 4's outcome, stated as a value: unparked, unflagged, retried next year (§7.5). Named
 *        rather than left to be derived, because "nothing happened" and "the pass did not run" are
 *        the pair this project keeps having to tell apart
 * @param receivedOffices Pass B's stamp — whether any office was materialised for this entity at all
 *        (§4.2)
 * @param elsewhere the other entities the pass was handed, as they stand at its close, in the order
 *        they were handed in — carrying the seats a promotion resigned over there and the seats the
 *        recursion filled in their place. <b>Every one of them is the caller's to store</b>, and
 *        dropping one leaves a figure holding an office they resigned in the same breath as taking
 *        another, which is the state §7.2's pool builder assumes cannot exist. Empty when the pass
 *        was handed nothing else, which is what a caller with no link walk yet gets
 */
public record SuccessionPass(List<Seat> seats, List<Departure> queue, List<Fill> fills,
		List<Seat.Vacant> stillVacant, boolean receivedOffices, List<Polity> elsewhere) {
	public SuccessionPass {
		seats = List.copyOf(Objects.requireNonNull(seats, "seats"));
		queue = List.copyOf(Objects.requireNonNull(queue, "queue"));
		fills = List.copyOf(Objects.requireNonNull(fills, "fills"));
		stillVacant = List.copyOf(Objects.requireNonNull(stillVacant, "stillVacant"));
		elsewhere = List.copyOf(Objects.requireNonNull(elsewhere, "elsewhere"));
	}

	/**
	 * Runs the pass over {@code polity} for its year.
	 *
	 * @param offices the office table the roster's ids are resolved through. Shared, because one
	 *        office is named by several rosters (see {@link Office})
	 * @param figures how a {@link FigureId} becomes a record. Read-only and answer-always: a departing
	 *        holder the ledger can no longer produce comes back empty, and the drain degrades rather
	 *        than aborting the entity's whole year over one forgotten figure
	 * @param fill the two arms (§6, §7). {@link SeatFill#NOBODY} runs the walk over a world where
	 *        nobody qualifies for anything, which is a real year rather than a test-only one
	 * @throws IllegalArgumentException if the queue names a seat this entity does not have. A seat is
	 *         pushed at the moment its holder leaves it and nothing in this tree deletes one, so an
	 *         id with no record behind it is a queue belonging to somebody else — and dropping it
	 *         quietly would leave a real seat unresolved in the entity it does belong to
	 */
	public static SuccessionPass of(Polity polity, Offices offices, Figures figures, SeatFill fill) {
		return of(polity, offices, figures, fill, List.of());
	}

	/**
	 * Runs the pass over {@code polity}, with the other entities its promotees might already hold
	 * offices in on hand (§5).
	 *
	 * <p>A promotion resigns every office the successor was holding, wherever it was declared, and
	 * refills it in the same call — so an entity that is not in this list is one the pass cannot
	 * reach, and a monarch crowned here stays mayor over there until that government's own step
	 * comes round. <b>The caller's link walk decides the reach</b>, which is
	 * {@link TenureEnd#byDeath}'s rule and is here for the same reason: a pass that could find a
	 * promotee's second office anywhere in the world would be scanning every polity to do it.
	 *
	 * @param elsewhere the other entities, each stepped only where a resignation touches it —
	 *        nothing here runs Pass A, Pass B, a drain or a residue over them. <b>They come back in
	 *        {@link #elsewhere()} and are the caller's to store</b>
	 * @throws IllegalArgumentException if {@code elsewhere} names an entity twice or names the one
	 *         being stepped
	 */
	public static SuccessionPass of(Polity polity, Offices offices, Figures figures, SeatFill fill,
			List<Polity> elsewhere) {
		Objects.requireNonNull(polity, "polity");
		Objects.requireNonNull(offices, "offices");
		Objects.requireNonNull(figures, "figures");
		Objects.requireNonNull(fill, "fill");
		Objects.requireNonNull(elsewhere, "elsewhere");

		List<Office> order = OfficeOrder.leastSeniorFirst(polity.positions(), offices);
		SeatScan scan = SeatScan.of(polity.id(), order, polity.seats(), polity.population(),
				polity.supersededOffices());

		// The seat state as it stands mid-pass, in Pass B's order and across every entity the caller
		// named. Every read below goes through this rather than through the scan's own lists: a seat
		// the drain filled at entry 2 has to be a Held one at entry 3, and the scan is a snapshot of
		// the moment before any of that. The entity being stepped enters carrying Pass B's seats and
		// an empty queue — the drain is holding the one it arrived with, and what accumulates here is
		// what the resignations push.
		Walk walk = new Walk(Realm.of(new Polity(polity.id(), polity.year(), polity.positions(),
				scan.seats(), polity.population(), polity.supersededOffices(), List.of()), elsewhere,
				offices), figures, fill, new ArrayList<>(), new LinkedHashSet<>(), polity.year());

		Map<Identifier, Office> declared = new LinkedHashMap<>();

		for (Office office : order) {
			declared.put(office.id(), office);
		}

		// The seats any arm may be handed, and the offices they are of, taken off Pass B's worklist
		// and off nothing else. An office Pass B skipped — superseded, or dropped from the roster —
		// has no entry here at all, so its invisibility is an absence at the door rather than a
		// filter the drain and each tier of the residue have to keep agreeing on (§4.2).
		Map<Identifier, Office> visitable = new LinkedHashMap<>();
		Set<SeatId> enqueued = new LinkedHashSet<>();

		for (Seat.Vacant vacancy : scan.vacancies()) {
			visitable.put(vacancy.office(), declared.get(vacancy.office()));
			enqueued.add(vacancy.id());
		}

		drain(polity, walk, visitable, enqueued);
		residue(polity, walk, visitable, scan);

		List<Seat.Vacant> stillVacant = new ArrayList<>();

		for (Seat.Vacant vacancy : scan.vacancies()) {
			if (walk.seat(polity.id(), vacancy.id()) instanceof Seat.Vacant open) {
				stillVacant.add(open);
			}
		}

		Polity closed = walk.realm().stepping();

		return new SuccessionPass(closed.seats(), closed.queue(), walk.fills(), stillVacant,
				scan.receivedOffices(), walk.realm().elsewhere());
	}

	/**
	 * §4.3. Forward over the queue, one declared-rule resolution per entry, and the queue is gone
	 * afterwards however the entries went.
	 *
	 * <p>Three entries are consumed without an arm being asked, and each is an absence rather than a
	 * rule of its own. A seat of an office Pass B skipped is not visitable at all. A seat that is
	 * inactive was never enqueued by Pass B, so no draw is spent finding out. And a seat some earlier
	 * entry has already filled is {@link Seat.Held} by the time this one reaches it — the seat cannot
	 * be offered because {@code install} does not exist on it (§3), so the duplicate push that DF
	 * resolves by silently clobbering an incumbent is not a call this can make.
	 */
	private static void drain(Polity polity, Walk walk, Map<Identifier, Office> visitable,
			Set<SeatId> enqueued) {
		for (Departure queued : polity.queue()) {
			Seat seat = walk.seat(polity.id(), queued.seat());

			if (seat == null) {
				throw new IllegalArgumentException(polity.id().display() + "'s queue names seat "
						+ queued.seat().display() + ", which it has no record of; a seat is pushed at "
						+ "the moment its holder leaves it and nothing deletes one, so this queue is "
						+ "another entity's and the seat it names is going unresolved there (§5)");
			}

			if (!enqueued.contains(queued.seat()) || !(seat instanceof Seat.Vacant vacant)) {
				continue;
			}

			// The departing holder is the entry's, never Seat#lastHolder(): the queue is what the
			// vacate wrote, in one call, about one event (§6, Departure). The field names the same
			// figure today and is carried for parity, and reading it here would make the arm switch
			// depend on a record nothing else consults.
			//
			// The one degrade this step makes, and it is the departing holder rather than the seat.
			// A stripped or forgotten figure is not a broken record — §S2.3 says resolution always
			// answers and may answer with less — and the heir arm's whole input is somebody to
			// gather child links from. Empty is what a seat nobody ever held hands it too, so the
			// arm has one case rather than two, and the alternative is aborting an entity's year
			// over a figure the world has stopped remembering.
			Optional<FigureView> departing = walk.figures().resolve(queued.departing());
			Opening opening = opening(vacant, visitable, walk);

			install(walk, opening, walk.fill().byDeclaredRule(opening, departing),
					Route.DECLARED_RULE);
		}
	}

	/**
	 * §4.4. Every seat still vacant, in Pass A's order, through the cascade.
	 *
	 * <p>Walked over Pass B's vacancy list rather than over whatever the drain left, because the
	 * order is the one thing about this step that is load-bearing: least senior first is what decides
	 * which seat spends the pass's first draw (§10), and a list rebuilt from the drain's leavings
	 * would be in the order they happened to be queued in.
	 */
	private static void residue(Polity polity, Walk walk, Map<Identifier, Office> visitable,
			SeatScan scan) {
		for (Seat.Vacant scanned : scan.vacancies()) {
			if (!(walk.seat(polity.id(), scanned.id()) instanceof Seat.Vacant vacant)) {
				continue;
			}

			Opening opening = opening(vacant, visitable, walk);

			install(walk, opening, walk.fill().byCascade(opening), Route.CASCADE);
		}
	}

	/**
	 * The opening the drain and the residue offer, which is always one of the stepped entity's: the
	 * two of them walk that entity's queue and that entity's scan. A seat elsewhere is only ever
	 * reached through a resignation, and {@link Realm#opening} is where that one is built, against
	 * its own entity's seats and its own entity's roster.
	 */
	private static Opening opening(Seat.Vacant vacant, Map<Identifier, Office> visitable, Walk walk) {
		return new Opening(vacant, visitable.get(vacant.office()), walk.realm().stepping().seats(),
				walk.year());
	}

	/**
	 * Somebody takes the seat, or nobody does — and if somebody does, the offices they were already
	 * holding open in the same breath (§5).
	 *
	 * <p>The resignation is here rather than at each of the three call sites because it is not a
	 * property of which walk found the seat: a promotion is a promotion whether the drain, the
	 * residue or another resignation produced it, and the one thing all three have in common is this
	 * line.
	 */
	private static void install(Walk walk, Opening opening, Optional<FigureId> taker, Route route) {
		Objects.requireNonNull(taker, "an arm answered null rather than with nobody; leaving a seat "
				+ "empty is an outcome and has a value (§7.5)");

		if (taker.isEmpty()) {
			return;
		}

		Seat.Held held = opening.seat().install(taker.get());

		walk.realm().seat(held);
		walk.fills().add(new Fill(held, route));

		resign(walk, held);
	}

	/**
	 * §5's second route, resolved where it happens. Every other seat the new holder was sitting in —
	 * in this entity and in every other one the caller named — is vacated by
	 * {@link TenureEnd#byPromotion}, and each is then offered <b>at once</b>, depth-first, in the
	 * order the walk found them: the successor to a resigned generalship resigns their own offices
	 * before the second resigned seat is looked at, let alone before the drain's next entry.
	 *
	 * <p><b>The declared rule is the arm, and the departing holder is the promotee.</b> A resigned
	 * seat is a seat something pushed, with a holder who left it, which is the drain's own shape
	 * arriving a year early — so it gets one declared-rule resolution and no cascade. The promotee
	 * is handed down <em>directly</em> rather than read back off the entry the resignation pushed:
	 * the figure is in hand here, and a route through the queue would be a second reader of a fact
	 * this call already has. If that answers
	 * with nobody the seat stays vacant, keeps its queue entry, and is walked by next year's pass
	 * like any other vacancy; the cascade's turn at it is next year's, because this year's residue
	 * walks Pass B's list and Pass B saw the seat occupied.
	 */
	private static void resign(Walk walk, Seat.Held taken) {
		TenureEnd.Resigned resigned =
				TenureEnd.byPromotion(taken.holder(), taken.id(), walk.realm().all());

		walk.realm().replace(resigned.polities());

		for (SeatId seat : resigned.seats()) {
			if (!walk.resigned().add(seat)) {
				throw new IllegalStateException("seat " + seat.display() + " is resigned twice in one "
						+ "pass, the second time by " + taken.holder().display() + " on taking "
						+ taken.id().display() + "; a seat changing hands twice inside one year is a "
						+ "tenure with no year in it, and the walk that produced it has no bound "
						+ "except the arms running out of people (§5)");
			}

			// An absence rather than a rule, and the same list Pass B skips on: the seat may be
			// inactive, or of an office its own entity superseded, dropped or never had shipped. A
			// promotion reaching into an entity does not get to fill a seat that entity's own pass
			// would not have visited.
			Optional<Opening> opening = walk.realm().opening(seat, walk.year());

			if (opening.isEmpty()) {
				continue;
			}

			Optional<FigureView> departing = walk.figures().resolve(taken.holder());

			install(walk, opening.get(), walk.fill().byDeclaredRule(opening.get(), departing),
					Route.RESIGNATION);
		}
	}

	/**
	 * What the walk carries: the state, the two seams it asks, what it has produced, and the year.
	 *
	 * <p>One argument rather than six, because {@link #install} and {@link #resign} call each other
	 * and a recursion whose parameter list is the whole context is a recursion nobody will add a
	 * step to.
	 *
	 * @param resigned every seat a promotion has opened during this pass. <b>What bounds the
	 *        recursion</b> — see the class note; each level adds at least one and the set it draws
	 *        from is the seats of the entities in the room
	 */
	private record Walk(Realm realm, Figures figures, SeatFill fill, List<Fill> fills,
			Set<SeatId> resigned, int year) {
		/** The seat as it stands now, in the entity being stepped, or {@code null} if it has none. */
		Seat seat(EntityId entity, SeatId id) {
			return realm.seatOf(entity, id).orElse(null);
		}
	}

	/**
	 * How a {@link FigureId} becomes a record, narrowed to the one question the drain asks (§S2.3).
	 *
	 * <p>The pass takes this rather than the ledger because the pass has no business reaching a mint,
	 * and because the whole of what it does with a figure is hand them to an arm. Satisfied by
	 * {@code FigureLedger::resolve}.
	 */
	@FunctionalInterface
	public interface Figures {
		/**
		 * What is known about {@code id}: their record, their stub, or nothing at all. Never throws
		 * on an id the world never minted — that is the case the drain degrades on.
		 */
		Optional<FigureView> resolve(FigureId id);
	}

	/**
	 * Somebody took a seat.
	 *
	 * @param seat the seat as it stands after the install, which carries the entity, the office, the
	 *        index and the holder — so this is one field rather than four that could disagree
	 * @param route which of the two walks produced them. Not the arm: whether the declared rule
	 *        answered through the heir search or the by-position source, and which tier of the
	 *        cascade paid, are the arms' to report when they are built (§6, §7). This is what the
	 *        body knows, which is which worklist the seat was on
	 */
	public record Fill(Seat.Held seat, Route route) {
		public Fill {
			Objects.requireNonNull(seat, "seat");
			Objects.requireNonNull(route, "route");
		}

		/** Who took it. */
		public FigureId figure() {
			return seat.holder();
		}

		@Override
		public String toString() {
			return seat.holder().display() + " takes " + seat.office() + "#" + seat.index() + " by "
					+ route;
		}
	}

	/** Which of the three walks a seat was filled on. */
	public enum Route {
		/** The drain: a seat something pushed, resolved by the office's declared rule (§4.3, §6). */
		DECLARED_RULE,

		/** The residue: a seat still empty when the drain was done, through the cascade (§4.4, §7). */
		CASCADE,

		/**
		 * A seat a successor resigned on being promoted, refilled in the same call the promotion
		 * happened in (§5). The arm is the declared rule, as the drain's is — what this says is that
		 * the seat was not on either worklist when the pass began, because somebody was sitting in
		 * it.
		 */
		RESIGNATION
	}
}
