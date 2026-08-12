package com.dwarfcraft.sim.quota;

import com.dwarfcraft.sim.actor.ActorCategories;

import java.util.List;

/**
 * The shipped actor floors (§A6).
 *
 * <p><b>Per region, and no global cap (§A6.1). DIVERGENCE.</b> DF caps total actors at
 * {@code min(300, area/100 + 5)} because its world is one finite map whose simulation cost is paid
 * all at once. Ours is effectively infinite and simulated a region at a time, and eviction already
 * bounds what is resident — so the cap has no job to do here, and a global one would mean a region
 * three thousand blocks away quietly deciding that this one gets no monsters.
 *
 * <p>Plotters have no floor. A plotter is someone a specific thing happened to (§A3), and a world
 * that manufactured conspirators to meet a number would be inventing the plots to go with them.
 *
 * <p>The two numbers are tuning and are marked open (§A10.1): they want a running pass and a look
 * at what three centuries actually produce, not an argument in advance. Nothing about the mechanism
 * depends on their values.
 */
public final class Quotas {
	/** Predators. At full floor from year one — a young world is dangerous (§A6.2). */
	public static final ActorQuota BEASTS = ActorQuota.fixed(ActorCategories.BEAST, 3);

	/** Hero-capable figures. Ramped, so a world earns its legends (§A6.2). */
	public static final ActorQuota HEROES = ActorQuota.ramped(ActorCategories.CIV_ACTOR, 5);

	private Quotas() {
	}

	/** The shipped floors, in the order the top-up fills them. */
	public static List<ActorQuota> standard() {
		return List.of(BEASTS, HEROES);
	}
}
