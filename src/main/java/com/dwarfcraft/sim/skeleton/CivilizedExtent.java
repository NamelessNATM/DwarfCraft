package com.dwarfcraft.sim.skeleton;

import com.dwarfcraft.sim.region.RegionPos;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Which regions are inside the civilized world.
 *
 * <p>This is the extent of the Skeleton tier (§S4): the regions history was generated for. A region
 * outside it is ordinary Minecraft — terrain, ore and vanilla structures, with no settlements, no
 * figures and no annual passes to owe. That question has to be answerable without loading anything,
 * which is why it is a resident set of coordinates rather than a per-region flag.
 *
 * <p>Deeply immutable, like everything reachable from {@link Skeleton}: the set is copied on
 * construction and the copy is unmodifiable, so a region-tier caller holding this has nothing it
 * could mutate even by accident (§S4.1).
 *
 * <p>Contiguity is not promised. Civilization thins towards the frontier and leaves gaps, and an
 * isolated pocket beyond the sprawl is a legitimate world rather than a generation defect.
 */
public record CivilizedExtent(int radiusRegions, Set<RegionPos> civilized) {
	/**
	 * Hard bound on the radius, in regions, measured from the origin region. At the default region
	 * size this is a civilized world about 32,000 blocks across — the bound exists so the extent
	 * stays a bounded list of coordinates in the save rather than growing with the world border.
	 *
	 * <p>It is deliberately the same number as {@link com.dwarfcraft.sim.sizing.WorldSize#LARGE}'s
	 * radius, which is itself derived from §S7.1b's 200-player reference point of roughly 1,400
	 * sites. The largest world the menu offers is the largest world this can encode, so there is no
	 * sizing a player can ask for that the save then refuses. Raising one without the other is how
	 * a menu comes to promise a world that will not load.
	 */
	public static final int MAX_RADIUS_REGIONS = 31;

	private static final Codec<List<RegionPos>> MEMBERS_CODEC =
			RegionPos.CODEC.listOf().validate(CivilizedExtent::rejectDuplicates);

	public static final Codec<CivilizedExtent> CODEC = RecordCodecBuilder.<CivilizedExtent>create(instance -> instance.group(
			Codec.INT.fieldOf("radiusRegions").forGetter(CivilizedExtent::radiusRegions),
			MEMBERS_CODEC.fieldOf("civilized").forGetter(CivilizedExtent::ordered))
			.apply(instance, (radius, members) -> new CivilizedExtent(radius, Set.copyOf(members))))
			.validate(CivilizedExtent::validate);

	public CivilizedExtent {
		Objects.requireNonNull(civilized, "civilized");
		civilized = Set.copyOf(civilized);
	}

	/** Whether {@code region} is inside the civilized world and therefore has history to read. */
	public boolean contains(RegionPos region) {
		return civilized.contains(Objects.requireNonNull(region, "region"));
	}

	/** How many regions the Skeleton covers. */
	public int size() {
		return civilized.size();
	}

	/** Every civilized region, ordered, so an unchanged extent always encodes to identical bytes. */
	public List<RegionPos> ordered() {
		List<RegionPos> members = new ArrayList<>(civilized);
		members.sort(Comparator.comparingInt(RegionPos::x).thenComparingInt(RegionPos::z));
		return List.copyOf(members);
	}

	/**
	 * What a hand-edited or half-written save could get wrong. A member outside the radius would
	 * make the radius a lie for anything using it as a cheap bounds pre-check, and an extent that
	 * excludes the origin would put world spawn outside history without anything saying so.
	 */
	private static DataResult<CivilizedExtent> validate(CivilizedExtent extent) {
		if (extent.radiusRegions() < 0 || extent.radiusRegions() > MAX_RADIUS_REGIONS) {
			return DataResult.error(() -> "civilized radius " + extent.radiusRegions()
					+ " is outside 0.." + MAX_RADIUS_REGIONS);
		}

		if (!extent.contains(new RegionPos(0, 0))) {
			return DataResult.error(() -> "the origin region is outside the civilized extent; "
					+ "world spawn would sit in a world with no history");
		}

		for (RegionPos region : extent.civilized()) {
			if (region.distanceTo(new RegionPos(0, 0)) > extent.radiusRegions()) {
				return DataResult.error(() -> "civilized region " + region + " lies outside the "
						+ "declared radius of " + extent.radiusRegions());
			}
		}

		return DataResult.success(extent);
	}

	/**
	 * A save listing one region twice is ambiguous about nothing in particular, but it is evidence
	 * the writer or the editor was wrong, and the set would silently swallow it.
	 */
	private static DataResult<List<RegionPos>> rejectDuplicates(List<RegionPos> members) {
		Set<RegionPos> seen = new HashSet<>(members.size());

		for (RegionPos region : members) {
			if (!seen.add(region)) {
				return DataResult.error(() -> "duplicate civilized region " + region);
			}
		}

		return DataResult.success(members);
	}
}
