package com.dwarfcraft.sim.skeleton;

import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.save.SaveFormat;
import com.dwarfcraft.sim.sizing.WorldShape;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.Objects;

/**
 * The world's founding record: generated once at world creation, read by every region, mutated by
 * nothing (§S4, §S4.1).
 *
 * <p><b>Immutability is structural, not a convention.</b> This is a record, every type reachable
 * from it is a record, and every collection it holds is copied into an unmodifiable one at
 * construction. There is no setter, no builder held past construction, and no accessor handing out
 * something a caller could write into. A region-tier system cannot mutate the Skeleton because
 * there is no method that would do it — the read-only direction in §S4.1 is enforced by the type,
 * so it cannot rot into a discipline nobody remembers.
 *
 * <p>The mutable holder that binds this to the save ({@code SkeletonData}) is package-private for
 * the same reason: outside this package the class is not nameable, so the only Skeleton anything
 * can obtain is this immutable value, handed out by {@link SkeletonStorage#get}.
 *
 * <p><b>Persisted rather than re-derived,</b> although it is a pure function of the world seed. The
 * dividing rule (§S6.1) is referenceability, and history points at the Skeleton; re-deriving it
 * would mean that changing the generator in a later build silently rewrites facts that existing
 * figures, sites and claims already reference. It is generated once and then read, forever
 * (§S5.4).
 */
public record Skeleton(long worldSeed, WorldShape shape, CivilizedExtent extent) {
	public static final int DATA_VERSION = 2;

	/**
	 * Frozen, forever: the layout worlds created before the sizing menu existed are stored in.
	 *
	 * <p>Those worlds drew their radius from the seed and had no dials to record. The shape is
	 * reconstructed from the radius they did record ({@link WorldShape#reconstructed}), which is a
	 * description of a world that already exists rather than a decision about one — the extent in
	 * the file is untouched, so the world keeps exactly the civilization it was founded with.
	 */
	private static final MapCodec<Skeleton> V1 = RecordCodecBuilder.mapCodec(instance -> instance.group(
			Codec.LONG.fieldOf("worldSeed").forGetter(Skeleton::worldSeed),
			CivilizedExtent.CODEC.fieldOf("extent").forGetter(Skeleton::extent))
			.apply(instance, (seed, extent) ->
					new Skeleton(seed, WorldShape.reconstructed(extent.radiusRegions()), extent)));

	private static final MapCodec<Skeleton> V2 = RecordCodecBuilder.mapCodec(instance -> instance.group(
			Codec.LONG.fieldOf("worldSeed").forGetter(Skeleton::worldSeed),
			WorldShape.CODEC.fieldOf("shape").forGetter(Skeleton::shape),
			CivilizedExtent.CODEC.fieldOf("extent").forGetter(Skeleton::extent))
			.apply(instance, Skeleton::new));

	public static final SaveFormat<Skeleton> FORMAT = SaveFormat.writing(DATA_VERSION, V2)
			.alsoReading(1, V1)
			.build();

	public static final Codec<Skeleton> CODEC = FORMAT.codec();

	public Skeleton {
		Objects.requireNonNull(shape, "shape");
		Objects.requireNonNull(extent, "extent");
	}

	/** Whether {@code region} has history to read, or is ordinary Minecraft. */
	public boolean isCivilized(RegionPos region) {
		return extent.contains(region);
	}
}
