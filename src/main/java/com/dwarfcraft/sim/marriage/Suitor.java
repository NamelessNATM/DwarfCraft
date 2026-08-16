package com.dwarfcraft.sim.marriage;

import com.dwarfcraft.sim.figure.FigureBook;
import com.dwarfcraft.sim.id.SiteId;

import java.util.Objects;

/**
 * One member of the {@code single} work-list: somebody unmarried, and the settlement they live in
 * (§3.1, §A3).
 *
 * <p><b>The home site is on the member rather than looked up, and that is what lets one list serve
 * every site.</b> The proposal draws both candidates out of the proposing site's own slice (§3.1a),
 * which it gets by grouping this list on {@link #home}. A list of bare ids would need a residency
 * lookup per draw, and a list per site would be a list whose membership rule was a site rather than
 * a state.
 *
 * <p><b>It carries the {@link FigureBook.Life} for the same reason the life carries a race.</b> The
 * gate reads a race and a birth year off each party, the producer already had both in hand when it
 * walked the living, and re-deriving them in the stage would put a lookup per candidate per year
 * back into a pass that had already paid for it (§A7). It is a value and not a handle — three
 * fields, all ids and an int — and the list is rebuilt every year, so nothing here outlives the pass
 * that built it (§S2.1).
 */
public record Suitor(SiteId home, FigureBook.Life life) {
	public Suitor {
		Objects.requireNonNull(home, "home");
		Objects.requireNonNull(life, "life");
	}

	@Override
	public String toString() {
		return life.figure().display() + " of " + home.display();
	}
}
