package com.dwarfcraft.sim.history;

import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.skeleton.CivilizedExtent;

import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Where a founding civilization is put: a score over every civilized region, quartered once per
 * civilization already sitting there (§59.1's region selection).
 *
 * <h2>The exclusive pool is gone, and its rejection reason went with it</h2>
 *
 * <p>This used to deal each civilized region to at most one civilization, and a world that ran out of
 * them raised {@code NO_PLACEMENT_LOCATIONS}. <b>Both halves were ours rather than DF's.</b> Nothing
 * anywhere in DF compares a candidate against another civilization's sites; the single hard spacing
 * rule is one tile already holding a site, and two civilizations may legally sit on adjacent world
 * tiles. What spreads them out is this: <b>{@code cap >>= 2} per resident civilization is the entire
 * spreading mechanism</b> — one resident quarters a region's attractiveness, two sixteenth it —
 * which is cheaper than an exclusion radius and produces the same texture.
 *
 * <p><b>A soft penalty cannot run out, so the reason it made raisable is deleted rather than
 * preserved.</b> A world of one civilized region seats the whole dial in that region, crowded and
 * unattractive and founded; it does not fail. That also retires the dial-larger-than-the-world
 * refusal {@link CivFounding} carried, which existed only because seats were finite.
 *
 * <h2>The base term is uniform, and that is a stated absence rather than a simplification</h2>
 *
 * <p>DF's base is {@code size − origsavagenum}, swapped for a boundary-tile count when the region is
 * mountains, plus a {@code +100000} override for a virgin good or evil region matching the founder.
 * <b>Not one of those inputs exists on our side at the world tier.</b> A region here is a single
 * world tile with no area, no savagery, no boundary and no alignment — the Skeleton knows which
 * regions are civilized and nothing else about them (§S4) — and there is no terrain query at all in
 * this tree. Inventing a spread from a digest would be terrain nobody generated.
 *
 * <p>So every candidate starts at {@link #BASE_SCORE} and the crowding shift is the whole of the
 * scoring this build can honestly express. What that costs is that a first founding is a uniform
 * draw over the civilized world rather than a pull towards mountain edges; what it keeps is the
 * mechanism, so the biome and savagery terms land as extra terms in {@link #score} when there is
 * something to ask, with nothing here to unpick. <b>The biome half of that is now authored</b> —
 * {@link com.dwarfcraft.sim.site.SiteShaping#support} is per template and per biome — and it is
 * still unreadable here, because a region is one world tile and nothing can say what biome it is.
 *
 * <h2>New best clears the list, ties are kept, the tie-break is uniform</h2>
 *
 * <p>DF's selection loop exactly, and the only place a seat consumes a random number. The shuffle
 * this class used to do at construction is gone with the pool: an attempt's difference is now in the
 * tie-break draws rather than in a dealt order, which is the same one-stream-per-attempt property
 * (§S3.2.4) reached the other way.
 */
public final class CivSeats {
	/**
	 * What every civilized region is worth before anybody lives there.
	 *
	 * <p><b>The number's only job is to leave room for the shift.</b> Scores are compared and never
	 * reported, so the scale means nothing on its own; what matters is that a region can be quartered
	 * ten times over and still outrank a region quartered eleven times, which is a deeper crowd than
	 * any dial this build offers can produce. Below that depth every candidate reaches zero, they all
	 * tie, and the tie-break seats uniformly — which is the right answer for a world where every
	 * region is equally overrun, and is a state rather than a failure.
	 */
	public static final int BASE_SCORE = 1 << 20;

	/** Every civilized region, in the extent's own order. Nothing is ever removed. */
	private final List<RegionPos> candidates;

	/** How many civilizations have been seated in each. DF's {@code civs_received}. */
	private final Map<RegionPos, Integer> seated = new HashMap<>();

	private CivSeats(List<RegionPos> candidates) {
		this.candidates = candidates;
	}

	/**
	 * The candidates a world founds in: every civilized region of {@code extent}.
	 *
	 * <p>{@link CivilizedExtent#ordered()} rather than the set's own iteration, because the score
	 * comparison keeps ties in the order it meets them and a hash-ordered scan would give one seed a
	 * different world on a different JVM — the same reason {@link PlacementPool} builds from registry
	 * order.
	 *
	 * <p><b>No {@link RandomSource} here.</b> Construction draws nothing: a world asked for no
	 * civilizations must leave the stream where it found it, and building the candidate list is not
	 * the kind of act that should be able to break that.
	 */
	public static CivSeats over(CivilizedExtent extent) {
		Objects.requireNonNull(extent, "extent");

		if (extent.size() == 0) {
			throw new IllegalArgumentException("a civilized world of no regions; the extent is "
					+ "validated to contain the origin, so an empty one is a Skeleton that was never "
					+ "generated rather than a small world");
		}

		return new CivSeats(extent.ordered());
	}

	/**
	 * Seats a civilization at the best-scoring region and returns it, recording the resident so the
	 * next founding sees a quartered score there.
	 *
	 * <p><b>Total, and that is the point of the rework.</b> There is no absence to return: the
	 * candidate list is never drawn down, so a world always has somewhere to put a civilization and
	 * {@link CivPlacement}'s mint cannot fail for want of a seat.
	 */
	public RegionPos take(RandomSource random) {
		Objects.requireNonNull(random, "random");

		List<RegionPos> best = new ArrayList<>();
		int bestScore = Integer.MIN_VALUE;

		for (RegionPos region : candidates) {
			int score = score(region);

			// New best clears the list; an equal score joins it. DF's loop, and the order the ties
			// are collected in is the extent's, which is what keeps the draw below reproducible.
			if (score > bestScore) {
				bestScore = score;
				best.clear();
				best.add(region);
			} else if (score == bestScore) {
				best.add(region);
			}
		}

		// One draw, always, including over a list of one: a tie-break whose cost depended on how
		// many regions happened to tie would put a terrain-shaped prefix in front of everything a
		// civilization draws afterwards, and the seat is the one step here that could do that.
		RegionPos seat = best.get(random.nextInt(best.size()));
		seated.merge(seat, 1, Integer::sum);
		return seat;
	}

	/**
	 * What {@code region} is worth to the next civilization looking for somewhere to be founded.
	 *
	 * <p>{@link #BASE_SCORE} shifted right by two per resident. Saturating rather than wrapping: past
	 * fifteen residents the shift would run off the end of an {@code int} and Java's shift operator
	 * takes the count modulo 32, which would hand the sixteenth resident's region its full base score
	 * back and make the most crowded region in the world the most attractive one.
	 */
	public int score(RegionPos region) {
		int residents = seated(region);
		return residents >= Integer.SIZE / 2 ? 0 : BASE_SCORE >>> (2 * residents);
	}

	/** How many civilizations have been seated in {@code region}. DF's one-shot {@code civs_received}. */
	public int seated(RegionPos region) {
		return seated.getOrDefault(Objects.requireNonNull(region, "region"), 0);
	}

	/**
	 * How many regions a civilization could be founded in — the civilized region count, a property of
	 * the seed and the sizing and therefore the same on every attempt of one world.
	 *
	 * <p><b>No longer a capacity in the sense of a limit.</b> It is how much room the world has to
	 * spread over before it starts stacking, which is what the founding log reports it as.
	 */
	public int capacity() {
		return candidates.size();
	}

	@Override
	public String toString() {
		return "CivSeats[" + seated.size() + " of " + candidates.size() + " regions settled]";
	}
}
