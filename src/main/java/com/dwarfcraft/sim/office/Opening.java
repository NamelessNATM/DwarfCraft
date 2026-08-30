package com.dwarfcraft.sim.office;

import java.util.List;
import java.util.Objects;

/**
 * One vacant seat, as the arm being asked to fill it sees it (§4.3, §4.4).
 *
 * <p>The declared-rule function (§6) and the residue cascade (§7) are handed the same four things,
 * and the reason is that both of them are answering one question — <em>who takes this seat, in this
 * year</em> — out of pools built the same way. Two argument lists would be two places for the year
 * or the mid-pass state to go missing from.
 *
 * @param seat the seat being filled. Vacant by type: an arm is never offered an occupied seat, so
 *        neither arm has a case for one and neither can express the overwrite (see {@link Seat})
 * @param office what the seat is of, resolved. Carries the precedence the candidate rejection reads
 *        (§7.4) and the threshold Pass B already read (§8.2)
 * @param seats every seat this entity holds <b>as it stands at this point in the pass</b>, including
 *        the ones filled earlier in the same pass. This is what makes §7.2's pool filter — a
 *        candidate must hold no office at all — answerable: the figure the drain seated three
 *        entries ago holds an office now, and a pool built against the seats the pass <em>started</em>
 *        with would offer them a second seat in the same year. Copied per call rather than handed as
 *        a live view, because an arm reading a list that changes underneath it is the same bug with
 *        no line of code to point at
 * @param year the year being run, from {@link Polity#year()}. Liveness, childhood and a minted
 *        figure's birth stamp are all questions about this year rather than about the world clock
 */
public record Opening(Seat.Vacant seat, Office office, List<Seat> seats, int year) {
	public Opening {
		Objects.requireNonNull(seat, "seat");
		Objects.requireNonNull(office, "office");
		seats = List.copyOf(Objects.requireNonNull(seats, "seats"));

		if (!seat.office().equals(office.id())) {
			throw new IllegalArgumentException("seat " + seat + " is offered to an arm as an opening "
					+ "of " + office.id() + "; the office is what the arm reads precedence off, so a "
					+ "mismatched pair would reject candidates against the wrong rank");
		}

		if (!seat.active()) {
			throw new IllegalArgumentException("seat " + seat + " is offered to an arm while "
					+ "inactive; an inactive seat is a record no tier visits and the refusal belongs "
					+ "at the enqueue, before any draw is spent on it (§4.2, §1.4)");
		}
	}

	@Override
	public String toString() {
		return seat + " in year " + year;
	}
}
