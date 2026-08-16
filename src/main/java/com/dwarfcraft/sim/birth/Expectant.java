package com.dwarfcraft.sim.birth;

import com.dwarfcraft.sim.figure.FigureBook;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SiteId;

import java.util.Objects;

/**
 * One enrolled member of a site's candidate pool (§4.2): a woman who could conceive this year, and
 * the husband she would conceive by.
 *
 * <p><b>Built by {@link BirthEnrolment} and by nothing else</b>, so the four conditions are asked in
 * exactly one place. A pool entry that could be constructed directly would be a fifth way for a
 * couple to reach a booking, and the sweep's whole shape is that there is one.
 *
 * <p><b>Never persisted, and rebuilt from scratch every pass</b> (§4.2). The pool is not a store
 * with a membership to keep in sync: it is what this year's residents, this year's spouse links and
 * this year's addresses amount to, and next year asks all three again.
 */
public record Expectant(SiteId home, FigureBook.Life mother, FigureId father) {
	public Expectant {
		Objects.requireNonNull(home, "home");
		Objects.requireNonNull(mother, "mother");
		Objects.requireNonNull(father, "father");

		if (mother.figure().equals(father)) {
			throw new IllegalArgumentException("figure " + father.display() + " was enrolled as "
					+ "their own husband; that is a spouse link whose two ends are one person");
		}
	}

	/** The booking this candidate becomes if the sweep draws them in {@code year}. */
	public Conception bookedIn(int year) {
		return Conception.inTheComingYear(mother.figure(), father, year);
	}

	@Override
	public String toString() {
		return mother.figure().display() + " and " + father.display() + " of " + home.display();
	}
}
