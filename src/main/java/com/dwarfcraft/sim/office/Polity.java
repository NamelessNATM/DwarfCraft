package com.dwarfcraft.sim.office;

import com.dwarfcraft.sim.id.EntityId;
import com.dwarfcraft.sim.id.SeatId;

import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * One entity that declares offices, as the succession pass reads it, and the whole of what the pass
 * reads (§60.2).
 *
 * <h2>The seam that makes the two steps one call</h2>
 *
 * <p>The pass is universal over entities that hold offices, which is civilizations and site
 * governments both — and the two live in different stores, are stepped from different places in the
 * annual cycle, and have nothing else in common. <b>This is the shape they agree on.</b> A per-civ
 * step and a per-government step each build one of these out of their own state and hand it to
 * {@link SuccessionPass#of}; neither gets a pass of its own, and neither is in a position to sort
 * its offices differently, drain its queue differently, or skip a step the other runs.
 *
 * <p>The alternative — a pass that took a civilization and a second one that took a government —
 * was what F2.4 recorded as owed and is exactly the thing that could not stay in step: §4.1's sort
 * direction is counterintuitive and invisible in the output (see {@link OfficeOrder}), so two bodies
 * would agree on the day they were written and diverge silently on the day one was fixed.
 *
 * <h2>Nothing here is stored in this shape</h2>
 *
 * <p>Every component is read off something the entity already keeps, per pass. In particular
 * {@link #positions()} is the roster in <em>declaration</em> order — Pass A copies and sorts it and
 * writes nothing back (§4.1) — and a caller that stored a sorted roster would reach back and change
 * which office its founding ruler was seated in.
 *
 * @param id whose offices these are. The pass is typed on {@link EntityId} rather than on a
 *        civilization for the reason that interface exists at all: a site government is the same
 *        kind of thing to a seat, and a civ-typed field would be right until the second caller
 * @param year the year being run (§A2), never a world clock — a region catching up fills a seat that
 *        fell vacant in year 40 out of the people who were alive in year 40. Handed on to every arm
 *        through {@link Opening#year()}, because liveness, childhood and a minted figure's birth
 *        stamp are all questions about a year rather than about now
 * @param positions the offices the roster declares, in declaration order, unmodified by the pass. An
 *        id no pack ships resolves to an absence and is ordered nowhere (§S3.6.3)
 * @param seats every seat this entity already has, including the seats of offices its roster no
 *        longer names — nothing in this tree deletes a seat, and a pass handed a filtered list would
 *        re-materialise what was filtered out
 * @param population the headcount the population requirement is read against (§8.2)
 * @param supersededOffices the offices a ladder has retired (§8.3), per entity and not per seat.
 *        Nothing sets it yet; the skip is built because a skipped office is invisible to the drain
 *        and the residue both, and that invisibility is the pass's, not the setter's
 * @param queue what was pushed at vacate time since the last pass, in the order the seats fell
 *        empty (§5) — each entry the seat <em>and</em> the figure who left it ({@link Departure}),
 *        because the departing holder the drain hands the heir arm is the entry's and not the
 *        seat's. <b>This is the entity's own queue and the pass consumes all of it</b> — see
 *        {@link SuccessionPass#queue()} for what the caller stores back
 */
public record Polity(EntityId id, int year, List<Identifier> positions, List<Seat> seats,
		int population, Set<Identifier> supersededOffices, List<Departure> queue) {
	public Polity {
		Objects.requireNonNull(id, "id");
		positions = List.copyOf(Objects.requireNonNull(positions, "positions"));
		seats = List.copyOf(Objects.requireNonNull(seats, "seats"));
		supersededOffices = Set.copyOf(Objects.requireNonNull(supersededOffices, "supersededOffices"));
		queue = List.copyOf(Objects.requireNonNull(queue, "queue"));
	}

	/** An entity being stepped for the first time: a roster, a headcount, and nothing built yet. */
	public static Polity of(EntityId id, int year, List<Identifier> positions, int population) {
		return new Polity(id, year, positions, List.of(), population, Set.of(), List.of());
	}

	/**
	 * The same entity a year on, carrying what the pass produced: its seats, and the empty queue the
	 * drain left behind (§4.3).
	 *
	 * <p>Written as one call because the pair is the whole of what a caller stores, and storing one
	 * half is the accumulating queue this task exists to rule out.
	 */
	public Polity after(SuccessionPass pass, int nextYear, int nextPopulation) {
		Objects.requireNonNull(pass, "pass");

		return new Polity(id, nextYear, positions, pass.seats(), nextPopulation, supersededOffices,
				pass.queue());
	}

	/**
	 * <b>The one vacate (§5).</b> The holder of {@code seat} leaves it — by death, by resigning it on
	 * promotion, or with the entity that declared it — and the seat is written empty and pushed onto
	 * the queue here, in one call, because they are one event.
	 *
	 * <p>Every route that ends a tenure comes through this, and there is nothing else for one to
	 * come through: {@link Seat.Held#vacate()} is not visible outside this package and the push is
	 * not a method at all. Two calls would be two routes to get half of it — a seat written empty
	 * and never queued is a vacancy nothing resolves until the residue happens to reach it, and a
	 * seat queued and never emptied is a drain entry offering an occupied seat, which §3 made
	 * unwritable. Both are silent, and both are what one instruction rules out.
	 *
	 * <p><b>Resignation on promotion reaches it too, settled by V2.3.</b> A successor who already
	 * holds an office leaves it here, in whatever entity declared it, and the entry this pushes is
	 * what the recursion resolves before the drain's next entry (§5, {@link TenureEnd#byPromotion}).
	 *
	 * <p><b>And dissolution reaches it, settled by V2.4.</b> When the entity itself is over, every
	 * seat it has a holder in comes through here — including the seats of the site governments it
	 * founded, which are other entities and get their own calls ({@link TenureEnd#byDissolution}).
	 * The entry pushed for such a seat is never drained, because a fallen entity is never stepped
	 * again; it is written all the same, because suppressing it would be a second way to write a
	 * seat empty.
	 *
	 * <p>Nothing else about the entity changes, and in particular the seat keeps its last holder,
	 * its index and its active flag. <b>The entry is what carries the departing figure forward</b>,
	 * not that field: {@link Seat#lastHolder()} names the same person and is carried for parity
	 * (§1.7), and the drain reads the pair this call wrote, which is the one place the seat and the
	 * holder are known to be about a single event (§6, {@link Departure}).
	 *
	 * @throws IllegalArgumentException if this entity has no such seat, or if nobody is sitting in
	 *         it. Nothing deletes a seat, so an id with no record behind it names another entity's
	 *         — and ending a tenure nobody is serving would push a queue entry for a vacancy that
	 *         was already going to be walked, which is the double-push §4.3 exists to have none of
	 */
	public Polity vacate(SeatId seat) {
		Objects.requireNonNull(seat, "seat");

		List<Seat> remaining = new ArrayList<>(seats);
		int standing = indexOf(seat);

		if (!(remaining.get(standing) instanceof Seat.Held held)) {
			throw new IllegalArgumentException("seat " + seat.display() + " of " + id.display()
					+ " is already empty; a tenure is ended by the figure serving it leaving, and "
					+ "the empty seat is retried by existing rather than by being pushed again (§5)");
		}

		remaining.set(standing, held.vacate());

		List<Departure> pushed = new ArrayList<>(queue);

		// The holder is read off the seat as it stands before the vacate, which is the only moment
		// anything can: the record that replaces it has nobody in it, and the pair goes onto the
		// queue together because they are one event.
		pushed.add(new Departure(seat, held.holder()));

		return new Polity(id, year, positions, remaining, population, supersededOffices, pushed);
	}

	/**
	 * The same entity with {@code seat} standing where the record of its id stood — how the pass
	 * writes an install back into the state it is walking (§4.3).
	 *
	 * <p><b>Not a second way to end a tenure, and it cannot become one.</b> Replacing a held seat
	 * with a vacant one would need a vacant seat to hand it, and there are two ways to get one:
	 * {@link Seat.Held#vacate()}, which is package-private and called in exactly one place — the
	 * vacate above — and the constructor, which nothing outside {@link Seat} reaches. So this moves
	 * a record the caller was already holding into the list; it cannot write a state the caller
	 * could not otherwise have built.
	 *
	 * <p>Package-private because the seat list is the pass's to rewrite mid-walk and nobody else's:
	 * a caller outside this package stores what the pass returns (see {@link #after}).
	 *
	 * @throws IllegalArgumentException if this entity has no seat of that id, for {@link #vacate}'s
	 *         reason — nothing deletes a seat, so the id names another entity's
	 */
	Polity with(Seat seat) {
		Objects.requireNonNull(seat, "seat");

		List<Seat> standing = new ArrayList<>(seats);

		standing.set(indexOf(seat.id()), seat);

		return new Polity(id, year, positions, standing, population, supersededOffices, queue);
	}

	/** Where {@code seat} sits in {@link #seats()}, refusing an id this entity has no record of. */
	private int indexOf(SeatId seat) {
		for (int index = 0; index < seats.size(); index++) {
			if (seats.get(index).id().equals(seat)) {
				return index;
			}
		}

		throw new IllegalArgumentException(id.display() + " has no seat " + seat.display()
				+ "; nothing in this tree deletes a seat, so that id names another entity's — and "
				+ "vacating it here would leave the tenure it does belong to open");
	}

	@Override
	public String toString() {
		return id.display() + " in year " + year + " (" + positions.size() + " declared, "
				+ seats.size() + " seated, " + queue.size() + " queued)";
	}
}
