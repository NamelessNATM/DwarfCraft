package com.dwarfcraft.sim.value;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;

import net.minecraft.resources.Identifier;

import java.util.Objects;

/**
 * One abstraction an individual can care about — LAW, LOYALTY, TRUTH (§E1.2).
 *
 * <p>A name and nothing else, for the same reason a {@link com.dwarfcraft.sim.ethics.EthicTrigger}
 * is: what varies is the strength a given figure holds it at, and strength belongs to the profile
 * that holds it, not to the type everyone shares. The range strengths run on is a tuning constant
 * (§E9.3) and will land with the values chain (§E4), not here.
 *
 * <p>Value types are keyed by abstractions and ethic triggers by acts, and the two key spaces are
 * disjoint (§E1.2). That is enforced at load, not assumed: see {@code EthicsLoader}.
 */
public record ValueType(Identifier id) {
	public ValueType {
		Objects.requireNonNull(id, "id");
	}

	/** The codec for the file declaring {@code id}. The id is the filename, never the body. */
	public static Codec<ValueType> codec(Identifier id) {
		return MapCodec.unit(new ValueType(id)).codec();
	}

	/** For tooltips and command output (legibility). */
	public String translationKey() {
		return "dwarfcraft.value_type." + id.getNamespace() + "." + id.getPath();
	}

	@Override
	public String toString() {
		return id.toString();
	}
}
