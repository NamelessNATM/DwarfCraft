package com.dwarfcraft.sim.birth;

import com.dwarfcraft.sim.id.FigureId;

import java.util.ArrayList;
import java.util.List;

/**
 * Where a booked conception waits between the pass that drew it and the pass that honours it
 * (§4.3).
 *
 * <p><b>The queue is world state, not figure state, and here that matters more than it does in
 * DF.</b> Regions are evictable. A couple can be evicted between the booking and the conception,
 * and between the conception and the birth, and the birth still fires — because the booking never
 * lived on them. Nothing about a pending conception is written on either party.
 *
 * <p>Two implementations, the same shape {@link com.dwarfcraft.sim.marriage.Betrothals} has:
 * {@link ConceptionBook} is what a region's pass books into, and {@link ConceptionQueue} is what
 * the commit stage installs it into.
 */
public interface Conceptions {
	/**
	 * Records a booking. Idempotent per mother: a pass run twice over the same year books one
	 * conception, and the earlier record is the one that survives — a second write claiming a later
	 * due year would push a birth back by being retried.
	 */
	void book(Conception booking);

	/** Every booking waiting, in the order they were made. */
	List<Conception> all();

	/**
	 * Forgets {@code mother}'s booking, and answers whether there was one.
	 *
	 * <p>The drain's half of §4.3, and the only removal there is. A booking is spent by the pass it
	 * was owed to whether or not it became a conception: one that failed its re-validation is not
	 * retried next year, because the couple it named no longer exists in the state that made it —
	 * one of them is dead, or elsewhere, or widowed — and a queue that kept it would be a sweep
	 * quietly waiting for the world to change back.
	 */
	boolean drop(FigureId mother);

	/**
	 * Every booking owed by {@code year} — due in it, or in a year the asking scope has already run.
	 *
	 * <p><b>{@code year} is the asking scope's, never the world's</b> (§A2). A region catching up at
	 * year 40 conceives what it booked in 39 while global history sits at 300, and the same store
	 * asked by the same code at both tiers answers each of them about its own clock.
	 *
	 * <p><b>Owed by rather than owed in.</b> A scope drains in its own order, one year at a time, so
	 * a row is met in exactly the year it came due. The inequality is what happens if that ever
	 * stops being true: nothing here expires a booking, because the re-validation is what disposes
	 * of one the world has moved past, and it can only do that if the row reaches it.
	 */
	default List<Conception> dueBy(int year) {
		List<Conception> owed = new ArrayList<>();

		for (Conception booking : all()) {
			if (booking.dueIn() <= year) {
				owed.add(booking);
			}
		}

		return List.copyOf(owed);
	}

	/** A scope that books nothing. What a tier with no store answers, rather than a null. */
	static Conceptions none() {
		return new Conceptions() {
			@Override
			public void book(Conception booking) {
			}

			@Override
			public List<Conception> all() {
				return List.of();
			}

			@Override
			public boolean drop(FigureId mother) {
				return false;
			}
		};
	}
}
