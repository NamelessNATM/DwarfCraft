package com.dwarfcraft.sim.history;

import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.skeleton.CivilizedExtent;

import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Where a founding civilization is put, and the thing a world runs out of (§S3.3's fourth step).
 *
 * <h2>A seat is a region, because a region is the finest thing the world tier can name</h2>
 *
 * <p>§S3.3 gives every founding civilization a founding site. In year 1 there is no site to give it:
 * settlements are region-tier objects and {@code RegionSites} founds them during
 * {@code RegionFounding}, which runs <em>after</em> the world tier's years, so no {@link
 * com.dwarfcraft.sim.id.SiteId} exists at the moment a civilization is minted. What does exist is the
 * Skeleton — which regions are inside the civilized world — and that is what a seat is drawn from.
 *
 * <p>So a seat is where a civilization was founded at the granularity the world tier has, and not a
 * site link. The settlement that stands there is region-tier and arrives with site realisation, which
 * is the task that gets to write the link in the other direction (§S3.10).
 *
 * <h2>The pool is finite and exclusive, and that is what makes a founding able to fail</h2>
 *
 * <p>One civilization to a region. Without exclusivity nothing about placement could ever run out and
 * {@link RejectReason#NO_PLACEMENT_LOCATIONS} — the one re-rollable reason, and the reason the whole
 * reject/re-roll loop exists for — would be unraisable by construction. With it, the reason means
 * exactly what its own text says: this world has nowhere left to seat a civilization.
 *
 * <p><b>Exclusivity is ours and not DF's</b>, and it is the shape of DF's constraint at our
 * resolution rather than a copy of its mechanism: DF seats a civilization at a site it selects for
 * terrain, and two civilizations do not share one. We have no site-type table and therefore no terrain
 * predicate to select on (§S3.5's default site type is an id nothing resolves yet), so what is left of
 * that constraint is the one part that survives the missing table — a seat, once taken, is taken.
 *
 * <h2>The shuffle is the attempt's, which is the whole of what a re-roll changes</h2>
 *
 * <p>The extent is a function of the seed and the sizing and is identical on every attempt. What
 * differs between attempt 0 and attempt 1 is the order the seats come out in, drawn from that
 * attempt's own scope — so a re-roll re-deals which civilization sits where and cannot conjure a
 * region the world does not have. {@link CivFounding} is where that limit is turned into a refusal
 * rather than a loop.
 */
public final class CivSeats {
	/** What is left to take, shuffled once at construction. Drawn from the front. */
	private final List<RegionPos> remaining;

	private final int capacity;

	private CivSeats(List<RegionPos> remaining) {
		this.remaining = remaining;
		this.capacity = remaining.size();
	}

	/**
	 * Every civilized region of {@code extent}, dealt in an order {@code random} decides.
	 *
	 * <p>{@link CivilizedExtent#ordered()} first and the shuffle after: the set behind an extent has
	 * no order of its own, so dealing it as it iterates would give one seed a different world on a
	 * different JVM — the same reason {@link PlacementPool} builds from registry order.
	 */
	public static CivSeats over(CivilizedExtent extent, RandomSource random) {
		Objects.requireNonNull(extent, "extent");
		Objects.requireNonNull(random, "random");

		List<RegionPos> seats = new ArrayList<>(extent.ordered());

		// Fisher-Yates against the world's own source, for the reason PlacementPool gives: a seed is
		// what makes a founding reproducible and java.util.Random is not it.
		for (int i = seats.size() - 1; i > 0; i--) {
			Collections.swap(seats, i, random.nextInt(i + 1));
		}

		return new CivSeats(seats);
	}

	/**
	 * The next free seat, or an absence when the world has none left.
	 *
	 * <p>An absence is the mint's failure and nothing worse: {@link CivPlacement} loops back having
	 * spent the pair it drew, the countdown does not move, and the cycle after it is the barren one
	 * the stall detector ends the founding on (§S3.2.3).
	 */
	public Optional<RegionPos> take() {
		return remaining.isEmpty() ? Optional.empty() : Optional.of(remaining.removeFirst());
	}

	/** How many civilizations this world could still seat. */
	public int remaining() {
		return remaining.size();
	}

	/**
	 * How many it could seat in all — the civilized region count, which is a property of the seed and
	 * the sizing and is therefore the same on every attempt of one world.
	 */
	public int capacity() {
		return capacity;
	}

	@Override
	public String toString() {
		return "CivSeats[" + remaining.size() + " of " + capacity + " regions free]";
	}
}
