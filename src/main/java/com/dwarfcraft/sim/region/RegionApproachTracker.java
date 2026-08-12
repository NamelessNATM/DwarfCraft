package com.dwarfcraft.sim.region;

import net.minecraft.core.BlockPos;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * What has been approached, and what has been approached but not yet acted on (§S4.2).
 *
 * <p>The trigger is an edge, not a level: a region is requested on the scan where it becomes
 * approached and never again while it stays approached. Someone standing still, or walking around
 * inside a region they have already pulled in, asks for nothing. Walk away and come back and it
 * fires again, because by then the region may well have been evicted (§S6.3) and a request is how
 * it comes back.
 *
 * <p><b>Requests queue; they are not performed here.</b> This class knows nothing about seeds,
 * workers or the cache. It records that a region is wanted and lets whatever drives generation take
 * them at its own rate, which is what keeps the trigger off the critical path — the scan is a few
 * integer comparisons per player and never touches the heavy layer.
 *
 * <p><b>The queue is bounded and honest about it.</b> A request that will not fit is not queued and
 * is not remembered as having been made, so the next scan asks again rather than the region being
 * quietly lost. Reaching the bound at all means generation has fallen far enough behind that
 * dropping requests is the correct answer.
 *
 * <p>Server thread only. Lives on the level as a non-persistent attachment: it is derived from where
 * players are, so a save that carried it would be carrying a stale answer to a question that is free
 * to ask again.
 */
public final class RegionApproachTracker {
	/**
	 * Ticks between scans. A second: at sprint-with-elytra speed a viewer covers well under the
	 * approach margin in that time, so no border is crossed unannounced, and the cost is paid once
	 * a second rather than twenty times.
	 */
	public static final int SCAN_INTERVAL_TICKS = 20;

	/**
	 * Requests waiting at once. Generously above the {@link RegionCache#DEFAULT_CAPACITY} resident
	 * set, so this is a backstop against generation stalling, not a working limit.
	 */
	public static final int MAX_PENDING = 64;

	/** Regions currently near somebody. Membership is what makes the trigger an edge. */
	private final Set<RegionPos> approached = new HashSet<>();

	/** Requested and not yet taken, in the order they were requested. */
	private final LinkedHashSet<RegionPos> pending = new LinkedHashSet<>();

	private long scans;
	private long requests;
	private long dropped;

	/** Whether {@code gameTime} is a scan tick. Checked before viewers are gathered, not after. */
	public static boolean isScanTick(long gameTime) {
		return Math.floorMod(gameTime, SCAN_INTERVAL_TICKS) == 0;
	}

	/**
	 * Takes one look at where everyone is and returns the regions that became approached on this
	 * scan, in a fixed order. Those are also the ones queued; the return value is for logging and
	 * tests, and ignoring it loses nothing.
	 *
	 * <p>Regions nobody is near any more are forgotten here, which is what lets a later approach
	 * fire again. Forgetting does not unload anything: residency is the cache's business (§S6.3),
	 * and this class has no opinion on how long a region stays after the last player leaves.
	 */
	public List<RegionPos> scan(List<BlockPos> viewers) {
		Objects.requireNonNull(viewers, "viewers");
		scans++;

		Set<RegionPos> current = new HashSet<>();

		for (BlockPos viewer : viewers) {
			current.addAll(RegionApproach.from(viewer.getX(), viewer.getZ()));
		}

		List<RegionPos> arrived = new ArrayList<>();

		for (RegionPos pos : current) {
			if (!approached.contains(pos)) {
				arrived.add(pos);
			}
		}

		// Sorted rather than in set order: two servers with the same players in the same places
		// must queue the same work in the same order, and a hash set does not promise that.
		arrived.sort(Comparator.comparingInt(RegionPos::x).thenComparingInt(RegionPos::z));

		// Forget whatever nobody is near any more. Computed against the set before this line ran, so
		// a region that is still approached is not re-offered as newly arrived.
		approached.retainAll(current);

		List<RegionPos> requested = new ArrayList<>(arrived.size());

		for (RegionPos pos : arrived) {
			if (pending.size() >= MAX_PENDING) {
				// Not queued, so not marked approached: the next scan asks again. The alternative —
				// remembering it as requested — loses the region until someone walks out of the
				// neighbourhood and back in.
				dropped++;
				continue;
			}

			approached.add(pos);
			pending.add(pos);
			requested.add(pos);
			requests++;
		}

		return List.copyOf(requested);
	}

	/**
	 * Takes up to {@code budget} queued regions, oldest request first, and removes them from the
	 * queue. A caller that takes them is responsible for them; nothing is re-queued if it drops
	 * them, and the region will be requested again next time somebody approaches it fresh.
	 */
	public List<RegionPos> take(int budget) {
		if (budget < 1) {
			throw new IllegalArgumentException("take budget must be at least 1, got " + budget);
		}

		List<RegionPos> taken = new ArrayList<>(Math.min(budget, pending.size()));

		while (taken.size() < budget && !pending.isEmpty()) {
			RegionPos next = pending.getFirst();
			pending.remove(next);
			taken.add(next);
		}

		return List.copyOf(taken);
	}

	/** Whether somebody is near {@code pos} as of the last scan. */
	public boolean isApproached(RegionPos pos) {
		return approached.contains(Objects.requireNonNull(pos, "pos"));
	}

	public int approachedCount() {
		return approached.size();
	}

	public int pendingCount() {
		return pending.size();
	}

	/** Scans run, regions requested, and requests dropped for want of queue space. Debug only. */
	public Counts counts() {
		return new Counts(scans, requests, dropped);
	}

	public record Counts(long scans, long requests, long dropped) {
	}
}
