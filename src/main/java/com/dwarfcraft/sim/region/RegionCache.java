package com.dwarfcraft.sim.region;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * The resident set of regions, and the only place a region is dropped (§S6.3).
 *
 * <p><b>Destroy-and-rebuild is one operation.</b> {@link #install} is the sole allocation path and
 * it does its own eviction: it makes room, writes back whatever it displaces, and installs the new
 * region without ever returning in between. There is deliberately no {@code free}, {@code evict} or
 * {@code release} for a caller to pair with a later allocate — that pairing is what admits
 * use-after-free by construction, and removing the second half of it removes the class of bug.
 *
 * <p><b>Clean is free, dirty is written.</b> An evicted region that nothing wrote to is dropped and
 * re-derived from its seed on re-entry, byte for byte. A region that was written to is flushed to
 * {@link RegionStateData} before its slot is reused, so the write survives the round trip. Whether
 * it was written to is not guessed: {@link RegionState} sets the flag in the same call that changes
 * the field.
 *
 * <p><b>Bounded.</b> The resident set has a hard capacity and evicts least-recently-used, so
 * walking across a world holds a neighbourhood in memory rather than everything ever visited. This
 * is the difference §S6.3 turns on: the reference implementation never evicts and can rely on
 * "still resident at save time", and a world someone walks across continuously cannot.
 *
 * <p>Server thread only, like everything that touches the ledgers.
 */
public final class RegionCache implements AutoCloseable {
	/** Regions held resident: a 5x5 neighbourhood around one player. */
	public static final int DEFAULT_CAPACITY = 25;

	private final RegionStateData states;
	private final int capacity;
	private final Thread owner;

	/** Access-ordered, so the eldest entry is the least recently used one. */
	private final LinkedHashMap<RegionPos, LoadedRegion> resident = new LinkedHashMap<>(16, 0.75f, true);

	public RegionCache(RegionStateData states) {
		this(states, DEFAULT_CAPACITY);
	}

	public RegionCache(RegionStateData states, int capacity) {
		if (capacity < 1) {
			throw new IllegalArgumentException("a cache that holds nothing is not a cache, got "
					+ capacity);
		}

		this.states = Objects.requireNonNull(states, "states");
		this.capacity = capacity;
		this.owner = Thread.currentThread();
	}

	/**
	 * Installs a freshly generated region, evicting to make room, and returns the resident handle.
	 * The whole displace-write-back-install sequence happens inside this call.
	 *
	 * <p>Its non-derived state comes back from the save if it was ever written out, so a region
	 * re-entered after eviction resumes where it left off rather than as a new one. Installing a
	 * region that is already resident returns the handle it already has: generation is deterministic
	 * and the pool generates a region once at a time, so a second copy of the same content would be
	 * the same content, and swapping it in would throw away live state for nothing.
	 */
	public LoadedRegion install(GeneratedRegion content) {
		requireOwner();
		Objects.requireNonNull(content, "content");

		LoadedRegion existing = resident.get(content.pos());

		if (existing != null) {
			return existing;
		}

		makeRoom();

		RegionState state = states.load(content.pos()).orElseGet(RegionState::new);

		// A pass that ran years advances the baseline and dirties the region in the same step, so
		// the years it just ran are written back rather than run again on the next re-entry.
		content.simulatedTo().ifPresent(state::markSimulated);

		LoadedRegion loaded = new LoadedRegion(content.pos(), content, state);
		resident.put(content.pos(), loaded);
		return loaded;
	}

	/**
	 * The region at {@code pos} if it is resident, and an absence if it is not — never a load. A
	 * caller that gets nothing asks the generation pool and carries on; the player does not wait on
	 * the heavy layer (§S4.2).
	 */
	public Optional<LoadedRegion> resident(RegionPos pos) {
		requireOwner();
		return Optional.ofNullable(resident.get(Objects.requireNonNull(pos, "pos")));
	}

	/**
	 * What the region at {@code pos} owes if the world is now in {@code currentYear} — the span to
	 * hand the generation pass (§S7.1, §S7.3).
	 *
	 * <p>Everything that knows how far a region has been simulated is here: the resident state if
	 * it is loaded, the write-back store if it was evicted, and {@link RegionState#FIRST_YEAR} only
	 * if it has genuinely never run. A caller that computed this itself would have to remember to
	 * consult all three, and the failure mode of forgetting is a region that re-runs its history
	 * from zero — which looks like a working catch-up right up until someone reads the dates.
	 */
	public CatchUpSpan catchUpSpan(RegionPos pos, int currentYear) {
		requireOwner();
		Objects.requireNonNull(pos, "pos");

		LoadedRegion loaded = resident.get(pos);
		return loaded != null
				? loaded.state().owed(currentYear)
				: new CatchUpSpan(states.baselineFor(pos), currentYear);
	}

	public boolean isResident(RegionPos pos) {
		requireOwner();
		return resident.containsKey(Objects.requireNonNull(pos, "pos"));
	}

	public int residentCount() {
		requireOwner();
		return resident.size();
	}

	public int capacity() {
		return capacity;
	}

	/**
	 * Writes back every dirty resident region without dropping any of them: the world save path.
	 * Returns how many were written.
	 *
	 * <p>This is not eviction. It exists because a save has to capture regions that are still being
	 * played in, and because a crash after a save should lose only what happened since it.
	 */
	public int flush() {
		requireOwner();
		int flushed = 0;

		for (LoadedRegion region : resident.values()) {
			if (region.state().isDirty()) {
				states.flush(region.pos(), region.state());
				flushed++;
			}
		}

		return flushed;
	}

	/** Writes back everything dirty and drops the resident set. Server shutdown. */
	@Override
	public void close() {
		requireOwner();

		for (LoadedRegion region : new ArrayList<>(resident.values())) {
			drop(region);
		}

		resident.clear();
	}

	/** Frees exactly as many slots as the install about to happen needs, and not one more. */
	private void makeRoom() {
		while (resident.size() >= capacity) {
			Map.Entry<RegionPos, LoadedRegion> eldest = resident.entrySet().iterator().next();
			resident.remove(eldest.getKey());
			drop(eldest.getValue());
		}
	}

	/**
	 * Write back, then invalidate. In that order: the handle is only declared stale once whatever
	 * it held is somewhere that survives, so there is no window where a region is unreachable and
	 * unwritten.
	 */
	private void drop(LoadedRegion region) {
		states.flush(region.pos(), region.state());
		region.evict();
	}

	private void requireOwner() {
		Thread current = Thread.currentThread();

		if (current != owner) {
			throw new IllegalStateException("the region cache belongs to " + owner.getName()
					+ " but was used from " + current.getName() + "; residency changes on one thread");
		}
	}

	/** Every resident region, least recently used first. Debug and tests; never a control path. */
	public List<RegionPos> residentOrder() {
		requireOwner();
		return List.copyOf(resident.keySet());
	}
}
