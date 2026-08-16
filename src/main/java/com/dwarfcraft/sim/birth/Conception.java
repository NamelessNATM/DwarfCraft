package com.dwarfcraft.sim.birth;

import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SimIdCodecs;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.Objects;

/**
 * A conception the site sweep booked and nothing has honoured yet (§4.2, §4.3): the couple, the
 * year they were drawn, and the year the conception is owed.
 *
 * <p><b>It is not a pregnancy and it reserves nobody.</b> Booking is the first of §4.3's three
 * hops — booked, conceived, born — and every hop re-runs the eligibility test rather than trusting
 * the one before it. A year is long enough for either party to die, to be widowed, or to move, and
 * a booking that survived those would be a birth the sweep's own rules forbid.
 *
 * <p><b>Keyed by the mother, not by the pair.</b> A woman carries one pregnancy at a time, so the
 * mother is what identifies the booking: a sweep run twice over one year books one conception, and
 * a second draw naming a mother who is already booked keeps the first. The father is not part of
 * the key, because two bookings for one mother by two fathers is not a case to disambiguate — it is
 * the case the key exists to make impossible.
 *
 * <p><b>{@code dueIn} is a year and not a date.</b> DF spreads the hops across a ring of day slots
 * and an annual pass has no day to land on (§4.3), so "the coming year" is the next pass and
 * nothing else. The field exists anyway because the drain asks for what is due rather than
 * emptying the store, so a queue that outlives more than one pass still hands back the right year's
 * rows — the same shape {@link com.dwarfcraft.sim.marriage.PendingMarriage} uses for the same
 * reason.
 */
public record Conception(FigureId mother, FigureId father, int bookedIn, int dueIn) {
	public static final Codec<Conception> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			SimIdCodecs.FIGURE.fieldOf("mother").forGetter(Conception::mother),
			SimIdCodecs.FIGURE.fieldOf("father").forGetter(Conception::father),
			Codec.INT.fieldOf("bookedIn").forGetter(Conception::bookedIn),
			Codec.INT.fieldOf("dueIn").forGetter(Conception::dueIn))
			.apply(instance, Conception::new));

	public Conception {
		Objects.requireNonNull(mother, "mother");
		Objects.requireNonNull(father, "father");

		if (mother.equals(father)) {
			throw new IllegalArgumentException("figure " + mother.display() + " was booked to "
					+ "conceive with themselves in year " + bookedIn + "; that is an enrolment that "
					+ "read a figure's own spouse link as naming them");
		}

		if (dueIn <= bookedIn) {
			// A booking due in the year it was made is one the gap cannot happen in, and the gap is
			// what the re-validation exists to let things go wrong in (§4.3).
			throw new IllegalArgumentException("conception of " + mother.display() + " and "
					+ father.display() + " was booked in year " + bookedIn + " and is due in "
					+ dueIn + "; a booking is scheduled ahead of the pass that made it");
		}
	}

	/** A booking made in {@code year} for the next pass, which is the whole of "the coming year". */
	public static Conception inTheComingYear(FigureId mother, FigureId father, int year) {
		return new Conception(mother, father, year, year + 1);
	}

	/** Whether {@code figure} is one of the two. */
	public boolean involves(FigureId figure) {
		return mother.equals(figure) || father.equals(figure);
	}

	@Override
	public String toString() {
		return mother.display() + " by " + father.display() + " booked in " + bookedIn + ", due "
				+ dueIn;
	}
}
