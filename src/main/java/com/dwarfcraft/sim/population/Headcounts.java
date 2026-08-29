package com.dwarfcraft.sim.population;

import com.dwarfcraft.sim.id.SiteId;

/**
 * How many anonymous people a place still holds — the layer a name is drawn out of (§59.5, D4).
 *
 * <p>The third read surface over the statistical layer, and it answers the half the other two do
 * not: {@link Settlements} answers what a settlement was <em>founded</em> to hold and
 * {@link CivPopulations} answers what a civilization owns in total, while a promotion needs to know
 * whether there is anybody left at one place <em>now</em>. The three are the same pool seen from
 * three passes, and each is separate for the reason the first one is: the pool is world-resident and
 * a region catching up on a worker holds no part of it (§S4.5).
 *
 * <p><b>Not a second method on {@link Settlements}, and the reason is which tier can answer.</b> A
 * region buffer knows what its own drafts were founded to hold, so it can answer a base; it has no
 * record of who has been drawn out of them since, because a withdrawal is a mint and mints are the
 * world's (§S3.4). Widening that interface would demand an answer from a tier that does not have
 * one, and the answer it would have to give — zero — is indistinguishable from a settlement drained
 * to nobody, which is the one case a promotion must refuse to run on.
 *
 * <p>An unknown site answers zero, which is also the headcount of a site nobody established and of
 * one whose every resident has been named. All three mean the same thing to the one caller there
 * is: nobody here can be promoted (§59.6). That is an ordinary outcome and not a failure, the same
 * ruling {@link com.dwarfcraft.sim.quota.ActorMint} makes about an exhausted region.
 */
@FunctionalInterface
public interface Headcounts {
	/** How many anonymous people live at {@code site} now. Zero for a place this scope cannot see. */
	int at(SiteId site);

	/** A scope that holds no pools. What a tier with no statistical layer answers, rather than null. */
	static Headcounts none() {
		return site -> 0;
	}
}
