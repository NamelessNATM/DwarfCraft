package com.dwarfcraft.sim.vacancy;

import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.SiteId;

import net.minecraft.resources.Identifier;

import java.util.Objects;

/**
 * One office of one civilization that nobody holds, and the settlement its people come from
 * (§59.6).
 *
 * <p><b>This is not the seat, and the reason it is not has changed.</b> ~~A vacancy is not a stored
 * record and this is not one either: an office with no incumbent is the absence of an
 * {@link com.dwarfcraft.sim.history.Incumbency}, and storing one row per empty seat per civilization
 * would put a permanently resident structure in the world to say nothing.~~ Falsified by
 * succession.md §2.1 — the empty seat <em>is</em> stored, as a {@link com.dwarfcraft.sim.office.Seat}
 * carrying who held it last, because the two states that model collapsed (an office never
 * materialised, and a seat somebody left) are distinct and drive different arms of the fill.
 *
 * <p>What this remains is the <em>question</em>, which is a different thing from the seat and lives
 * for the length of one call: which seat, in which year, asked of which place. The seat says a
 * holder is missing; this is a caller asking for one.
 *
 * <p><b>The site is the half DF's pass does not carry and ours has to.</b> DF reaches the anonymous
 * population through the entity's own site list; ours resolves which settlement a polity's seat is
 * filled out of before it asks, because the pool is keyed by site (§59.5) and a promotion is a
 * withdrawal from exactly one of them. Which site that is — a capital, a founding site, the place
 * the office is exercised — is the caller's to decide and is not a property of the vacancy.
 *
 * @param position the office, as the id the civilization's roster declared it under. Unresolved for
 *        the reason {@link com.dwarfcraft.sim.history.Incumbency}'s is: the roster is the only thing
 *        that names offices and there is no position table to check it against
 * @param year the year being run (§A2), never a world clock — a region catching up fills a seat that
 *        fell vacant in year 40 with somebody who was alive in year 40
 */
public record Vacancy(CivId civ, Identifier position, SiteId site, int year) {
	public Vacancy {
		Objects.requireNonNull(civ, "civ");
		Objects.requireNonNull(position, "position");
		Objects.requireNonNull(site, "site");
	}
}
