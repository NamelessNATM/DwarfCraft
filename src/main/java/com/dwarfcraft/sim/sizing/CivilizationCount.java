package com.dwarfcraft.sim.sizing;

import java.util.OptionalInt;

/**
 * How many civilizations a world founds with (§S3.2.1): the dial's range, and the default the world
 * size implies when nobody turns it.
 *
 * <h2>A dial, not a density</h2>
 *
 * <p>This is the replacement for {@code REGIONS_PER_CIVILIZATION}, which was deleted at T2.1 rather
 * than retuned, and the difference is the shape and not the number. That constant was a density: it
 * divided civilized regions by a fixed ratio, forever, so twice the world was always twice the
 * civilizations. Dwarf Fortress has no such ratio anywhere — its count is
 * {@code TOTAL_CIV_NUMBER}, a worldgen parameter the player sets, whose default is a linear term in
 * world size <em>under a cap</em>. The linear term here also divides by regions, and that is not a
 * return to the deleted shape: it is bounded at both ends, it saturates a third of the way up our
 * ladder, and it is a default for a value the player owns rather than a law the world obeys.
 *
 * <h2>Where the numbers came from</h2>
 *
 * <p>DF's default is {@code min(40, 160 * tiles / 66049)} with floors, giving 5, 5, 10, 40, 40
 * across its five world sizes. <b>Neither of its numbers ports.</b> The divisor is world tiles and
 * ours is regions, so its 412.8 tiles per civilization is a density in a unit we do not have; and
 * its 40 is a saturation point measured against a ladder of world sizes that is not ours. What
 * ports is the shape: a floor at the small end, a cap at the large end, saturating from mid-size
 * upward, and <b>three distinct values with the top two-thirds flat</b> — a narrow band, kept narrow
 * on purpose. Smoothing that curve is exactly the improvement §2.1's standing rule exists to
 * prevent.
 *
 * <p>Where the shape lands is measured, by {@code CivilizationCountCensusTest} — nine shapes at four
 * seeds, every settlement of about 26,000 regions founded — and the measurement is checked in as
 * {@code CivCensusRecord} so that {@code CivilizationCountTest} fails the build if this file drifts
 * from it. Each constant below names the rung of that ladder it was read off.
 *
 * <p><b>One judgement is in here and it is not a measurement: a founding site is at most one
 * settlement in ten.</b> A civilization is placed at a site (§S3.3) and drawn from a pool of them,
 * so the count a world can seat is bounded by the settlements it founded; where inside that bound
 * to sit is a decision about what a world should feel like, and it is stated here rather than
 * buried in a rounding. Everything else follows from it and the measured ladder.
 */
public final class CivilizationCount {
	/**
	 * The dial's ceiling, and the whole of its player-facing range with {@link #NONE}: {@code 0..300}.
	 *
	 * <p><b>Derived, and it coincides with DF's rather than being taken from it.</b> §2.2's dormant
	 * per-template quota — {@link com.dwarfcraft.sim.history.PlacementPool#QUOTA}, built at T2.4 —
	 * erases a race from the placement pool once 100 civilizations of it exist,
	 * and this build ships three race templates that declare a civilization block, so 300 is the
	 * most the placement loop could ever seat before the pool is empty for good. DF's own dial stops
	 * at 300 too, on five templates, where the quota would allow 500 — so the agreement is a
	 * coincidence of arithmetic and should not be read as a port. If a fourth people ever declares a
	 * civilization block, this number moves and the quota is why.
	 */
	public static final int MAX = 300;

	/** A world that founds no civilizations at all — the bottom of the dial, and a legal answer. */
	public static final int NONE = 0;

	/**
	 * MEASURED. The civilized regions of the smallest shape on the ladder that reaches the cap —
	 * medium/sparse, at 362 over four seeds — which is what makes the linear term a linear term
	 * rather than a density: above this rung, more world buys no more civilizations.
	 *
	 * <p><b>This rung, and not another, because it is where "top two-thirds flat" lands.</b> The
	 * menu offers nine shapes; ordered by how much world they civilize, saturating here leaves the
	 * six above it at the cap and the three below it spread across the floor and one middle value.
	 * That is DF's band — three distinct values, the top two-thirds of the ladder flat — mapped onto
	 * our ladder rather than onto its own.
	 *
	 * <p><b>The measured rung, not the menu's.</b> {@link SizingEstimate} sums the thinning curve
	 * and predicts 371 there; four founded worlds hold 362, and the spread across those four is 346
	 * to 380. Either number produces the same band on every rung — the steps are a third of the cap
	 * apart and the disagreement is under three percent — and the measured one is used because the
	 * rung is a fact about worlds rather than about the curve that predicts them.
	 */
	public static final int SATURATION_REGIONS = 362;

