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
 * Which regions each civilization claims (§S3.4).
 *
 * <p>An index of coarse coordinates per civilization — DF's ownership bitmap at the resolution the
 * world tier has, where the coarse coordinate is the region ({@link TerritoryStamp} says why the
 * unit changed and why that is not the same as being blocked).
 *
 * <h2>Append-only, with no erase, and that is structural here</h2>
 *
 * <p>There is one mutator on this type and it unions. Nothing removes a region from a claim, and
 * <b>no method exists that could</b> — DF's ownership index is never erased either, and a claim that
 * could be dropped would be a border that could move, which is the growth-and-pressure system §S3.4
 * says does not exist in DF and must not be invented here.
 *
 * <p>That also makes writing it idempotent: a founding that was interrupted and restarted stamps the
 * same regions over themselves and the record does not change, which is what {@code PreGeneration}
 * relies on for every other store it commits.
 *
 * <h2>Not the frontier</h2>
 *
 * <p>§S3.4's third store is the frontier — claimed regions having an unclaimed neighbour — and it is
 * <b>not here</b>. It is a function of this record with no input of its own, and DF stores it because
 * deriving it means sweeping a full-map bitmap; ours would be a walk over a few hundred coordinates.
 * Which way that goes is T3.4's, and it is a smaller question than it was: the yearly re-test DF runs
 * exists to catch claims that grew since last year, and nothing in this build grows one.
 *
 * <h2>The second index is not built, and the reason is not that it was forgotten</h2>
 *
 * <p>DF holds two indexes at this resolution — {@code areas}, an influence bitmap, and {@code
 * territory}, an ownership one — and both are stamped by the same per-site pass at the same radius.
 * With one stamp per civilization the two would hold byte-identical content on every world, forever,
 * and a test of the second could only assert that it equals the first. It becomes a store the moment
 * something writes one without the other; nothing here can, and inventing a difference so that the
 * count of stores matches DF's would be design wearing research's clothes. Adding it later is
 * additive for the reason {@code incumbencies} was: an absent list reads as a world that claimed no
 * influence, which is what these saves are.
 *
 * <p>Immutable. Every mutator returns a new record, and the holder that owns the save swaps it.
 */
public record Territory(List<Holding> holdings) {
	public static final Territory EMPTY = new Territory(List.of());

	public static final Codec<Territory> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Holding.CODEC.listOf().optionalFieldOf("holdings", List.of()).forGetter(Territory::holdings))
			.apply(instance, Territory::new));

	public Territory {
		holdings = List.copyOf(Objects.requireNonNull(holdings, "holdings"));
		rejectDuplicateHoldings(holdings);
	}

	/** What one civilization claims, or an absence — a civilization with no claim holds no record. */
	public Optional<Holding> of(CivId civ) {
		Objects.requireNonNull(civ, "civ");

		for (Holding holding : holdings) {
			if (holding.civ().equals(civ)) {
				return Optional.of(holding);
			}
		}

		return Optional.empty();
	}

	/** Whether {@code civ} claims {@code region}. */
	public boolean claims(CivId civ, RegionPos region) {
		return of(civ).map(holding -> holding.claims(region)).orElse(false);
	}

	/**
	 * Every civilization claiming {@code region}, in the order they were founded.
	 *
	 * <p><b>More than one is an ordinary answer</b>, and nothing resolves it. Claims overlap freely
	 * in DF — the stamp has no contest step and no exclusion test — so two civilizations seated six
	 * regions apart both claim what is between them, and neither of them wins it (§S3.4).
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

	/** How many regions are claimed by somebody. Overlap is counted once. */
	public int claimedRegions() {
		Set<RegionPos> claimed = new HashSet<>();

		for (Holding holding : holdings) {
			claimed.addAll(holding.regions());
		}

		return claimed.size();
	}

	/**
	 * This record with {@code regions} added to what {@code civ} claims.
	 *
	 * <p>A union, always: a civilization that already claims some of them keeps everything it had, and
	 * one with no record yet gets one. There is no counterpart to this method by design — see the
	 * class note.
	 */
	public Territory with(CivId civ, Set<RegionPos> regions) {
		Objects.requireNonNull(civ, "civ");
		Objects.requireNonNull(regions, "regions");

		if (regions.isEmpty() && of(civ).isEmpty()) {
			// A civilization that claims nothing is not a holding of nothing. Only reachable from a
			// seat with no civilized region within the radius, which the extent's own membership
			// makes impossible — but the record should not carry an empty row if it ever is.
			return this;
		}

		List<Holding> merged = new ArrayList<>(holdings.size() + 1);
		Set<RegionPos> claimed = new LinkedHashSet<>(regions);

		for (Holding holding : holdings) {
			if (holding.civ().equals(civ)) {
				claimed.addAll(holding.regions());
			} else {
				merged.add(holding);
			}
		}

		merged.add(new Holding(civ, claimed));
		return new Territory(merged);
	}

	public boolean isEmpty() {
		return holdings.isEmpty();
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
	 * One civilization's claim.
	 *
	 * @param regions every region it claims. Held as a set because the questions asked of it are
	 *        membership ones, and written as an ordered list because an unchanged claim must encode
	 *        to identical bytes on every save
	 */
	public record Holding(CivId civ, Set<RegionPos> regions) {
		private static final Codec<List<RegionPos>> REGIONS_CODEC =
				RegionPos.CODEC.listOf().validate(Holding::rejectDuplicates);

		public static final Codec<Holding> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				SimIdCodecs.CIV.fieldOf("civ").forGetter(Holding::civ),
				REGIONS_CODEC.fieldOf("regions").forGetter(Holding::ordered))
				.apply(instance, (civ, regions) -> new Holding(civ, Set.copyOf(regions))));

		public Holding {
			Objects.requireNonNull(civ, "civ");
			regions = Set.copyOf(Objects.requireNonNull(regions, "regions"));
		}

		public boolean claims(RegionPos region) {
			return regions.contains(Objects.requireNonNull(region, "region"));
		}

		public int size() {
			return regions.size();
		}

		/** Every claimed region, ordered, so an unchanged claim always encodes to identical bytes. */
		public List<RegionPos> ordered() {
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
