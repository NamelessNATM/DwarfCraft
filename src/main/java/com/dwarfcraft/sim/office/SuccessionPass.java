package com.dwarfcraft.sim.office;

import com.dwarfcraft.sim.figure.FigureView;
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
 * @param queue <b>empty, always.</b> A field rather than an instruction in prose, because the clear
 *        is a write the <em>caller</em> makes when it stores the result (see {@link Polity#after}),
 *        and a caller that stored the seats and kept the old queue is the accumulating queue this
 *        pass is written to rule out. There is nothing for a later pass to do with a drained entry:
 *        the seat it named is in {@link #seats()}, filled or vacant, and either answer is complete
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
 */
public record SuccessionPass(List<Seat> seats, List<SeatId> queue, List<Fill> fills,
		List<Seat.Vacant> stillVacant, boolean receivedOffices) {
	public SuccessionPass {
		seats = List.copyOf(Objects.requireNonNull(seats, "seats"));
		queue = List.copyOf(Objects.requireNonNull(queue, "queue"));
		fills = List.copyOf(Objects.requireNonNull(fills, "fills"));
		stillVacant = List.copyOf(Objects.requireNonNull(stillVacant, "stillVacant"));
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
		Objects.requireNonNull(polity, "polity");
		Objects.requireNonNull(offices, "offices");
		Objects.requireNonNull(figures, "figures");
		Objects.requireNonNull(fill, "fill");

		List<Office> order = OfficeOrder.leastSeniorFirst(polity.positions(), offices);
		SeatScan scan = SeatScan.of(polity.id(), order, polity.seats(), polity.population(),
				polity.supersededOffices());

		// The seat state as it stands mid-pass, keyed by id and in Pass B's order. Every read below
		// goes through this rather than through the scan's own lists: a seat the drain filled at
		// entry 2 has to be a Held one at entry 3, and the scan is a snapshot of the moment before
		// any of that.
		Map<SeatId, Seat> state = new LinkedHashMap<>();

		for (Seat seat : scan.seats()) {
			state.put(seat.id(), seat);
		}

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

		List<Fill> fills = new ArrayList<>();

		drain(polity, state, visitable, enqueued, figures, fill, fills);
		residue(polity, state, visitable, scan, fill, fills);

		List<Seat.Vacant> stillVacant = new ArrayList<>();

		for (Seat.Vacant vacancy : scan.vacancies()) {
			if (state.get(vacancy.id()) instanceof Seat.Vacant open) {
				stillVacant.add(open);
			}
		}

		return new SuccessionPass(List.copyOf(state.values()), List.of(), fills, stillVacant,
				scan.receivedOffices());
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
	private static void drain(Polity polity, Map<SeatId, Seat> state, Map<Identifier, Office> visitable,
			Set<SeatId> enqueued, Figures figures, SeatFill fill, List<Fill> fills) {
		for (SeatId queued : polity.queue()) {
			Seat seat = state.get(queued);

			if (seat == null) {
				throw new IllegalArgumentException(polity.id().display() + "'s queue names seat "
						+ queued.display() + ", which it has no record of; a seat is pushed at the "
						+ "moment its holder leaves it and nothing deletes one, so this queue is "
						+ "another entity's and the seat it names is going unresolved there (§5)");
			}

			if (!enqueued.contains(queued) || !(seat instanceof Seat.Vacant vacant)) {
				continue;
			}

			// The one degrade this step makes, and it is the departing holder rather than the seat.
			// A stripped or forgotten figure is not a broken record — §S2.3 says resolution always
			// answers and may answer with less — and the heir arm's whole input is somebody to
			// gather child links from. Empty is what a seat nobody ever held hands it too, so the
			// arm has one case rather than two, and the alternative is aborting an entity's year
			// over a figure the world has stopped remembering.
			Optional<FigureView> departing = vacant.lastHolder().flatMap(figures::resolve);
			Opening opening = opening(vacant, visitable, state, polity.year());

			install(state, fills, opening, fill.byDeclaredRule(opening, departing), Route.DECLARED_RULE);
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
	private static void residue(Polity polity, Map<SeatId, Seat> state,
			Map<Identifier, Office> visitable, SeatScan scan, SeatFill fill, List<Fill> fills) {
		for (Seat.Vacant scanned : scan.vacancies()) {
			if (!(state.get(scanned.id()) instanceof Seat.Vacant vacant)) {
				continue;
			}

			Opening opening = opening(vacant, visitable, state, polity.year());

			install(state, fills, opening, fill.byCascade(opening), Route.CASCADE);
		}
	}

	private static Opening opening(Seat.Vacant vacant, Map<Identifier, Office> visitable,
			Map<SeatId, Seat> state, int year) {
		return new Opening(vacant, visitable.get(vacant.office()), List.copyOf(state.values()), year);
	}

	private static void install(Map<SeatId, Seat> state, List<Fill> fills, Opening opening,
			Optional<FigureId> taker, Route route) {
		Objects.requireNonNull(taker, "an arm answered null rather than with nobody; leaving a seat "
				+ "empty is an outcome and has a value (§7.5)");

		if (taker.isEmpty()) {
			return;
		}

		Seat.Held held = opening.seat().install(taker.get());

		state.put(held.id(), held);
		fills.add(new Fill(held, route));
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

	/** Which of the two walks a seat was filled on. */
	public enum Route {
		/** The drain: a seat something pushed, resolved by the office's declared rule (§4.3, §6). */
		DECLARED_RULE,

		/** The residue: a seat still empty when the drain was done, through the cascade (§4.4, §7). */
		CASCADE
	}
}
