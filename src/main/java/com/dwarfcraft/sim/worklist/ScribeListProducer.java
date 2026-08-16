package com.dwarfcraft.sim.worklist;

import com.dwarfcraft.sim.figure.FigureBook;
import com.dwarfcraft.sim.id.FigureId;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Fills the {@code scribe} list: everyone alive (§2.4, §A3).
 *
 * <p><b>There is no per-author cap and this producer does not count anybody's works.</b> The
 * constant this file used to hold was adopted as DF's own bound and was a misreading of it: DF
 * counts the artifacts a figure is <em>carrying</em>, of any kind, so three inherited trinkets block
 * composition as hard as three books and a scholar who shelves what they write is never blocked at
 * all. It bounded a quantity that has nothing to do with authorship, which is worse than bounding
 * nothing, because it reads as a solved problem.
 *
 * <p><b>Production is bounded at the eligibility gate instead, which is where DF bounds it</b> — a
 * scholarly profession, a periodic roll, and a domain-matched knowledge requirement, so a
 * philosopher who knows no philosophy is refused. That gate is blocked on the races-and-professions
 * rework (§2.9). Until it lands the only eligibility test in the path is the composer's own refusal
 * of an author with no knowledge record, this list admits everyone alive, and generation
 * over-produces by roughly an order of magnitude. <b>That is the known defect, and re-introducing a
 * cap here does not fix it</b> — it only hides it behind a number that models nothing.
 *
 * <p><b>The dead are excluded, not filtered.</b> They are absent from {@link FigureBook#living()} to
 * begin with, so a pass that buries someone in year 40 stops offering them a pen in year 41 for the
 * ordinary reason and not because anything checked.
 */
public enum ScribeListProducer implements WorkListProducer<FigureId> {
	INSTANCE;

	@Override
	public WorkListKey<FigureId> produces() {
		return WorkListKeys.SCRIBE;
	}

	@Override
	public Collection<FigureId> produce(WorkListScope scope, int year) {
		FigureBook book = scope.book();
		List<FigureId> scribes = new ArrayList<>();

		for (FigureBook.Life life : book.living()) {
			scribes.add(life.figure());
		}

		return List.copyOf(scribes);
	}
}
