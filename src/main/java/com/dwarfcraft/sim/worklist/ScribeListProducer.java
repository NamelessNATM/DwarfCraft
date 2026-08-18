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
 * <p><b>Rulers are authors, and that is decided here rather than left to an early return
 * elsewhere (T4.1e).</b> The world tier holds people now — every civilization's founding ruler — so
 * this list names kings, and the day a world scope has a site and a library to write in they will
 * write. That is the intended answer and not an accident being tolerated: §2.4 bounds authorship by
 * a scholarly profession and a domain-matched knowledge test, never by office, and DF's own kings
 * write books. A "not a ruler" check here would be a hardcoded exception standing in for the gate
 * §2.9 owes, and it would be wrong in the other direction the moment a region's own people hold
 * office — it would strike a resident scholar off this list for having been crowned.
 *
 * <p><b>What is worth knowing about the world tier is a fact about its membership, not about this
 * rule.</b> At that tier the only living people are rulers, so if world scope ever composes, one
 * hundred percent of what it produces is royal — a literature written entirely by kings, which
 * looks like a decision somebody made and would be no such thing. The fix when that day comes is
 * §2.9's eligibility gate, which refuses most kings for the same reason it refuses most farmers.
 * {@code RulersWriteBooksTest} pins both halves: the list names them, and nothing but the absent
 * sources keeps them from writing.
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
