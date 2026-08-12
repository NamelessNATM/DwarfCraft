package com.dwarfcraft.sim.stage;

import com.dwarfcraft.sim.actor.ActorCategories;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.quota.ActorMint;
import com.dwarfcraft.sim.quota.ActorQuota;
import com.dwarfcraft.sim.quota.Quotas;
import com.dwarfcraft.sim.worklist.WorkList;
import com.dwarfcraft.sim.worklist.WorkListKey;
import com.dwarfcraft.sim.worklist.WorkListKeys;

import net.minecraft.util.RandomSource;

import java.util.List;
import java.util.Objects;

/**
 * Brings the cast up to its floors before it acts (§A4 stage 4, §A6).
 *
 * <p><b>A floor on actors, not management of the population.</b> Figure count is bounded by job
 * sites (§S3.6), and that bound guarantees people without guaranteeing anything interesting: a
 * sparse region can catch up three hundred years and produce a record of nobody doing anything.
 * This stage is what stops that, and it never removes anybody — a region above its floor is left
 * exactly as it is.
 *
 * <p><b>It counts the work-lists, not the ledger (§A3).</b> The build phase has already produced
 * the actor lists for this year and this scope, so the census is a size read. That is also what
 * makes the stage correct across scopes without knowing which it is in: the shortfall is measured
 * against what this scope can see.
 *
 * <p><b>Placement is random and that is the design (§A6.3).</b> The site comes off the site list,
 * which the shuffle stage has already put in an unbiased order — so "a random site" costs a draw
 * against a list that is already fair, rather than a model of where a hero would plausibly arise.
 * DF places the actor and lets subsequent simulation explain them, which produces better history
 * than justifying one in advance.
 *
 * <p>Runs in MAINTAIN, between the build phase that counts and the step phase that acts, so an
 * actor minted this year is available to the year that minted them.
 */
public final class QuotaTopUpStage implements Stage {
	public static final String NAME = "quota_top_up";

	/** Which list each shipped category is counted on. A category with no list cannot be counted. */
	private static final List<CountedQuota> COUNTED = List.of(
			new CountedQuota(Quotas.BEASTS, WorkListKeys.BEAST),
			new CountedQuota(Quotas.HEROES, WorkListKeys.CIV_ACTOR));

	private final List<CountedQuota> quotas;

	public QuotaTopUpStage() {
		this(COUNTED);
	}

	private QuotaTopUpStage(List<CountedQuota> quotas) {
		this.quotas = List.copyOf(quotas);
	}

	/** The same stage over different floors. For tuning runs and for tests (§A10.1). */
	public static QuotaTopUpStage over(ActorQuota beasts, ActorQuota heroes) {
		return new QuotaTopUpStage(List.of(
				new CountedQuota(beasts, WorkListKeys.BEAST),
				new CountedQuota(heroes, WorkListKeys.CIV_ACTOR)));
	}

	@Override
	public String name() {
		return NAME;
	}

	@Override
	public StagePhase phase() {
		return StagePhase.MAINTAIN;
	}

	/** The lists this stage counts, which is what makes them get built (§A3). */
	public static List<WorkListKey<?>> counts() {
		return List.of(WorkListKeys.BEAST, WorkListKeys.CIV_ACTOR);
	}

	@Override
	public void run(StageContext context) {
		WorkList<SiteId> sites = context.lists().get(WorkListKeys.SITE);

		if (sites.isEmpty()) {
			// Nowhere to place anybody, and nobody to pay for them. A region with no sites has no
			// cast by construction — §A6's floor is on actors, and actors come out of places.
			return;
		}

		ActorMint mint = context.scope().actorMint();
		RandomSource random = context.random();
		int year = context.year();

		for (CountedQuota quota : quotas) {
			int held = context.lists().get(quota.list()).size();
			int floor = quota.quota().floorIn(year);

			for (int short_ = floor - held; short_ > 0; short_--) {
				SiteId site = sites.members().get(random.nextInt(sites.size()));

				if (mint.recruit(quota.quota().category(), site, year, random).isEmpty()) {
					// This site had nobody to spare. An unfilled floor is an ordinary outcome for an
					// exhausted region (§A6) — next year asks again, against next year's pools.
					continue;
				}
			}
		}
	}

	/**
	 * The category is checked against the list it is counted on, because counting beasts against the
	 * plotter list would top up forever and never be satisfied.
	 */
	private record CountedQuota(ActorQuota quota, WorkListKey<FigureId> list) {
		private CountedQuota {
			Objects.requireNonNull(quota, "quota");
			Objects.requireNonNull(list, "list");

			boolean matches = quota.category().equals(ActorCategories.BEAST)
					? list.equals(WorkListKeys.BEAST)
					: quota.category().equals(ActorCategories.CIV_ACTOR)
							&& list.equals(WorkListKeys.CIV_ACTOR);

			if (!matches) {
				throw new IllegalArgumentException("quota for " + quota.category() + " is counted on "
						+ list + ", which holds somebody else; the shortfall would never close");
			}
		}
	}
}
