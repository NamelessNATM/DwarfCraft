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
 * <p><b>Copying only.</b> Composing used to happen here too, and moving it out is what makes the
 * cap of §2.4 enforceable: a work's author has to be settled before the work exists, and a per-site
 * step has a site rather than an author. {@link CompositionStage} is now the one door a work is
 * composed through, which is the same reasoning §S3.2 applies to minting — a second door is a second
 * place the only control on production could be forgotten.
 *
 * <p><b>One decision per site per year</b>, copying exactly one work, so the stage costs O(sites)
 * with two draws each however large the library grows. A year that scaled with how many books a
 * site held would make the three-hundredth year of a catch-up cost hundreds of times the first,
 * which is the shape that makes catch-up unaffordable.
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

			// Which work gets copied is the library's, not this stage's: it is a draw over what the
			// region has written, refused when the place already has the two copies it wants of that
			// one (§2.4). A year whose draw landed on a work the site is not short of is a year
			// nobody copied anything — the stage does not re-roll, because a place that kept drawing
			// until it found something to want would copy every year forever.
			library.wanted(site, random).ifPresent(work -> library.copy(work, site, year));
		}
	}
}
