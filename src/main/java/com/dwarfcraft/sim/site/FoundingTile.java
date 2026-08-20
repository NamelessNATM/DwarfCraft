package com.dwarfcraft.sim.site;

import com.dwarfcraft.sim.region.RegionPos;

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
 * <p><b>Who produces one is the tile selector's business, not this record's.</b> Until the selector
 * lands, callers state the tile they mean. A tile that was never scored is still a legal tile to
 * found on — the score is how a candidate is chosen, never what makes it valid.
 *
 * @param position where the site stands, at the granularity the world tier names places:
 *        {@link RegionPos} is our world tile, the same unit a civilization's seat is in
 * @param mountain whether this tile is mountainous. Read by exactly one branch of the allocator and
 *        by nothing else — it is what turns a mountain hall into a hall dug into a mountain rather
 *        than one standing beside it (§59.4, §59.9)
 */
public record FoundingTile(RegionPos position, boolean mountain) {
	public FoundingTile {
		Objects.requireNonNull(position, "position");
	}
}
