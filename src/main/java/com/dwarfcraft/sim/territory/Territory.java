package com.dwarfcraft.sim.territory;

import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.SimIdCodecs;
import com.dwarfcraft.sim.region.RegionPos;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * What each civilization holds and how far each one reaches (§S3.4).
 *
 * <p>Two indexes of coarse coordinates per civilization — DF's pair of ownership and influence
 * bitmaps at the resolution the world tier has, where the coarse coordinate is the region
 * ({@link TerritoryStamp} says why the unit changed and why that is not the same as being blocked).
 *
 * <h2>Two indexes, because two stamps write different shapes</h2>
 *
 * <p><b>Territory is ground held</b> — the region a site stands on, one tile per site.
 * <b>Influence is reach</b> — the disc of {@link TerritoryStamp#RADIUS_REGIONS} around it, far past
 * anywhere anyone has built. §S3.4.3 held the second index back while the build had one stamp per
 * civilization at one radius, because the two would then have been byte-identical on every world
 * forever and a test of the second could only have asserted that it equals the first. It named the
 * condition that would make it a store — something writing one without the other — and §59.11's
 * disc-and-tile pair is that condition, so both ship.
 *
 * <p>They are asked separately everywhere. Nothing derives one from the other and nothing reads
 * whichever is nearest to hand: a reader that took the disc for ownership would hand a civilization
 * 169 regions it has never stood in, and one that took the tile for reach would say a civilization
 * with one settlement is felt nowhere but in it.
 *
 * <h2>Append-only, with no erase, and that is structural here</h2>
 *
 * <p>There is one mutator on this type and it unions. Nothing removes a region from either index,
 * and <b>no method exists that could</b> — DF's two bitmaps have no erase path at all either, and a
 * claim that could be dropped would be a border that could move, which is the growth-and-pressure
 * system §S3.4 says does not exist in DF and must not be invented here.
 *
 * <p>That also makes writing it idempotent: a founding that was interrupted and restarted stamps the
 * same regions over themselves and the record does not change, which is what {@code PreGeneration}
 * relies on for every other store it commits.
 *
 * <h2>Derived, and therefore rebuildable</h2>
 *
 * <p>Both indexes are a pure function of the site list (D13), and {@link TerritoryStamp#rebuild}
 * recomputes them from it. Nothing in this record is history: a row that cannot be rebuilt from the
 * sites that are standing is a row something wrote without a site behind it.
 *
 * <h2>Not the frontier</h2>
 *
 * <p>§S3.4's third store is the frontier — claimed regions having an unclaimed neighbour — and it is
 * <b>not here</b>. It is a function of this record with no input of its own, and DF stores it because
 * deriving it means sweeping a full-map bitmap; ours is a walk over a few hundred coordinates. See
 * {@link Frontier}.
 *
 * <p>Immutable. Every mutator returns a new record, and the holder that owns the save swaps it.
 */
public record Territory(List<Holding> holdings) {
	public static final Territory EMPTY = new Territory(List.of());

	public static final Codec<Territory> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Holding.CODEC.listOf().optionalFieldOf("holdings", List.of()).forGetter(Territory::holdings))
			.apply(instance, Territory::new));

	/**
	 * Frozen (§S6.5): the layout {@link TerritoryData#DATA_VERSION} 1 wrote, and the bytes on disk
	 * cannot change now.
	 *
	 * <p>Version 1 held one set per civilization under {@code regions}, and <b>what it held was the
	 * disc</b> — a radius-6 stamp around the seat, which is this build's influence index under its
	 * old name. So it reads as influence, and territory reads as empty: a v1 world founded no site a
	 * civilization holds, so there is no ground it owned and an absent set is the honest reading of
	 * one, exactly as an absent holding is of a civilization that claims nothing. The first save
	 * after the update writes v2 and the tiles arrive with the sites.
	 */
	static final Codec<Territory> V1_CODEC = RecordCodecBuilder.<Territory>create(instance -> instance.group(
			Holding.V1_CODEC.listOf().optionalFieldOf("holdings", List.of())
					.forGetter(Territory::holdings))
			.apply(instance, Territory::new));

	public Territory {
		holdings = List.copyOf(Objects.requireNonNull(holdings, "holdings"));
		rejectDuplicateHoldings(holdings);
	}

	/** What one civilization holds, or an absence — a civilization with no claim holds no record. */
	public Optional<Holding> of(CivId civ) {
		Objects.requireNonNull(civ, "civ");

		for (Holding holding : holdings) {
			if (holding.civ().equals(civ)) {
				return Optional.of(holding);
			}
		}

		return Optional.empty();
	}

	/** Whether {@code civ} holds {@code region} — whether one of its settlements stands there. */
	public boolean claims(CivId civ, RegionPos region) {
		return of(civ).map(holding -> holding.claims(region)).orElse(false);
	}

	/** Whether {@code region} is within {@code civ}'s reach, held or not. */
	public boolean influences(CivId civ, RegionPos region) {
		return of(civ).map(holding -> holding.influences(region)).orElse(false);
	}

	/**
	 * Every civilization holding {@code region}, in the order they were founded.
	 *
	 * <p><b>More than one is an ordinary answer</b>, and nothing resolves it. Claims overlap freely
	 * in DF — the stamp has no contest step and no exclusion test — so two civilizations that founded
	 * settlements in one region both hold it, and neither of them wins it (§S3.4).
	 */
	public List<CivId> claimants(RegionPos region) {
		Objects.requireNonNull(region, "region");
		List<CivId> claiming = new ArrayList<>();

		for (Holding holding : holdings) {
			if (holding.claims(region)) {
				claiming.add(holding.civ());
			}
		}

		return List.copyOf(claiming);
	}

	/** Every civilization reaching {@code region}, in the order they were founded. Overlap is normal. */
	public List<CivId> influencers(RegionPos region) {
		Objects.requireNonNull(region, "region");
		List<CivId> reaching = new ArrayList<>();

		for (Holding holding : holdings) {
			if (holding.influences(region)) {
				reaching.add(holding.civ());
			}
		}

		return List.copyOf(reaching);
	}

	/** How many regions are held by somebody. Overlap is counted once. */
	public int claimedRegions() {
		return union(true).size();
	}

	/** How many regions somebody reaches. Overlap is counted once. */
	public int influencedRegions() {
		return union(false).size();
	}

	/**
	 * This record with {@code stamp} added to what {@code civ} holds and reaches.
	 *
	 * <p>A union in both indexes, always: a civilization that already claims some of them keeps
	 * everything it had, and one with no record yet gets one. There is no counterpart to this method
	 * by design — see the class note.
	 */
	public Territory with(CivId civ, TerritoryStamp.Stamp stamp) {
		Objects.requireNonNull(civ, "civ");
		Objects.requireNonNull(stamp, "stamp");

		if (stamp.isEmpty() && of(civ).isEmpty()) {
			// A civilization that claims nothing is not a holding of nothing. Only reachable from a
			// site outside the civilized world, which the extent's own membership makes impossible —
			// but the record should not carry an empty row if it ever is.
			return this;
		}

		List<Holding> merged = new ArrayList<>(holdings.size() + 1);
		Set<RegionPos> territory = new LinkedHashSet<>(stamp.territory());
		Set<RegionPos> influence = new LinkedHashSet<>(stamp.influence());

		for (Holding holding : holdings) {
			if (holding.civ().equals(civ)) {
				territory.addAll(holding.territory());
				influence.addAll(holding.influence());
			} else {
				merged.add(holding);
			}
		}

		merged.add(new Holding(civ, territory, influence));
		return new Territory(merged);
	}

	public boolean isEmpty() {
		return holdings.isEmpty();
	}

	private Set<RegionPos> union(boolean held) {
		Set<RegionPos> regions = new HashSet<>();

		for (Holding holding : holdings) {
			regions.addAll(held ? holding.territory() : holding.influence());
		}

		return regions;
	}

	private static void rejectDuplicateHoldings(List<Holding> holdings) {
		Set<CivId> seen = new HashSet<>(holdings.size());

		for (Holding holding : holdings) {
			if (!seen.add(holding.civ())) {
				throw new IllegalArgumentException("civilization " + holding.civ().display()
						+ " holds two territories at once; a claim is one union and not two records "
						+ "that can disagree about what it covers");
			}
		}
	}

	/**
	 * One civilization's two claims.
	 *
	 * @param territory every region it holds — one per settlement of its own, and normally far fewer
	 *        than it reaches
	 * @param influence every region it reaches. Held as sets because the questions asked of them are
	 *        membership ones, and written as ordered lists because an unchanged claim must encode to
	 *        identical bytes on every save
	 */
	public record Holding(CivId civ, Set<RegionPos> territory, Set<RegionPos> influence) {
		private static final Codec<List<RegionPos>> REGIONS_CODEC =
				RegionPos.CODEC.listOf().validate(Holding::rejectDuplicates);

		public static final Codec<Holding> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				SimIdCodecs.CIV.fieldOf("civ").forGetter(Holding::civ),
				REGIONS_CODEC.fieldOf("territory").forGetter(Holding::orderedTerritory),
				REGIONS_CODEC.fieldOf("influence").forGetter(Holding::orderedInfluence))
				.apply(instance, (civ, territory, influence) ->
						new Holding(civ, Set.copyOf(territory), Set.copyOf(influence))));

		/** Frozen (§S6.5) — see {@link Territory#V1_CODEC} for why {@code regions} is the disc. */
		static final Codec<Holding> V1_CODEC = RecordCodecBuilder.create(instance -> instance.group(
				SimIdCodecs.CIV.fieldOf("civ").forGetter(Holding::civ),
				REGIONS_CODEC.fieldOf("regions").forGetter(Holding::orderedInfluence))
				.apply(instance, (civ, regions) -> new Holding(civ, Set.of(), Set.copyOf(regions))));

		public Holding {
			Objects.requireNonNull(civ, "civ");
			territory = Set.copyOf(Objects.requireNonNull(territory, "territory"));
			influence = Set.copyOf(Objects.requireNonNull(influence, "influence"));

			if (!influence.containsAll(territory)) {
				// Every stamp's disc contains its own tile and both indexes union, so a holding that
				// breaks this was not built by a stamp — a hand-edited save, or a second writer.
				throw new IllegalArgumentException("civilization " + civ.display() + " holds ground "
						+ "it does not reach; a site influences the region it stands in at every "
						+ "radius, so the two indexes were not stamped from the same sites");
			}
		}

		/** Whether one of this civilization's settlements stands in {@code region}. */
		public boolean claims(RegionPos region) {
			return territory.contains(Objects.requireNonNull(region, "region"));
		}

		/** Whether this civilization reaches {@code region}. */
		public boolean influences(RegionPos region) {
			return influence.contains(Objects.requireNonNull(region, "region"));
		}

		/** How many regions it holds. What it reaches is {@link #influence}. */
		public int size() {
			return territory.size();
		}

		/** Every held region, ordered, so an unchanged claim always encodes to identical bytes. */
		public List<RegionPos> orderedTerritory() {
			return ordered(territory);
		}

		/** Every reached region, ordered, for the reason {@link #orderedTerritory} is. */
		public List<RegionPos> orderedInfluence() {
			return ordered(influence);
		}

		private static List<RegionPos> ordered(Set<RegionPos> regions) {
			List<RegionPos> claimed = new ArrayList<>(regions);
			claimed.sort(Comparator.comparingInt(RegionPos::x).thenComparingInt(RegionPos::z));
			return List.copyOf(claimed);
		}

		/**
		 * A save listing one region twice says nothing in particular, but it is evidence the writer or
		 * the editor was wrong, and the set would silently swallow it.
		 */
		private static DataResult<List<RegionPos>> rejectDuplicates(List<RegionPos> regions) {
			Set<RegionPos> seen = new HashSet<>(regions.size());

			for (RegionPos region : regions) {
				if (!seen.add(region)) {
					return DataResult.error(() -> "duplicate claimed region " + region);
				}
			}

			return DataResult.success(regions);
		}
	}
}
