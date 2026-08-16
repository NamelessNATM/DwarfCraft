package com.dwarfcraft.sim.birth;

import com.dwarfcraft.sim.id.FigureId;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * {@link Conceptions} held in memory: what a region's pass books into, and what the commit stage
 * reads out of on its way to {@link ConceptionQueueData}.
 *
 * <p>Keyed by mother, so booking the same woman twice keeps the first record — a region regenerated
 * from its seed produces the identical queue rather than a doubled one, which is the property
 * {@link com.dwarfcraft.sim.marriage.MarriageBook} has and for the same reason (§S4.5).
 *
 * <p>Scratch, and sized like it: a region's pass holds at most one year of a site's quota.
 */
public final class ConceptionBook implements Conceptions {
	private final Map<FigureId, Conception> bookings = new LinkedHashMap<>();

	public ConceptionBook() {
	}

	@Override
	public void book(Conception booking) {
		Objects.requireNonNull(booking, "booking");
		bookings.putIfAbsent(booking.mother(), booking);
	}

	@Override
	public List<Conception> all() {
		return List.copyOf(bookings.values());
	}

	@Override
	public boolean drop(FigureId mother) {
		Objects.requireNonNull(mother, "mother");
		return bookings.remove(mother) != null;
	}

	public int size() {
		return bookings.size();
	}

	@Override
	public String toString() {
		return "ConceptionBook[" + bookings.size() + " booked]";
	}
}
