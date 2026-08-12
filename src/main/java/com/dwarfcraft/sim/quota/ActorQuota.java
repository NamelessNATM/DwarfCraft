package com.dwarfcraft.sim.quota;

import com.dwarfcraft.sim.actor.ActorCategory;

import java.util.Objects;

/**
 * A floor on how many actors of one category a region has (§A6).
 *
 * <p><b>A floor, not a target and not a cap.</b> Nothing here reduces anything: a region with twice
 * its floor of beasts is a region with a lot of beasts, and that is history rather than a problem
 * to correct. DF counts actors and tops them up when short, which is a different concern from how
 * many villagers exist — the population is bounded by job sites (§S3.6) and is not managed here.
 *
 * <p><b>{@code ramps} is §A6.2, carried unchanged.</b> DF clamps the hero quota by
 * {@code min(cur_year, 300)} while predators sit at full quota from year one. A young world is
 * dangerous and has nobody to handle it; heroes accumulate as history lengthens. It is one clamp
 * and it makes a world earn its legends, which is worth more than the line of code costs.
 *
 * @param category which actors this floor counts
 * @param floor how many of them a region should have once the world is old enough
 * @param ramps whether the floor grows with the world's age, or applies in full from year one
 */
public record ActorQuota(ActorCategory category, int floor, boolean ramps) {
	/** How long a world takes to deserve its full complement of heroes (§A6.2). */
	public static final int HERO_RAMP = 300;

	public ActorQuota {
		Objects.requireNonNull(category, "category");

		if (floor < 0) {
			throw new IllegalArgumentException("a floor cannot be negative, got " + floor
					+ " for " + category);
		}
	}

	/** A floor that applies from year one — what a predator quota is (§A6.2). */
	public static ActorQuota fixed(ActorCategory category, int floor) {
		return new ActorQuota(category, floor, false);
	}

	/** A floor that grows with the world's age over {@link #HERO_RAMP} years. */
	public static ActorQuota ramped(ActorCategory category, int floor) {
		return new ActorQuota(category, floor, true);
	}

	/**
	 * The floor in {@code year}. Full for a fixed quota; scaled by {@code min(year, HERO_RAMP)} for
	 * a ramped one, so a world in its first decade has almost no heroes and one three centuries old
	 * has all of them.
	 *
	 * <p>The year is the pass's (§A2), so a region catching up at year 40 is held to a year-40
	 * floor. Filling a year-40 region to a year-300 quota would hand the deep past a cast that only
	 * a long history should have earned.
	 */
	public int floorIn(int year) {
		if (!ramps) {
			return floor;
		}

		if (year <= 0) {
			return 0;
		}

		return floor * Math.min(year, HERO_RAMP) / HERO_RAMP;
	}
}
