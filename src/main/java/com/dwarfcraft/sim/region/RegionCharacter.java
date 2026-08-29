package com.dwarfcraft.sim.region;

import java.util.Objects;

/**
 * What region selection knows about a region: DF's four counts, its type and its alignment (§59.1).
 *
 * <p>This is the whole of what {@code CivSeats} may ask about a place before it seats a civilization
 * there, and the boundary is deliberate — the same seam {@link com.dwarfcraft.sim.site.FoundingTile}
 * draws one layer down. <b>A scoring rule holds only if the scoring half cannot reach past what it
 * was handed</b>, so the terrain arrives as a value and there is no lookup that would let a fifth
 * term appear without a field appearing here first.
 *
 * <h2>The mountain arm is a mechanic, not a tuning choice</h2>
 *
 * <p>DF computes {@code size − origsavagenum} for every region and throws it away for mountains,
 * where it computes {@code totalboundnum − savageboundnum} instead. <b>A mountain range is measured
 * by its edge and not by its bulk</b>, which is what pulls dwarves to the places where the mountains
 * meet something else rather than into the middle of the range. The interior of a large massif is
 * worth nothing to anybody; its rim is worth all of it.
 *
 * <p>{@link #mountains} is DF's {@code region type == 3} said as the one question the rule asks,
 * exactly as {@code FoundingTile.mountain} is. There is no region-type table here and inventing one
 * to hold eight constants nothing reads would be a registry standing in front of a branch.
 *
 * <h2>Where these five numbers come from</h2>
 *
 * <p>A region on our side is one 512-block square of Minecraft the Skeleton marked civilized (§S4),
 * and the Skeleton is a pure function of the seed and the sizing with no terrain query in it
 * anywhere. {@link RegionSurveyor} is the terrain query, added separately and deliberately outside
 * the Skeleton: it subdivides the square into survey tiles and counts them, because <b>DF's counts
 * are counts of tiles and a fixed square has only one size</b>. Transcribing {@code size} literally
 * would have produced one constant for the whole world.
 *
 * <p><b>Two of the five are measured and two are declared.</b> Area and highland are things
 * Minecraft says about itself. Savagery and alignment are DF fields with no counterpart in
 * Minecraft's generator at all, so they arrive as shipped biome tags — a judgment sited in data
 * rather than an arithmetic pretending to be a reading. {@link TerrainClass} carries that argument
 * where the classifying happens.
 *
 * <p>{@link #UNSURVEYED} survives as the answer for a region nothing looked at, and no founding path
 * produces one any more. It is what a caller with no world in reach passes by name.
 *
 * @param mountains DF's {@code region type == 3}: whether this region is measured by its edge
 * @param size the region's area, in the tiles DF counts regions in
 * @param savageTiles DF's {@code origsavagenum} — how many of those tiles are savage, subtracted
 *        from the area outright rather than weighted
 * @param boundaryTiles DF's {@code totalboundnum}: the region's edge, read only for mountains
 * @param savageBoundaryTiles DF's {@code savageboundnum}, subtracted from the edge for the same
 *        reason {@link #savageTiles} is subtracted from the area
 * @param alignment good, evil or neither, matched against the founder for the virgin-region override
 */
public record RegionCharacter(boolean mountains, int size, int savageTiles, int boundaryTiles,
		int savageBoundaryTiles, RegionAlignment alignment) {
	/**
	 * The area an unsurveyed region is worth: a wholly habitable, featureless region on the survey's
	 * own scale ({@link com.dwarfcraft.sim.region.RegionSurveyor#TILES_PER_REGION}, which is checked
	 * against this).
	 *
	 * <p><b>It has to be small enough that {@code +100000} still overrides.</b> DF's virgin good/evil
	 * bonus is an override in the literal sense — a region carrying it outranks every ordinary region
	 * in the world however large — and that only holds while ordinary regions score on DF's own scale,
	 * which is the tens to hundreds of tiles a region spans. A base of a million would quietly demote
	 * the override to a modest bonus and the goblins would stop being pulled into the wastes.
	 *
	 * <p><b>And large enough to leave room for the crowding shift.</b> {@code 256} is {@code 4^4}, so
	 * four residents can be told apart before a region reaches zero and ties with every other overrun
	 * region. Past that depth the tie-break seats uniformly, which is the right answer for a world
	 * where everywhere is equally overrun.
	 *
	 * <p>This was {@code 4096} while nothing surveyed anything and the number answered only to the two
	 * rules that read it. It now answers to a third thing, which outranks both: <b>it is the size the
	 * survey actually produces for a full region</b>, and a stand-in on a different scale from the
	 * measurements it stands in for is not a stand-in. Four residents rather than six is what that
	 * costs, and it is not a cost worth paying resolution for — at every shipped density a region
	 * takes one or two.
	 */
	public static final int UNSURVEYED_SIZE = 256;

	/**
	 * A region nothing has looked at: ordinary country of the standard size, not mountains, not
	 * savage anywhere, and its edge is its whole self.
	 *
	 * <p><b>Boundary equal to area is the statement that this region has no shape</b>, not a claim
	 * that it is one tile across. An unsurveyed region scores the same whichever arm reads it, so a
	 * template that founds in mountains and one that does not see the same flat world — which is the
	 * only honest answer while nothing can say where a mountain is.
	 */
	public static final RegionCharacter UNSURVEYED = new RegionCharacter(false, UNSURVEYED_SIZE, 0,
			UNSURVEYED_SIZE, 0, RegionAlignment.NORMAL);

	public RegionCharacter {
		Objects.requireNonNull(alignment, "alignment");

		requireCount(size, "size");
		requireCount(savageTiles, "savage tiles");
		requireCount(boundaryTiles, "boundary tiles");
		requireCount(savageBoundaryTiles, "savage boundary tiles");

		// Both subtractions are DF's, and neither is clamped there. A count larger than the count it
		// is taken out of would make a region worth a negative amount and therefore rank below a
		// region quartered into the ground, which reads as "the most savage place in the world is
		// less attractive than nowhere" — a sensible-looking sentence that is not a score.
		requireSubset(savageTiles, size, "savage tiles", "size");
		requireSubset(savageBoundaryTiles, boundaryTiles, "savage boundary tiles", "boundary tiles");
		requireSubset(boundaryTiles, size, "boundary tiles", "size");
	}

	/**
	 * What this region is worth before anybody lives there: DF's {@code cap}, both arms.
	 *
	 * <p>The mountain arm <em>replaces</em> the area arm rather than adding to it — DF computes the
	 * first and overwrites it — so a mountain region's bulk contributes nothing at all.
	 *
	 * <p>Never negative, which the constructor is what guarantees.
	 */
	public int attractiveness() {
		return mountains ? boundaryTiles - savageBoundaryTiles : size - savageTiles;
	}

	private static void requireCount(int value, String field) {
		if (value < 0) {
			throw new IllegalArgumentException("a region of " + value + " " + field + "; every term "
					+ "in region selection is a count of tiles and a negative one is a survey that "
					+ "measured nothing rather than a region worth avoiding");
		}
	}

	private static void requireSubset(int part, int whole, String partField, String wholeField) {
		if (part > whole) {
			throw new IllegalArgumentException("a region of " + part + " " + partField + " out of "
					+ whole + " " + wholeField + "; the first is counted from the second, so more of "
					+ "it than there is of the second is a survey that counted one of them wrong");
		}
	}
}
