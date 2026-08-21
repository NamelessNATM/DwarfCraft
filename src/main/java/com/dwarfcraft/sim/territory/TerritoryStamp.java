package com.dwarfcraft.sim.territory;

import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.region.RegionNeighbourhood;
import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.skeleton.CivilizedExtent;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * What a civilization claims, stamped around a site the moment that site exists (§S3.4, §59.11).
 *
 * <h2>Two stamps, and they are different shapes</h2>
 *
 * <p>§59.11's founding epilogue is two calls and not one:
 *
 * <pre>
 * site = allocate(...)
 * influence_disc(entity, site.pos, radius)
 * territory_tile(entity, site.pos)
 * </pre>
 *
 * <p>The disc reaches {@link #RADIUS_REGIONS} in every direction; the tile is the site's own ground
 * and nothing else. <b>That difference is the whole reason both are stored.</b> §S3.4.3 declined to
 * build the influence index while there was one stamp per civilization at one radius — two indexes
 * holding byte-identical content on every world, forever, where a test of the second could only
 * assert that it equals the first. It named the condition that would make it a store: something
 * writing one without the other. A disc and a tile stamped from the same position are that
 * condition, so the index lands here rather than being reserved again.
 *
 * <p>They answer different questions and neither substitutes for the other. <b>Influence is reach</b>
 * — how far a civilization's presence is felt, far past anywhere it has built, and the number that
 * §S3.4.2 measured against DF's ladder. <b>Territory is ground held</b> — a region a civilization's
 * settlements actually stand on. A world reading the disc as ownership would hand a civilization
 * 169 regions it has never set foot in.
 *
 * <h2>The stamp is the caller's, immediately after the site exists</h2>
 *
 * <p>DF's allocator does not stamp: its full 12-call census contains neither the disc nor the tile,
 * and both live in the caller on every founding path — one straight-line block with no branch
 * between the allocation and the stamp (§59.11). {@link com.dwarfcraft.sim.site.SiteAllocator} is
 * the same seam here and guards the same absence, so this class is what a founding door calls with
 * the site it has just made in hand.
 *
 * <p><b>The caller is now stamping at a site, which is what D1 landed.</b> The seat stood in for it
 * while the year-1 pass founded no site a civilization owned; the pass secures one first now, so
 * {@link com.dwarfcraft.sim.history.CivFounder} reads the position off the {@code Site} record. The
 * stamp itself did not move — the seat is where that site stands. A stamp needs a site as a
 * <b>position</b> and nothing else about it — which is why the substitution costs the mechanism
 * nothing, where a site government's would have dropped it (§S3.4.1). The seat is where that
 * civilization's year-1 site will stand, so the stamp does not move when the site record arrives:
 * what changes is that the position is read off a {@code Site} instead of off a seat.
 *
 * <h2>The unit is a region, and the radius is a measurement</h2>
 *
 * <p>DF stamps world tiles; this stamps <b>regions</b>. What is lost is resolution and multiplicity
 * — one stamp per civilization rather than one per site, for as long as a civilization holds one
 * place — and neither is a step of the mechanism. The remaining sixteen call sites arrive as more
 * calls to {@link #of}, not as a different system.
 *
 * <h2>Clipped to the civilized extent</h2>
 *
 * <p>DF stamps into a full-map bitmap of a bounded map, and every tile it touches is part of the
 * world. Ours is not bounded: outside the Skeleton's extent there is ordinary Minecraft, with no
 * history, no settlements and no annual pass to read a claim (§S4.1). A claim out there would be
 * ownership of somewhere nothing owns anything, so both stamps are clipped — which also keeps the
 * store a bounded list of coordinates for the reason {@link CivilizedExtent} is one.
 *
 * <p>The clip is why a site near the frontier influences less than one in the interior. That is the
 * honest answer and not an edge case to smooth: there is less world there.
 */
public final class TerritoryStamp {
	/**
	 * How far influence reaches from a site, in regions, under the metric {@link
	 * RegionPos#distanceTo} uses — so the disc is the square of {@code (2r+1)^2} regions centred on
	 * the site, the same shape {@link CivilizedExtent} bounds itself with.
	 *
	 * <p><b>A measurement, not a port</b> (§S3.4). DF's 16 is in world tiles and 16 regions would be
	 * a claim 16 kilometres across; what ports is how much of its world a founding civilization's
	 * claim covers, and where that lands here had to be measured against our own ladder of world
	 * sizes — the AR15 pattern §S3.2.1a used for the civilization count.
	 *
	 * <p><b>This is also the neighbourhood-load distance, and the two must be one number.</b> A
	 * region's claim state depends on sites well outside it — up to this far out — so a region
	 * generated on demand has to see that neighbourhood before it can say who influences it
	 * (§59.11 D13). {@link RegionNeighbourhood#LOAD_DISTANCE_REGIONS} is defined as this constant
	 * rather than beside it: the two drifting apart would silently produce regions that missed a
	 * claim reaching into them, and nothing on either side would report it.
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
	 * What one site stamps: the disc it influences, and the region it holds.
	 *
	 * <p>Both clipped to the civilized world, so a site somehow founded outside it stamps nothing at
	 * all rather than claiming ground that has no history to claim.
	 *
	 * @param territory the site's own region, or nothing if that region is not civilized
	 * @param influence every civilized region within {@link #RADIUS_REGIONS} of it, the territory
	 *        region included
	 */
	public record Stamp(Set<RegionPos> territory, Set<RegionPos> influence) {
		public static final Stamp NOTHING = new Stamp(Set.of(), Set.of());

		public Stamp {
			territory = Set.copyOf(Objects.requireNonNull(territory, "territory"));
			influence = Set.copyOf(Objects.requireNonNull(influence, "influence"));

			if (!influence.containsAll(territory)) {
				throw new IllegalArgumentException("a site holding ground it does not influence; the "
						+ "disc is centred on the same position as the tile and contains it at every "
						+ "radius, so this is two stamps taken from two places");
			}
		}

		public boolean isEmpty() {
			return territory.isEmpty() && influence.isEmpty();
		}
	}

	/**
	 * The pair {@code site} stamps: the influence disc at {@link #RADIUS_REGIONS} around it, and the
	 * territory tile it stands on.
	 *
	 * <p>Deterministic and drawless. A stamp is a function of a position, a radius and the extent, so
	 * it is the same pair on every attempt, every load and every machine, and it takes nothing from
	 * the founding's random streams — a stamp that drew would move every civilization founded after
	 * it.
	 *
	 * <p>Iteration order is the extent's own reading order (x then z), so an unchanged claim always
	 * encodes to identical bytes.
	 */
	public static Stamp of(RegionPos site, CivilizedExtent extent) {
		Objects.requireNonNull(site, "site");
		Objects.requireNonNull(extent, "extent");

		return new Stamp(extent.contains(site) ? Set.of(site) : Set.of(), disc(site, extent));
	}

	/**
	 * The influence disc alone: everything within {@link #RADIUS_REGIONS} of {@code centre} that is
	 * inside the civilized world, including the centre itself.
	 */
	public static Set<RegionPos> disc(RegionPos centre, CivilizedExtent extent) {
		return disc(centre, RADIUS_REGIONS, extent);
	}

	/** {@link #disc(RegionPos, CivilizedExtent)} at an arbitrary radius, for the census. */
	public static Set<RegionPos> disc(RegionPos centre, int radiusRegions, CivilizedExtent extent) {
		Objects.requireNonNull(centre, "centre");
		Objects.requireNonNull(extent, "extent");

		if (radiusRegions < 0) {
			throw new IllegalArgumentException("an influence radius of " + radiusRegions
					+ " regions; influence reaches zero regions or more from its site");
		}

		Set<RegionPos> reached = new LinkedHashSet<>();

		for (int x = centre.x() - radiusRegions; x <= centre.x() + radiusRegions; x++) {
			for (int z = centre.z() - radiusRegions; z <= centre.z() + radiusRegions; z++) {
				RegionPos region = new RegionPos(x, z);

				if (extent.contains(region)) {
					reached.add(region);
				}
			}
		}

		return reached;
	}

	/**
	 * Both indexes, rebuilt from scratch out of the site list (D13).
	 *
	 * <p><b>This is the property the whole shape exists for.</b> Stamping is a pure function of
	 * {@code (site positions, radius, extent)} with no history in it, so what the incremental stamps
	 * built is always reproducible from the sites that are standing — and a divergence between the
	 * two means something wrote a claim with no site behind it, which is the only way this mechanism
	 * can go wrong. {@code TerritoryIsRecomputableFromTheSiteListTest} is that comparison.
	 *
	 * <p><b>Who holds a site is the caller's answer, not this one's.</b> The map is keyed by the
	 * civilization a site's ground is claimed for, which a live world derives from the link layer
	 * ({@code SiteLinks.holders}) and never from {@link com.dwarfcraft.sim.site.Site#maker}: a maker
	 * is provenance and stays true of a site its builders lost centuries ago (D12). Passing the
	 * positions rather than the sites is what keeps that decision outside this class.
	 */
	public static Territory rebuild(Map<CivId, ? extends Collection<RegionPos>> sites,
			CivilizedExtent extent) {
		Objects.requireNonNull(sites, "sites");
		Objects.requireNonNull(extent, "extent");

		Territory rebuilt = Territory.EMPTY;

		for (Map.Entry<CivId, ? extends Collection<RegionPos>> held : sites.entrySet()) {
			for (RegionPos site : held.getValue()) {
				rebuilt = rebuilt.with(held.getKey(), of(site, extent));
			}
		}

		return rebuilt;
	}

	/**
	 * What {@code region} would say about itself, computed from the sites near enough to reach it
	 * (D13).
	 *
	 * <p>The lazy half of {@link #rebuild}: a region being generated on demand asks who claims it
	 * without replaying history and without loading a world's worth of sites. What it needs is
	 * {@link RegionNeighbourhood#around}, which is the disc radius by definition — a site further out
	 * than that cannot reach this region, and one inside it can.
	 *
	 * <p>The returned record covers this region only. Rows for civilizations whose sites are nearby
	 * but whose reach stops short are absent rather than empty, the way {@link Territory} states an
	 * absence everywhere else.
	 */
	public static Territory rebuildAround(RegionPos region,
			Map<CivId, ? extends Collection<RegionPos>> sites, CivilizedExtent extent) {
		Objects.requireNonNull(region, "region");
		Objects.requireNonNull(sites, "sites");
		Objects.requireNonNull(extent, "extent");

		Territory rebuilt = Territory.EMPTY;

		for (Map.Entry<CivId, ? extends Collection<RegionPos>> held : sites.entrySet()) {
			for (RegionPos site : held.getValue()) {
				if (!RegionNeighbourhood.reaches(site, region)) {
					continue;
				}

				Stamp stamp = of(site, extent);

				rebuilt = rebuilt.with(held.getKey(), new Stamp(
						clipTo(region, stamp.territory()), clipTo(region, stamp.influence())));
			}
		}

		return rebuilt;
	}

	/** The one region, if the stamp reached it. What a per-region rebuild is allowed to say. */
	private static Set<RegionPos> clipTo(RegionPos region, Set<RegionPos> stamped) {
		return stamped.contains(region) ? Set.of(region) : Set.of();
	}
}
