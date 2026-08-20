package com.dwarfcraft.sim.region;

import com.dwarfcraft.sim.id.SiteId;

import net.minecraft.resources.Identifier;

import java.util.Objects;

/**
 * A place a region's generation pass says exists, who lives there and how many of them (§S3.1),
 * before the commit stage has installed any of it.
 *
 * <p><b>A scalar with a race tag, not a list of them (§59.5).</b> A site is founded holding one
 * people at one headcount; the list this used to carry was the shape that let a settlement be
 * founded as a population <em>per race</em>, which DF's allocation census rules out and which no
 * pass ever produced. The number is also the base the site is bounded by, because a site is born
 * full — see {@link com.dwarfcraft.sim.population.PopulationPoolData#establish}.
 *
 * <p>Nothing is established by building one of these. Like {@link com.dwarfcraft.sim.figure.FigureDraft},
 * a draft is free, promises nothing, and costs nothing until the serial commit stage installs it —
 * which is what lets a worker produce them with no lock.
 */
public record SiteDraft(SiteId id, Identifier race, int population) {
	public SiteDraft {
		Objects.requireNonNull(id, "id");
		Objects.requireNonNull(race, "race");

		if (population < 0) {
			throw new IllegalArgumentException("site " + id.display() + " holds " + population
					+ " people");
		}
	}
}
