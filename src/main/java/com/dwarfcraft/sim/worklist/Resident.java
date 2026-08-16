package com.dwarfcraft.sim.worklist;

import com.dwarfcraft.sim.figure.FigureBook;
import com.dwarfcraft.sim.id.SiteId;

import java.util.Objects;

/**
 * One member of the {@code resident} work-list: somebody alive, and the settlement they live in
 * (§4.2, §A3).
 *
 * <p><b>The list this belongs to answers two questions with one walk, which is why it is residents
 * and not mothers.</b> The site sweep needs a headcount per settlement to close its quota against
 * (§4.1) <em>and</em> a candidate pool to draw from (§4.2), and the pool is a subset of the
 * headcount — so a list of already-enrolled candidates would leave the quota with nothing to count,
 * and counting it separately would be a second walk over the same people.
 *
 * <p><b>The home site is on the member rather than looked up</b>, for the reason it is on
 * {@link com.dwarfcraft.sim.marriage.Suitor}: one list serves every site by being grouped on
 * {@link #home}, and it keeps the beasts out structurally — they live nowhere, so they are on no
 * site's roll (§A6.5).
 *
 * <p>It is a value and not a handle, and the list is rebuilt every year, so nothing here outlives
 * the pass that built it (§S2.1).
 */
public record Resident(SiteId home, FigureBook.Life life) {
	public Resident {
		Objects.requireNonNull(home, "home");
		Objects.requireNonNull(life, "life");
	}

	@Override
	public String toString() {
		return life.figure().display() + " of " + home.display();
	}
}
