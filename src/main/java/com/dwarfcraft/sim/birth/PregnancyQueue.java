package com.dwarfcraft.sim.birth;

import com.dwarfcraft.sim.id.FigureId;

import java.util.List;
import java.util.Objects;

/**
 * The world's pregnancy queue (§4.3): the global tier of {@link Pregnancies}, and what a region's
 * {@link PregnancyBook} becomes when the commit stage installs it.
 *
 * <p><b>It resolves no figures, for the reason the conception queue does not (§S2.3).</b> A row
 * names two ids and a genome, and nothing here asks whether either of them is recorded, alive,
 * married or in a loaded region. The birth drain asks what is left to ask, from the scope it runs
 * in, in the year it runs — and asks it about the mother, because the father's half of the answer
 * was snapshotted a year ago and does not need him.
 *
 * <p>Cheap to build: it wraps the already-loaded records. Callers make one per use rather than
 * holding it across ticks. Server thread only.
 */
public final class PregnancyQueue implements Pregnancies {
	private final PregnancyQueueData data;

	public PregnancyQueue(PregnancyQueueData data) {
		this.data = Objects.requireNonNull(data, "data");
	}

	/** Records a conception drawn by the live clock. Idempotent per mother, like every other write. */
	@Override
	public void conceive(Pregnancy pregnancy) {
		install(pregnancy);
	}

	/**
	 * Installs a pregnancy produced by a generation pass, and answers whether it was new.
	 *
	 * <p>Keyed rather than appended, so a region generated twice recognises what the first pass
	 * conceived rather than queueing it again (§S4.5). The boolean is for the commit report: a
	 * re-commit and a century that conceived twice as many children should not read the same.
	 */
	public boolean install(Pregnancy pregnancy) {
		Objects.requireNonNull(pregnancy, "pregnancy");

		if (data.contains(pregnancy.mother())) {
			return false;
		}

		data.put(pregnancy);
		return true;
	}

	/** Every pregnancy waiting, whatever year it is owed in. */
	@Override
	public List<Pregnancy> all() {
		return data.entries();
	}

	/** Forgets a pregnancy the drain has spent (§4.3). */
	@Override
	public boolean drop(FigureId mother) {
		Objects.requireNonNull(mother, "mother");
		return data.remove(mother);
	}

	/** How many pregnancies the world is holding. */
	public int size() {
		return data.size();
	}
}