	/**
	 * The most civilizations any world founds with by default, at {@link #SATURATION_REGIONS} and
	 * above.
	 *
	 * <p><b>Nine, and the census admits 8 to 10.</b> Given the floor below and the requirement that
	 * the band have DF's shape over our measured ladder, the cap can only be one of three numbers.
	 * The second rung holds 120 civilized regions and the third 168, so a cap above 10 lifts the
	 * second off the floor and the bottom of the ladder stops being flat, and a cap below 8 drops
	 * the third onto the floor and the band loses a value. Nine is the middle of that interval. It
	 * is the one number in this file chosen rather than derived, and the interval it was chosen from
	 * is the measurement.
	 *
	 * <p>It is also inside the seating judgement at every rung: the saturating shape founds 178
	 * settlements, so nine capitals is one settlement in twenty there, and the ratio only loosens
	 * further up the ladder — one in 449 at the top.
	 *
	 * <p><b>Re-measured at T5.1 against settlements per civilization, and it did not move</b>
	 * (§S3.2.1c). T2.2 could only choose this against the band's shape, because nothing placed a
	 * civilization and there was no occupancy to read; T3.1 supplied the occupancy and T5.1 is where
	 * it decides. Three readings, and each of them leaves the cap where it is: the seating judgement
	 * binds at the saturating rung and admits 17, so nine sits at 53% of what the only stated bound
	 * allows; a cap above 10 splits the bottom of the ladder into a fourth value and lifts the second
	 * rung off the floor, which is the shape §2.1 refuses to smooth; and DF's per-template density
	 * does not port, for the same reason its tiles-per-civilization did not — normalised to the
	 * ladder each is measured against, DF's band grows as the 0.383 power of a 228x ladder and ours
	 * as the 0.334 power of a 26.9x one, which puts DF's own rate at 10.6 here rather than at the 20
	 * to 24 a raw per-template port implies.
	 */
	public static final int CAP = 9;

	/**
	 * The fewest civilizations any world founds with by default, at the bottom of the ladder.
	 *
	 * <p><b>Three, twice over.</b> It is the number of race templates that declare a civilization
	 * block (§S3.1), so the smallest world still shows every people that has one — a race that
	 * exists only in a raws file is a race the world does not have. It is also what the seating
	 * judgement allows there: small/sparse founds 34 settlements over four seeds, and a fourth
	 * capital among 34 is one in nine, over the line. The two readings are independent and they
	 * agree to the number, which is why this is the anchor the cap is derived from rather than the
	 * other way round.
	 *
	 * <p>Not the bottom of the dial. A player may still ask for {@link #NONE}; this is only what
	 * the smallest world asks for on their behalf.
	 */
	public static final int FLOOR = 3;

	private CivilizationCount() {
	}

	/**
	 * The count {@code shape} implies when the dial is untouched.
	 *
	 * <p>Over the shape's <em>expected</em> civilized regions rather than a founded world's actual
	 * ones, because the default has to exist in the sizing menu, where there is no seed yet and the
	 * player is allowed to leave the seed box empty. The census reports both, and they agree to
	 * within a few percent — which is small against a band whose steps are a third of the cap apart.
	 */
	public static int defaultFor(WorldShape shape) {
		return defaultForCivilizedRegions(SizingEstimate.expectedCivilizedRegions(
				shape.density(), shape.size().radiusRegions()));
	}

	/**
	 * The same default from a region count directly: the linear term, floored and capped.
	 *
	 * <p>Public because the census reads it against measured region counts rather than expected
	 * ones, and reading it through {@link #defaultFor} would be reading the model instead of the
	 * world.
	 */
	public static int defaultForCivilizedRegions(int civilizedRegions) {
		int linear = (int) Math.round(CAP * (double) civilizedRegions / SATURATION_REGIONS);
		return Math.clamp(linear, FLOOR, CAP);
	}

	/** Whether {@code count} is a value the dial can hold. */
	public static boolean isInRange(int count) {
		return count >= NONE && count <= MAX;
	}

	/**
	 * What the civilization dial says about {@code asked} over {@code shape}: which of the two things
	 * it is, and the number in it.
	 *
	 * <p><b>Here rather than on the menu, because the menu is the only thing that reads the two
	 * apart</b> and a decision only the client can make is a decision nothing can test. An untouched
	 * dial has to reach the screen as the default the size implies (§S3.2.1); a dial coerced into a
	 * count instead — the sentinel rendered as a position, or the default never consulted — is a
	 * world founded with a number nobody chose, and it looks exactly like a chosen one on screen.
	 * Both surfaces of that are this record: {@link Reading#derived} is which, {@link Reading#count}
	 * is what.
	 */
	public static Reading read(OptionalInt asked, WorldShape shape) {
		return asked.isPresent()
				? new Reading(false, asked.getAsInt())
				: new Reading(true, defaultFor(shape));
	}

	/**
	 * A civilization count and where it came from: {@code derived} for what the world size implies,
	 * otherwise what somebody asked for.
	 */
	public record Reading(boolean derived, int count) {
	}
}
