package com.dwarfcraft.sim.region;

import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.population.PopulationPoolData.Headcount;

import java.util.List;
import java.util.Objects;

/**
 * A place a region's generation pass says exists, and how many statistical people live there
 * (§S3.1), before the commit stage has installed any of it.
 *
 * <p>Nothing is established by building one of these. Like {@link com.dwarfcraft.sim.figure.FigureDraft},
 * a draft is free, promises nothing, and costs nothing until the serial commit stage installs it —
 * which is what lets a worker produce them with no lock.
 */
public record SiteDraft(SiteId id, int capacity, List<Headcount> population) {
	public SiteDraft {
		Objects.requireNonNull(id, "id");
		population = List.copyOf(population);

		if (capacity < 0) {
			throw new IllegalArgumentException("site " + id.display() + " has capacity " + capacity);
		}
	}

	/** Everyone this draft says lives here, all races. */
	public int occupancy() {
		int total = 0;

		for (Headcount headcount : population) {
			total += headcount.count();
		}

		return total;
	}
}
