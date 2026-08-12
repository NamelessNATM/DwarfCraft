package com.dwarfcraft.sim.skeleton;

import com.mojang.serialization.Codec;

import net.minecraft.world.level.saveddata.SavedData;

import java.util.Objects;

/**
 * The save binding for one {@link Skeleton}. Deliberately package-private.
 *
 * <p>{@link SavedData} is mutable by inheritance — it carries a dirty flag and vanilla's storage
 * expects to be able to set it — so this class is the one mutable thing in the skeleton package,
 * and it is not nameable from outside it. {@link SkeletonStorage} hands out the immutable
 * {@link Skeleton} and nothing else, which is what makes region-tier mutation impossible rather
 * than merely discouraged (§S4.1): there is no reference to reach and no method to call.
 *
 * <p>The skeleton field is final. Replacing a world's skeleton after creation is not an operation
 * this class supports, because it is not an operation the design has (§S4).
 */
final class SkeletonData extends SavedData {
	static final Codec<SkeletonData> CODEC = Skeleton.CODEC.xmap(SkeletonData::new, SkeletonData::skeleton);

	private final Skeleton skeleton;

	SkeletonData(Skeleton skeleton) {
		this.skeleton = Objects.requireNonNull(skeleton, "skeleton");
	}

	Skeleton skeleton() {
		return skeleton;
	}
}
