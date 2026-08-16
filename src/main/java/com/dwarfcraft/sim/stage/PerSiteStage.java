package com.dwarfcraft.sim.stage;

import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.work.Library;
import com.dwarfcraft.sim.worklist.WorkList;
import com.dwarfcraft.sim.worklist.WorkListKey;
import com.dwarfcraft.sim.worklist.WorkListKeys;

import net.minecraft.util.RandomSource;

import java.util.List;

/**
 * A year of each site's scribes copying something the site is short of (§A4 stage 6, §S9.3).
 *
 * <p><b>This is where fame comes from.</b> §S9.3 reads rarity and renown off the copy count, so a
 * work becomes famous here or not at all — by scribes wanting it again next year, and the year
 * after. Nothing else sets the number, and there is no path that could: the stage's whole vocabulary
 * is "copy one".
 *
 * <p><b>And how far it travelled is the same number.</b> Each place wants two copies of what it
 * knows (§2.4), so a work that stayed in one town stops at two and a work that reached five towns
 * reaches ten — the count that makes it famous is the count of places that wanted it, without
 * anything here modelling reputation, demand or a courier.
 *
 * <p><b>Copying only.</b> Composing used to happen here too, and moving it out is what makes §2.4's
 * bound on production enforceable: whoever is eligible to write has to be settled before the work
 * exists, and a per-site step has a site rather than an author. {@link CompositionStage} is now the one door a work is
 * composed through, which is the same reasoning §S3.2 applies to minting — a second door is a second
 * place the only control on production could be forgotten.
 *
 * <p><b>How many attempts a place gets is a function of what it already holds</b>, capped
 * ({@link Library#copyBudget}). The stage asks; the number and its reasoning are the library's, for
 * the same reason the desired count is. This used to be one attempt per site per year, and the flat
 * spread that produced was the defect: no place could pull ahead, so no world ever grew a great
 * library.
 *
 * <p><b>The cap is what keeps catch-up affordable.</b> A year now costs O(sites × budget) with the
 * budget bounded at {@link Library#COPY_BUDGET_CAP}, so the three-hundredth year of a catch-up costs
 * at most twenty times the first rather than scaling with a library that has been growing for three
 * centuries — which is the shape that would make catch-up unaffordable.
 */
public final class PerSiteStage implements Stage {
	public static final String NAME = "per_site";

	/** One year in this many, a site's scribes copy something. */
	public static final int COPY_ODDS = 6;

	private final int copyOdds;

	public PerSiteStage() {
		this(COPY_ODDS);
	}

	/** The same stage at a different rate. Tuning, and what the tests vary (§A10). */
	public PerSiteStage(int copyOdds) {
		if (copyOdds < 1) {
			throw new IllegalArgumentException("odds are one-in-n and n must be at least 1, got "
					+ copyOdds);
		}

		this.copyOdds = copyOdds;
	}

	/** The list this stage steps, which is what makes it get built (§A3). */
	public static List<WorkListKey<?>> consumes() {
		return List.of(WorkListKeys.SITE);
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
		WorkList<SiteId> sites = context.lists().get(WorkListKeys.SITE);

		if (sites.isEmpty()) {
			return;
		}

		Library library = context.scope().library();
		RandomSource random = context.random();
		int year = context.year();

		for (SiteId site : sites.members()) {
			if (random.nextInt(copyOdds) != 0) {
				continue;
			}

			// Read once, before the attempts: the budget is what the place held when the year began,
			// so a copy landing here cannot buy another attempt in the same pass. The feedback that
			// grows a great library is between years and not inside one.
			int budget = library.copyBudget(site);

			for (int attempt = 0; attempt < budget; attempt++) {
				// Which work gets copied is the library's, not this stage's: it is a draw over what
				// the region has written, and nothing here or there weighs it against a desired count
				// (§2.4, D8b) — that diff is the live clock's census, and running it on this clock is
				// what used to stop every place once it held everything nearby. An attempt is empty
				// only in a scope that has written nothing at all.
				library.wanted(site, random).ifPresent(work -> library.copy(work, site, year));
			}
		}
	}
}
