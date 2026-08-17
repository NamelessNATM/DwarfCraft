package com.dwarfcraft.sim.sizing;

import com.mojang.serialization.Codec;

import net.minecraft.util.StringRepresentable;

/**
 * How full the civilized world feels (§S7.1b, §S7.1c). The other knob the sizing menu offers.
 *
 * <p><b>One dial, two effects, and they are the same effect.</b> Density decides how far
 * civilization reaches towards the frontier <em>and</em> how many sites stand in a civilized
 * region. Sites bound job sites and job sites bound figures (§S3.6), so this is also the dial that
 * sets figure count — which makes it the dial that sets founding cost and save size, while
 * {@link WorldSize} only sets how far apart it all is.
 *
 * <p><b>{@link #NORMAL} is anchored on vanilla and is exactly today's behaviour.</b> Villages
 * generate on a 34-chunk spacing and a region is 32 chunks a side, so a shade under one settlement
 * per region is what Minecraft itself produces; {@link #sitesPerCivilizedRegion()} rounds that to
 * one. Its {@link #frontierReach()} of 1.0 reproduces the thinning curve the Skeleton generator
 * already used, so a Normal world is the world this mod generated before the dial existed.
 *
 * <p><b>Crowded fills the frontier rather than the heart.</b> The reach multiplier applies to a
 * curve that is already 1.0 at the centre and clamps there, so raising it pushes civilization
 * further out instead of stacking it on top of spawn. That is the legible reading of "crowded": you
 * walk further before you leave history, not that the first village is bigger.
 */
public enum CivDensity implements StringRepresentable {
	SPARSE("sparse", 0.6, 0.5),
	NORMAL("normal", 1.0, 1.0),
	CROWDED("crowded", 1.5, 2.0);

	public static final Codec<CivDensity> CODEC = StringRepresentable.fromEnum(CivDensity::values);

	/** The dial's default, and the density every worked example in the design notes assumes. */
	public static final CivDensity DEFAULT = NORMAL;

	private final String name;

	private final double frontierReach;

	private final double sitesPerCivilizedRegion;

	CivDensity(String name, double frontierReach, double sitesPerCivilizedRegion) {
		this.name = name;
		this.frontierReach = frontierReach;
		this.sitesPerCivilizedRegion = sitesPerCivilizedRegion;
	}

	/** The ordinal as the game rule stores it. See {@link WorldSize#ruleValue()} for why. */
	public int ruleValue() {
		return ordinal();
	}

	/** The density a game rule value names, clamped rather than refused. */
	public static CivDensity fromRuleValue(int value) {
		CivDensity[] ladder = values();
		return ladder[Math.clamp(value, 0, ladder.length - 1)];
	}

	/**
	 * How far towards the frontier civilization holds together, as a multiplier on the thinning
	 * curve. Feeds {@link #civilizedChance}; not read anywhere else.
	 */
	public double frontierReach() {
		return frontierReach;
	}

	/**
	 * Settlements in a civilized region, expected. The number the estimate multiplies by, and the
	 * number {@link com.dwarfcraft.sim.region.RegionSites} draws against.
	 *
	 * <p><b>It survived T3.1's re-examination, and here is the argument.</b> T2.1 deleted a
	 * civs-per-region ratio because a civilization is not a thing that sits in a region and nothing
	 * consumed the number; the question was then whether this is the same ratio wearing a different
	 * name, since DF's site count is emergent from its civilization count and the years it runs
	 * rather than shaped by a density.
	 *
	 * <p>It is not, on two counts. A settlement <em>is</em> a thing that sits in a region, so a
	 * density over regions is the right unit for it — and unlike the deleted ratio this one has a
	 * consumer that honours it, which is why the sizing menu can promise a settlement count and be
	 * held to it (§S7.1b). T3.1 gives a civilization a seat rather than a settlement: sites still do
	 * not descend from civilizations, because the per-civilization site-founding pass that would make
	 * them do so is site realisation's and is not built.
	 *
	 * <p><b>What is owed, and to whom.</b> The day that pass lands, a civilized region's settlements
	 * come from two sources and this number describes only one of them. That is the moment to ask
	 * this question again — not before.
	 */
	public double sitesPerCivilizedRegion() {
		return sitesPerCivilizedRegion;
	}

	/**
	 * The chance a region {@code distance} rings out from the origin is civilized, in a world of
	 * {@code radiusRegions}.
	 *
	 * <p>Shared by the generator, which draws against it, and by the estimate, which sums it. That
	 * sharing is the point: a menu that predicted site counts from its own copy of this curve would
	 * drift away from the world it was predicting the first time either was tuned.
	 */
	public double civilizedChance(int distance, int radiusRegions) {
		if (distance <= 0) {
			// World spawn sits inside history, at every density. A player dropped into an empty
			// quarter of the map with nothing to find is a broken world, not a sparse one.
			return 1.0;
		}

		double thinning = 1.0 - (double) (distance - 1) / radiusRegions;
		return Math.clamp(frontierReach * thinning, 0.0, 1.0);
	}

	@Override
	public String getSerializedName() {
		return name;
	}
}
