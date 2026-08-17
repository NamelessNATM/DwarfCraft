package com.dwarfcraft.sim.sizing;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.Objects;
import java.util.OptionalInt;

/**
 * The two dials that shape the map: how far it goes and how full it is.
 *
 * <p><b>This is the half of {@link WorldSizing} the Skeleton persists,</b> and the split is
 * deliberate. Boundary and density are facts about the Skeleton — they decided which regions are
 * civilized, and the extent standing in the save is their result. Pre-history length is not: it is
 * the world's age, it is captured by {@code WorldAgeStorage} because every date in every record is
 * measured against it, and storing a second copy of it here would be two answers to "when did
 * history start" living in two files that can disagree.
 *
 * <p>So the Skeleton keeps the shape, {@code WorldAge} keeps the years, and anything that needs the
 * whole sizing — the estimate, the menu, {@code /dwarfcraft sizing} — puts them together with
 * {@link #over(int)}.
 */
public record WorldShape(WorldSize size, CivDensity density) {
	public static final MapCodec<WorldShape> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
			WorldSize.CODEC.fieldOf("size").forGetter(WorldShape::size),
			CivDensity.CODEC.fieldOf("density").forGetter(WorldShape::density))
			.apply(instance, WorldShape::new));

	/** What a world gets when nobody touches a dial. */
	public static final WorldShape DEFAULT = new WorldShape(WorldSize.DEFAULT, CivDensity.DEFAULT);

	public WorldShape {
		Objects.requireNonNull(size, "size");
		Objects.requireNonNull(density, "density");
	}

	/**
	 * The shape a world created before the sizing menu existed must have had.
	 *
	 * <p>Those worlds drew a radius between 4 and 8 from the seed and used what is now the Normal
	 * thinning curve, so the density is known exactly and the size is the smallest step of the
	 * ladder that covers the radius the save records. The reconstruction is only ever used to
	 * describe an existing world — the extent in the save is what that world actually has, and
	 * nothing regenerates from this.
	 */
	public static WorldShape reconstructed(int radiusRegions) {
		for (WorldSize size : WorldSize.values()) {
			if (size.radiusRegions() >= radiusRegions) {
				return new WorldShape(size, CivDensity.NORMAL);
			}
		}

		return new WorldShape(WorldSize.LARGE, CivDensity.NORMAL);
	}

	/**
	 * This shape, over {@code preHistoryYears} of history: the full sizing.
	 *
	 * <p><b>With the civilization dial derived, because a founded world does not record what it was
	 * asked for.</b> The Skeleton persists this shape and the count is not on it: once civilizations
	 * are placed, the roster is the record of how many there are, and a stored request beside it
	 * would be a second answer that can disagree. Until placement exists (§S3.2) the count a
	 * described world reports is therefore the one its size implies, which is what
	 * {@code /dwarfcraft sizing} says out loud.
	 */
	public WorldSizing over(int preHistoryYears) {
		return new WorldSizing(size, density, preHistoryYears, OptionalInt.empty());
	}

	@Override
	public String toString() {
		return size.getSerializedName() + "/" + density.getSerializedName();
	}
}
