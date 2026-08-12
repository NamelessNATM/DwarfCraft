package com.dwarfcraft.sim.claim;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;

import java.util.Objects;

/**
 * A spot in the world: which dimension, and where in it.
 *
 * <p>Deliberately not {@code GlobalPos}, which is the same two fields. That class's codec is built
 * on {@code Level}'s, so touching it initialises {@code Level} — and through it the particle,
 * block and item registries — meaning anything that could hold a location claim would drag a full
 * game bootstrap behind it, including the save-format tests that exist precisely to run without
 * one. The dimension is stored as its {@link Identifier} for the same reason a figure's death
 * place is (§S2.1): it is a reference, and a dimension that no longer exists is a claim about a
 * place nobody can go, not a load error.
 */
public record Place(Identifier dimension, BlockPos pos) {
	public static final Codec<Place> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Identifier.CODEC.fieldOf("dimension").forGetter(Place::dimension),
			BlockPos.CODEC.fieldOf("pos").forGetter(Place::pos))
			.apply(instance, Place::new));

	public Place {
		Objects.requireNonNull(dimension, "dimension");
		Objects.requireNonNull(pos, "pos");
	}

	@Override
	public String toString() {
		return dimension + " " + pos.toShortString();
	}
}
