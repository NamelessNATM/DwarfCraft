package com.dwarfcraft.sim.worklist;

import com.dwarfcraft.sim.figure.Deeds;
import com.dwarfcraft.sim.figure.FigureBook;
import com.dwarfcraft.sim.id.FigureId;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Fills the {@code scribe} list: everyone alive who has not already written their three (§2.4, §A3).
 *
 * <p><b>This producer is where the per-author cap is enforced.</b> §2.4 makes the cap the only
 * control on how many works a world produces, because content records have no prune path — so the
 * question is not whether a fourth work survives, it is whether a fourth work is ever composed.
 * Answering it here means the composition step never sees an author it must refuse: there is no
 * branch in the stage that could be forgotten, no collected result to discard, and no year in which
 * a capped author is asked and declined.
 *
 * <p>That it works at all is §A3's design rather than a trick. Lists are rebuilt every year and
 * membership is derived at rebuild time, so "under the cap" is exactly as legitimate a membership
 * rule as "is a plotter" — and an author leaves this list the year they finish their third work,
 * without anything removing them from anywhere.
 *
 * <p><b>The dead are excluded, not filtered.</b> They are absent from {@link FigureBook#living()} to
 * begin with, so a pass that buries someone in year 40 stops offering them a pen in year 41 for the
 * ordinary reason and not because anything checked.
 */
public enum ScribeListProducer implements WorkListProducer<FigureId> {
	INSTANCE;

	/**
	 * How many works one author may ever compose (§2.4). Three, from DF.
	 *
	 * <p>Book count is bounded by figure count, which is bounded by site count, which sizing already
	 * caps (§1.2) — so this number is what keeps a three-century founding's literature finite, and
	 * it is the whole of what keeps it finite. The unbounded content-table problem does not arise
	 * because the civilized world has edges.
	 */
	public static final int MAX_WORKS_PER_AUTHOR = 3;

	@Override
	public WorkListKey<FigureId> produces() {
		return WorkListKeys.SCRIBE;
	}

	@Override
	public Collection<FigureId> produce(WorkListScope scope, int year) {
		FigureBook book = scope.book();
		List<FigureId> scribes = new ArrayList<>();

		for (FigureBook.Life life : book.living()) {
			if (book.deeds(life.figure()).count(Deeds.COMPOSED_WORK) < MAX_WORKS_PER_AUTHOR) {
				scribes.add(life.figure());
			}
		}

		return List.copyOf(scribes);
	}
}
