package com.dwarfcraft.sim.birth;

import com.dwarfcraft.sim.id.FigureId;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * {@link Pregnancies} held in memory: what a region's pass conceives into, and what the commit stage
 * reads out of on its way to {@link PregnancyQueueData}.
 *
 * <p>Keyed by mother, so conceiving twice for one woman keeps the first record — a region
 * regenerated from its seed produces the identical queue rather than a doubled one, which is the
 * property {@link ConceptionBook} has and for the same reason (§S4.5).
 *
 * <p>Scratch, and sized like it: a region's pass holds at most a year of its sites' quotas.
 */
public final class PregnancyBook implements Pregnancies {
	private final Map<FigureId, Pregnancy> expecting = new LinkedHashMap<>();

	public PregnancyBook() {
	}

	@Override
	public void conceive(Pregnancy pregnancy) {
		Objects.requireNonNull(pregnancy, "pregnancy");
		expecting.putIfAbsent(pregnancy.mother(), pregnancy);
	}

	@Override
	public List<Pregnancy> all() {
		return List.copyOf(expecting.values());
	}

	@Override
	public boolean drop(FigureId mother) {
		Objects.requireNonNull(mother, "mother");
		return expecting.remove(mother) != null;
	}

	public int size() {
		return expecting.size();
	}

	@Override
	public String toString() {
		return "PregnancyBook[" + expecting.size() + " expecting]";
	}
}
