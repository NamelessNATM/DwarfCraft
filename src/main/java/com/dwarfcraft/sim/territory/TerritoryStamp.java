package com.dwarfcraft.sim.territory;

import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.skeleton.CivilizedExtent;

import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

/**
 * What a civilization claims, stamped once around where it was founded (§S3.4).
 *
 * <h2>The stamp is around a seat, and that is a substitution rather than a deferral</h2>
 *
 * <p>§S3.4's mechanism is a stamp per founded site, and this build founds no site a civilization
 * owns (§S3.3.0a) — the same absence that put §S3.5 out of reach. It does not put this out of reach,
 * and the difference is what the missing site would have been used <em>for</em>. A site government
 * takes a site as its <b>object</b>: it governs one, its mint is atomic with founding one, and its
 * offices are conditional on that one's type — so a proxy standing in for the site drops the
 * mechanic. A stamp takes a site as a <b>position</b>: it needs somewhere to be centred and nothing
 * else about it. A civilization has such a position from year 1, exclusively and for keeps, and it is
 * its seat.
 *
 * <p>So the unit changes and the mechanism does not. DF stamps world tiles around a site; this
 * stamps <b>regions</b> around a seat, at a radius measured in regions ({@link #RADIUS_REGIONS}).
 * What is lost is resolution and multiplicity — one stamp per civilization rather than one per site,
 * for as long as a civilization holds one place — and neither is a step of the mechanism. The
 * seventeenth call site arrives with the pass that founds civ-owned sites, and it arrives as more
 * calls to this, not as a different system.
 *
 * <p><b>What this must not be read as.</b> Entry 7's decoupled claim layer is still falsified: this
 * is computed purely from where the civilization is, exactly as DF's is, and there is no per-region
 * ownership fact that was not put there by a stamp. It is also not an assertion about the settlements
 * standing inside the claim — those are drawn from the global race table and descend from nobody
 * (§S3.3.0a). A claimed region is a region a civilization claims, and that is the whole of it.
 *
 * <h2>Clipped to the civilized extent</h2>
 *
 * <p>DF stamps into a full-map bitmap of a bounded map, and every tile it touches is part of the
 * world. Ours is not bounded: outside the Skeleton's extent there is ordinary Minecraft, with no
 * history, no settlements and no annual pass to read a claim (§S4.1). A claim out there would be
 * ownership of somewhere nothing owns anything, so the stamp is clipped — which also keeps the store
 * a bounded list of coordinates for the reason {@link CivilizedExtent} is one.
 *
 * <p>The clip is why a seat near the frontier claims less than one in the interior. That is the
 * honest answer and not an edge case to smooth: there is less world there.
 */
public final class TerritoryStamp {
	/**
	 * How far a claim reaches from a seat, in regions, under the metric {@link
	 * RegionPos#distanceTo} uses — so the claim is the square of {@code (2r+1)^2} regions centred on
	 * the seat, the same shape {@link CivilizedExtent} bounds itself with.
	 *
	 * <p><b>A measurement, not a port</b> (§S3.4). DF's 16 is in world tiles and 16 regions would be
	 * a claim 16 kilometres across; what ports is how much of its world a civilization's founding
	 * claim covers, and where that lands here had to be measured against our own ladder of world
	 * sizes — the AR15 pattern §S3.2.1a used for the civilization count.
	 *
	 * <p>{@code TerritoryRadiusTest} derives it again from the checked-in census on every build and
	 * fails when this number stops being the one the derivation picks; {@code
	 * TerritoryRadiusCensusTest} is what reports the ladder it lands on. The derivation, in one line:
	 * a founding civilization's claim covers about 2.6 times the map area per civilization at the
	 * middle rung of DF's menu, and six regions is what puts the middle rung of ours at the same
	 * ratio.
	 */
	public static final int RADIUS_REGIONS = 6;

	private TerritoryStamp() {
	}

	/**
	 * The regions {@code seat} claims: everything within {@link #RADIUS_REGIONS} of it that is inside
	 * the civilized world, including the seat itself.
	 *
	 * <p>Deterministic and drawless. A claim is a function of a seat, a radius and the extent, so it
	 * is the same set on every attempt, every load and every machine, and it takes nothing from the
	 * founding's random streams — a stamp that drew would move every civilization founded after it.
	 *
	 * <p>Iteration order is the extent's own reading order (x then z), so an unchanged claim always
	 * encodes to identical bytes.
	 */
	public static Set<RegionPos> around(RegionPos seat, CivilizedExtent extent) {
		return around(seat, RADIUS_REGIONS, extent);
	}

	/** {@link #around(RegionPos, CivilizedExtent)} at an arbitrary radius, for the census. */
	public static Set<RegionPos> around(RegionPos seat, int radiusRegions, CivilizedExtent extent) {
		Objects.requireNonNull(seat, "seat");
		Objects.requireNonNull(extent, "extent");

		if (radiusRegions < 0) {
			throw new IllegalArgumentException("a territory radius of " + radiusRegions
					+ " regions; a claim reaches zero regions or more from its seat");
		}

		Set<RegionPos> claimed = new LinkedHashSet<>();

		for (int x = seat.x() - radiusRegions; x <= seat.x() + radiusRegions; x++) {
			for (int z = seat.z() - radiusRegions; z <= seat.z() + radiusRegions; z++) {
				RegionPos region = new RegionPos(x, z);

				if (extent.contains(region)) {
					claimed.add(region);
				}
			}
		}

		return claimed;
	}
}
