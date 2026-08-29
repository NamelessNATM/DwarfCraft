package com.dwarfcraft.sim.site;

import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.region.TilePos;

import java.util.Objects;

/**
 * The ground a site is founded on, as the allocator sees it (§59.2, §59.4).
 *
 * <p><b>This is the allocator's whole view of terrain, and that is the point.</b> §59.4's split is
 * that a site's identity comes from its founder and its elaboration from its tile, which only holds
 * if the elaborating half cannot reach past what it was handed. So the tile arrives as a value: the
 * allocator asks it two questions, and there is no third one it could ask by adding a lookup.
 *
 * <p><b>Two fields because DF's allocator reads two things.</b> Its 920 bytes take the tile's
 * position and, for a mountain hall, whether the tile is a mountain — and nothing else. Everything
 * below embark-tile resolution belongs to realisation, and the selector that scores candidates
 * reads a heightmap sample and a river-presence query and stops there (§59.3). A field added here
 * for a rule that is really a selection rule is how that boundary erodes.
 *
 * <p><b>{@link TileSelector} produces one, and as of F2.3 nothing else does.</b> A record built by
 * hand is a tile somebody stated rather than scored, which tests do and no founding path does. A
 * tile that was never scored is still a legal tile to found on — the score is how a candidate is
 * chosen, never what makes it valid.
 *
 * <h2>A tile, and a region the save records instead</h2>
 *
 * <p><b>This is finer than what a site stores, and the gap is deliberate.</b> {@link
 * com.dwarfcraft.sim.site.Site#position()} is a {@link RegionPos} — the world tier names places by
 * region and every reader of a site, from territory to region generation, is keyed that way. The
 * selector picks a tile inside the region and the site goes down at {@link #region()}, so the finer
 * position is a founding-time fact rather than a persisted one.
 *
 * <p>It is not therefore decorative. It decides {@link #mountain} — which is now the chosen tile's
 * own answer instead of its region's majority, so a hall on the one meadow in a range is no longer
 * dug into rock — and it is what {@code has_site} spaces two civilizations apart inside one crowded
 * region. What a persisted tile position would buy is site realisation, which is where a settlement
 * needs a block to stand on, and that is the pass that should pay for the save migration.
 *
 * @param position which tile the site stands on, in the one grid the region survey also counts
 *        (§59.2)
 * @param mountain whether <em>this tile</em> is mountainous. Read by exactly one branch of the
 *        allocator and by nothing else — it is what turns a mountain hall into a hall dug into a
 *        mountain rather than one standing beside it (§59.4, §59.9)
 */
public record FoundingTile(TilePos position, boolean mountain) {
	public FoundingTile {
		Objects.requireNonNull(position, "position");
	}

	/** The region this tile is in: where the site is recorded, and what region selection chose. */
	public RegionPos region() {
		return position.region();
	}
}
