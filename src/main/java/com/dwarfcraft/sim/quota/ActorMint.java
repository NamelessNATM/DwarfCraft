package com.dwarfcraft.sim.quota;

import com.dwarfcraft.sim.actor.ActorCategory;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SiteId;

import net.minecraft.util.RandomSource;

import java.util.Optional;

/**
 * How a scope recruits one actor (§A6.3). The seam between the quota stage and whatever can
 * actually produce a person in the scope being stepped.
 *
 * <p>Two implementations are meant, and they differ in what "produce" means at that tier. At global
 * scope it is {@link LedgerActorMint}: through the second door, into the ledger, debiting the site.
 * In a region catch-up it is the worker's scratch buffer — the person is a draft until the commit
 * stage installs them (§S7.4), and most drafts never are. The stage cannot tell which it has, which
 * is the same rule every other stage follows (§A1).
 *
 * <p>Returning an absence is an ordinary outcome, not a failure: a site with nobody left in its
 * statistical pool cannot supply an actor, and a region whose sites are all exhausted produces
 * none. The floor is a floor on what the world tries for, not a promise it can always be met.
 */
public interface ActorMint {
	/**
	 * Recruits one actor of {@code category} at {@code site}, in {@code year}.
	 *
	 * <p>The implementation owns everything about who they turn out to be — their id, name, race and
	 * profession — because those come from the tier doing the minting. It must also record their
	 * actor standing (§A3), or the actor it just made will not be on next year's list and the floor
	 * will be short again every year forever.
	 *
	 * @return who was recruited, or empty if this site could not supply anybody
	 */
	Optional<FigureId> recruit(ActorCategory category, SiteId site, int year, RandomSource random);

	/**
	 * A scope that cannot recruit: a pass with no sites to draw from, or one wired without a
	 * recruiter. Answers "nobody was available", which is what an exhausted region also answers, so
	 * the stage has one case to handle rather than two.
	 */
	static ActorMint none() {
		return (category, site, year, random) -> Optional.empty();
	}
}
