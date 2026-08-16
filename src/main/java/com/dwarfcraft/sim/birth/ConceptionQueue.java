package com.dwarfcraft.sim.birth;

import com.dwarfcraft.sim.id.FigureId;

import java.util.List;
import java.util.Objects;

/**
 * The world's conception queue (§4.3): the global tier of {@link Conceptions}, and what a region's
 * {@link ConceptionBook} becomes when the commit stage installs it.
 *
 * <p><b>It resolves no figures, for the reason the marriage queue does not (§S2.3).</b> A booking
 * names two ids and nothing here asks whether either of them is recorded, alive, married or in a
 * loaded region. The drain asks all of that, from the scope it runs in, in the year it runs — which
 * is where §4.3 puts the question and is the whole reason the gap is safe.
 *
 * <p>Cheap to build: it wraps the already-loaded records. Callers make one per use rather than
 * holding it across ticks. Server thread only.
 */
public final class ConceptionQueue implements Conceptions {
	private final ConceptionQueueData data;

	public ConceptionQueue(ConceptionQueueData data) {
		this.data = Objects.requireNonNull(data, "data");
	}

	/** Books a conception drawn by the live clock. Idempotent per mother, like every other write. */
	@Override
	public void book(Conception booking) {
		install(booking);
	}

	/**
	 * Installs a booking produced by a generation pass, and answers whether it was new.
	 *
	 * <p>Keyed rather than appended, so a region generated twice recognises what the first pass
	 * booked rather than queueing it again (§S4.5). The boolean is for the commit report: a
	 * re-commit and a century that booked twice as many conceptions should not read the same.
	 */
	public boolean install(Conception booking) {
		Objects.requireNonNull(booking, "booking");

		if (data.contains(booking.mother())) {
			return false;
		}

		data.put(booking);
		return true;
	}

	/** Every booking waiting, whatever year it is owed in. */
	@Override
	public List<Conception> all() {
		return data.entries();
	}

	/** Forgets a booking the drain has spent (§4.3). */
	@Override
	public boolean drop(FigureId mother) {
		Objects.requireNonNull(mother, "mother");
		return data.remove(mother);
	}

	/** How many bookings the world is holding. */
	public int size() {
		return data.size();
	}
}
