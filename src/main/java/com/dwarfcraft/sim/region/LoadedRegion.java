package com.dwarfcraft.sim.region;

import java.util.Objects;

/**
 * A region that is resident right now: its derived content, plus the state that is not derived.
 *
 * <p><b>Handles do not outlive residency.</b> A handle whose region has been evicted throws on
 * every access rather than answering from a copy nobody owns any more. Holding one across ticks is
 * the same mistake as caching an {@code Entity}: the fix is to hold the {@link RegionPos} and ask
 * the cache again, and this is what makes that mistake say so instead of quietly reading state that
 * has since been written back and re-derived.
 */
public final class LoadedRegion {
	private final RegionPos pos;
	private final GeneratedRegion content;
	private final RegionState state;

	private boolean evicted;

	LoadedRegion(RegionPos pos, GeneratedRegion content, RegionState state) {
		this.pos = Objects.requireNonNull(pos, "pos");
		this.content = Objects.requireNonNull(content, "content");
		this.state = Objects.requireNonNull(state, "state");
	}

	public RegionPos pos() {
		return pos;
	}

	/** What generation produced. Pure, immutable, and identical every time it is re-derived. */
	public GeneratedRegion content() {
		requireResident();
		return content;
	}

	/** The mutable half. Writing through this is the only thing that can dirty a region. */
	public RegionState state() {
		requireResident();
		return state;
	}

	public boolean isEvicted() {
		return evicted;
	}

	/** Called by the cache as it drops this entry, after any write-back has happened. */
	void evict() {
		evicted = true;
	}

	private void requireResident() {
		if (evicted) {
			throw new IllegalStateException("region " + pos + " was evicted; this handle is stale. "
					+ "Hold the RegionPos and ask the cache, never the region itself");
		}
	}
}
