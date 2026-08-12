package com.dwarfcraft.sim.stage;

import com.dwarfcraft.sim.figure.Deeds;
import com.dwarfcraft.sim.figure.FigureBook;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.work.Library;
import com.dwarfcraft.sim.work.Volumes;
import com.dwarfcraft.sim.work.WrittenContent;
import com.dwarfcraft.sim.worklist.WorkList;
import com.dwarfcraft.sim.worklist.WorkListKey;
import com.dwarfcraft.sim.worklist.WorkListKeys;

import net.minecraft.util.RandomSource;

import java.util.List;
import java.util.Optional;

/**
 * A year in which some people wrote something (§2.4, §A4 stage 6b).
 *
 * <p><b>Content and physical object are settled together, here, during simulation</b> — never at
 * site load. The composition decides how long the work runs, and the length is what decides how many
 * volumes carry it (§2.1), so the two halves of §S9.1 come out of one act rather than out of an act
 * and a later guess. What this stage does not do is build items: a region worker has no
 * {@link com.dwarfcraft.sim.work.ContentLedger}, no figure ledger and no title renderer to project
 * one through (§S4.5), and it does not need them — §2.4 places composed originals now and positions
 * them at realisation, and {@link Volumes#bind} settles the binding from ids alone.
 *
 * <p><b>The per-author cap is not applied in this stage.</b> It is the {@code scribe} list's
 * membership rule, so an author at their third work is simply not on the list this stage steps
 * (§2.4). That is deliberate and is the difference between bounding production and filtering
 * results: content records have no prune path, so a fourth work must never be composed rather than
 * be composed and then dropped. There is no cap check below, and there must not be one — a second
 * place that knew the number is a second place that could disagree with it.
 *
 * <p><b>Where a work is composed is drawn, not reasoned about.</b> §A6.3 already settled this shape
 * for the quota's actors: place, and let the simulation explain it afterwards. Modelling which site
 * a given scribe would have been sitting in costs more than it buys, and the composition site is a
 * provenance fact that ruins and libraries read for placement (§2.3), not a claim about anyone's
 * daily movements.
 */
public final class CompositionStage implements Stage {
	public static final String NAME = "composition";

	/** One year in this many, a scribe under the cap composes something. */
	public static final int COMPOSE_ODDS = 40;

	private final int composeOdds;

	public CompositionStage() {
		this(COMPOSE_ODDS);
	}

	/** The same stage at a different rate. Tuning, and what the tests vary (§A10). */
	public CompositionStage(int composeOdds) {
		if (composeOdds < 1) {
			throw new IllegalArgumentException("odds are one-in-n and n must be at least 1, got "
					+ composeOdds);
		}

		this.composeOdds = composeOdds;
	}

	/** The lists this stage steps, which is what makes them get built (§A3). */
	public static List<WorkListKey<?>> consumes() {
		return List.of(WorkListKeys.SCRIBE, WorkListKeys.SITE);
	}

	@Override
	public String name() {
		return NAME;
	}

	@Override
	public StagePhase phase() {
		return StagePhase.STEP;
	}

	@Override
	public void run(StageContext context) {
		WorkList<FigureId> scribes = context.lists().get(WorkListKeys.SCRIBE);
		WorkList<SiteId> sites = context.lists().get(WorkListKeys.SITE);

		if (scribes.isEmpty() || sites.isEmpty()) {
			// Nowhere to write, or nobody left under the cap. Both are ordinary states of a region
			// rather than failures: a founded world eventually has a generation that has said what
			// it had to say.
			return;
		}

		Library library = context.scope().library();
		FigureBook book = context.scope().book();
		RandomSource random = context.random();
		int year = context.year();

		for (FigureId scribe : scribes.members()) {
			if (random.nextInt(composeOdds) != 0) {
				continue;
			}

			SiteId site = sites.members().get(random.nextInt(sites.size()));

			// What the judgement rolls against (§2.6). Read here rather than inside the library
			// because it is the same tally the scribe list was built from, and a library that went
			// looking for it would need a figure book it has no other reason to hold.
			int practice = book.deeds(scribe).count(Deeds.COMPOSED_WORK);

			Optional<WrittenContent> composed = library.compose(scribe, practice, site, year, random);

			if (composed.isEmpty()) {
				// The scope ran out of ids for works. Not an error — a region's ordinal space is
				// finite and exhausting it is a bounded world doing what it was bounded to do.
				continue;
			}

			// The deed and the work are recorded together. The tally is what caps this author next
			// year and what their next work rolls against, so a composition that did not leave one
			// would be a work its own author has no record of having written.
			book.recordDeed(scribe, Deeds.COMPOSED_WORK);
		}
	}
}
