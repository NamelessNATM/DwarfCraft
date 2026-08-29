package com.dwarfcraft.sim.history;

import com.dwarfcraft.sim.region.RegionAlignment;
import com.dwarfcraft.sim.region.RegionCharacter;
import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.region.RegionSurvey;
import com.dwarfcraft.sim.skeleton.CivilizedExtent;

import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Where a founding civilization is put: DF's region score over every civilized region, and the draw
 * that settles the tie (§59.1).
 *
 * <h2>The score, whole</h2>
 *
 * <pre>
 * cap  = size − origsavagenum
 * cap  = totalboundnum − savageboundnum      // if the region is mountains
 * cap >>= 2                                  // once per civilization already seated here
 * cap += 100000                              // if the region is good or evil, has taken nobody,
 *                                            //   and the founder's people match its alignment
 * </pre>
 *
 * <p>Three of those four lines are mechanics rather than tuning, and F2.2 is the pass that made the
 * class express all of them instead of only the third.
 *
 * <p><b>A mountain region is measured by its edge, not its bulk.</b> DF computes the area arm and
 * then overwrites it, so the interior of a massif is worth nothing and its rim is worth all of it —
 * which is the whole of why dwarves come from the places where the mountains meet something else.
 * The arm lives on {@link RegionCharacter#attractiveness()}, because it is a property of the region
 * rather than of the choosing.
 *
 * <p><b>The shift is the entire spreading mechanism.</b> One resident quarters a region's
 * attractiveness, two sixteenth it. Nothing anywhere compares a candidate against another
 * civilization's sites: the exclusive seat pool this class used to deal from was ours rather than
 * DF's, and it took {@code NO_PLACEMENT_LOCATIONS} down with it when it went (F1.2), because a soft
 * penalty cannot run out. A world of one civilized region seats the whole dial in that region,
 * crowded and unattractive and founded; it does not fail.
 *
 * <p><b>The override self-exhausts, and that is why it is not a special case.</b> It is gated on the
 * region having taken nobody yet, so it seats one evil civilization in a virgin evil waste and then
 * never fires there again — no bookkeeping, no exclusion, no flag to clear. The gate is
 * {@code civs_received == 0}, which is the same counter the shift reads, so the two terms cannot
 * disagree about how crowded a place is.
 *
 * <h2>New best clears the list, ties are kept, the tie-break is uniform</h2>
 *
 * <p>DF's selection loop exactly, and the only place a seat consumes a random number. Ties are
 * collected in the extent's own order rather than a hash order, so one seed gives one world on every
 * JVM.
 *
 * <h2>A losing region is erased, and nothing produces a loss yet</h2>
 *
 * <p>{@link #erase} is the other half of the retry: a region whose ground turns out to be unusable
 * leaves the pool, so the next attempt for the same civilization picks somewhere else rather than
 * scoring its way back to the same answer (§59.15). <b>The producer of that failure is the tile
 * selector, which does not exist</b> — nothing in this tree can refuse a region — so today the loop
 * in {@link CivFounder} runs its first pass and returns. F2.10 unblocked that producer by giving it
 * terrain to refuse on; it did not build it, and the erasure path stays unexercised outside its
 * tests until F2.3 does.
 *
 * <p><b>What must not be done in the meantime is to apply {@code has_site} here.</b> DF's one hard
 * spacing rule rejects a tile that already holds a site, at single-tile granularity, and our site
 * positions are region-granular because there is no tile grid under them yet — so applying it at
 * this layer would deal each region to at most one civilization and rebuild, exactly, the exclusive
 * pool F1.2 deleted. It is a tile rule and it waits for tiles.
 *
 * <h2>What the world says, and what it is still being asked to stand in for</h2>
 *
 * <p><b>The world is surveyed (F2.10).</b> {@code RegionSurveyor} walks every civilized region, and
 * the base term, the mountain arm and the alignment override all fire in a generated world: a region
 * three quarters ocean is a small place, a range is scored by its rim, and a people whose animals are
 * evil is pulled toward the country that matches them. What used to be one flat number for the whole
 * map is now terrain.
 *
 * <p><b>Two of the four inputs are still stand-ins and the class must not forget which.</b> Habitable
 * area and highland are read off Minecraft. Savagery and alignment are not — Minecraft generates
 * neither — so they arrive as biome tags the mod ships and argues for ({@code ModBiomeTags}). That
 * makes them judgments in data rather than measurements, which is the honest shape, but it also means
 * a datapack can change what these two terms mean without changing a line here. That is the intent.
 *
 * <p><b>The candidate pool is still not split by alignment, and now for a stronger reason than
 * before.</b> DF chooses between {@code normal_regions}, {@code good_regions} and {@code
 * evil_regions} by the founder's flags before it scores anything, and that is safe in DF because DF's
 * generator makes aligned regions on purpose and can be relied on to produce some. <b>Minecraft's
 * generator makes none</b> — ours are named by a tag over biomes that may simply not occur inside a
 * given world's civilized extent — so a world with no evil region would hand an evil template an
 * empty pool and make the goblins unfoundable. That is exactly the failure mode F1.2 deleted, and a
 * survey existing does not repair it: the split needs a <em>guarantee</em> that the pool is
 * non-empty, not merely a producer that usually fills it. The {@code +100000} override does the same
 * work without the assumption, which is why it is the whole of the alignment mechanism here.
 *
 * <p><b>{@link RegionAlignment#GOOD} is reachable from a region and from no template.</b> Good
 * country is surveyed and named; nothing shipped declares DF's good flags, so it earns nobody the
 * override and scores on its area like anywhere else. An authoring line outstanding, not a mechanism
 * outstanding.
 */
public final class CivSeats {
	/**
	 * DF's {@code +100000} for a good or evil region that has taken nobody yet and whose alignment the
	 * founder's animals and plants match.
	 *
	 * <p><b>An override rather than a bonus</b>, and the word is load-bearing: it is far larger than
	 * any region's area on DF's scale, so a matching virgin region outranks every ordinary region in
	 * the world however large or empty. {@link RegionCharacter#UNSURVEYED_SIZE} is chosen against this
	 * number so the relation survives on our scale too.
	 */
	public static final int VIRGIN_ALIGNMENT_OVERRIDE = 100_000;

	/** Every civilized region still in the running. Only {@link #erase} removes anything. */
	private final List<RegionPos> candidates;

	/** What each of them is like. Total: an unmeasured region is unsurveyed, never absent. */
	private final RegionSurvey survey;

	/** How many regions the world had before anything was erased. What {@link #capacity} reports. */
	private final int extent;

	/** How many civilizations have been seated in each. DF's {@code civs_received}. */
	private final Map<RegionPos, Integer> seated = new HashMap<>();

	private CivSeats(List<RegionPos> candidates, RegionSurvey survey) {
		this.candidates = candidates;
		this.survey = survey;
		this.extent = candidates.size();
	}

	/**
	 * The candidates a world founds in: every civilized region of {@code extent}, as {@code survey}
	 * found them.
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
	public static CivSeats over(CivilizedExtent extent, RegionSurvey survey) {
		Objects.requireNonNull(extent, "extent");
		Objects.requireNonNull(survey, "survey");

		if (extent.size() == 0) {
			throw new IllegalArgumentException("a civilized world of no regions; the extent is "
					+ "validated to contain the origin, so an empty one is a Skeleton that was never "
					+ "generated rather than a small world");
		}

		return new CivSeats(new ArrayList<>(extent.ordered()), survey);
	}

	/**
	 * Seats a civilization of {@code founder}'s alignment at the best-scoring region and returns it,
	 * recording the resident so the next founding sees a quartered score there.
	 *
	 * <p><b>Total, and that is the point of the rework.</b> The candidate list is never drawn down by
	 * seating — only {@link #erase} removes anything, and it refuses to remove the last one — so a
	 * world always has somewhere to put a civilization and the mint cannot fail for want of a seat.
	 *
	 * <p>{@code founder} is the alignment of the people being founded, and it is read by exactly one
	 * term: the virgin-region override. An ordinary people passes {@link RegionAlignment#NORMAL} and
	 * the whole of the rest of the score is the same for everybody, which is DF's shape — alignment
	 * is a bonus on a match and never a filter on this path.
	 */
	public RegionPos take(RegionAlignment founder, RandomSource random) {
		Objects.requireNonNull(founder, "founder");
		Objects.requireNonNull(random, "random");

		List<RegionPos> best = new ArrayList<>();
		int bestScore = Integer.MIN_VALUE;

		for (RegionPos region : candidates) {
			int score = score(region, founder);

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
	 * Undoes the resident {@link #take} recorded, without taking {@code region} out of the running: the
	 * founding got there, could not use it, and this is the last place in the world.
	 *
	 * <p><b>The same sentence {@link #erase} is built on — a seat that failed was never a seat — said
	 * for the one region that cannot be erased.</b> The pool is never allowed to empty (see below), so
	 * a founding refused by the last candidate has nowhere to go and reports a shortfall; leaving the
	 * phantom resident behind would quarter that region's score for the <em>next</em> civilization on
	 * the strength of a founding that did not happen.
	 *
	 * <p>Not a general undo. It is called on the one path {@link #erase} cannot serve, and a caller
	 * that releases a region it is still going to found in has miscounted {@code civs_received} in the
	 * other direction.
	 */
	public void release(RegionPos region) {
		Objects.requireNonNull(region, "region");

		seated.computeIfPresent(region, (at, residents) -> residents <= 1 ? null : residents - 1);
	}

	/**
	 * Takes {@code region} out of the running for good: the founding got there and could not use it.
	 *
	 * <p><b>The residents go with it.</b> A seat that failed was never a seat, and {@link #take}
	 * records the resident before the caller knows whether the ground worked out — so dropping the
	 * count here is what keeps {@code civs_received} a count of civilizations actually founded rather
	 * than of attempts made. Nothing can read the count afterwards anyway; the region is gone.
	 *
	 * <p><b>The last candidate cannot be erased.</b> Region selection is total by construction (see
	 * the class note), and an empty pool would put back the one failure mode F1.2 removed — a world
	 * that cannot seat a civilization because it ran out of places rather than because anything about
	 * that civilization was wrong. A founding that has burnt through every region in the world has a
	 * defect in whatever kept refusing them, and it should fail saying so.
	 */
	public void erase(RegionPos region) {
		Objects.requireNonNull(region, "region");

		if (candidates.size() == 1 && candidates.contains(region)) {
			throw new IllegalStateException("region selection erased " + region + ", the last region "
					+ "in the world; the pool is never drawn down by seating and a founding that has "
					+ "rejected every region has something wrong with what is doing the rejecting");
		}

		candidates.remove(region);
		seated.remove(region);
	}

	/**
	 * What {@code region} is worth to the next civilization of {@code founder}'s alignment looking for
	 * somewhere to be founded. DF's four lines, in DF's order.
	 *
	 * <p>The shift is saturating rather than wrapping: past fifteen residents it would run off the end
	 * of an {@code int}, and Java takes a shift count modulo 32, which would hand the sixteenth
	 * resident's region its full score back and make the most crowded region in the world the most
	 * attractive one.
	 *
	 * <p>The override is added <em>after</em> the shift, as DF adds it. That the shift is a no-op
	 * wherever the override fires — both read {@code civs_received} and the override wants it at zero
	 * — is a property of the two gates agreeing, not a reason to reorder them.
	 */
	public int score(RegionPos region, RegionAlignment founder) {
		Objects.requireNonNull(founder, "founder");

		RegionCharacter character = survey.characterOf(region);
		int residents = seated(region);

		int cap = residents >= Integer.SIZE / 2
				? 0
				: character.attractiveness() >>> (2 * residents);

		if (residents == 0 && character.alignment().matches(founder)) {
			cap += VIRGIN_ALIGNMENT_OVERRIDE;
		}

		return cap;
	}

	/** How many civilizations have been seated in {@code region}. DF's one-shot {@code civs_received}. */
	public int seated(RegionPos region) {
		return seated.getOrDefault(Objects.requireNonNull(region, "region"), 0);
	}

	/**
	 * How many regions a civilization could be founded in — the civilized region count, a property of
	 * the seed and the sizing and therefore the same on every attempt of one world.
	 *
	 * <p><b>Not a capacity in the sense of a limit</b>, and not reduced by {@link #erase}: it is how
	 * much room the world had to spread over before it started stacking, which is what the founding
	 * log reports it as. An erasure is a fact about one attempt and would make that line disagree with
	 * itself between two attempts of the same world.
	 */
	public int capacity() {
		return extent;
	}

	/** How many regions are still in the running. Below {@link #capacity} only after an erasure. */
	public int remaining() {
		return candidates.size();
	}

	@Override
	public String toString() {
		return "CivSeats[" + seated.size() + " of " + candidates.size() + " regions settled]";
	}
}
