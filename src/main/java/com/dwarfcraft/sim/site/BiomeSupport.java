package com.dwarfcraft.sim.site;

import com.mojang.serialization.Codec;

import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * How much a template's civilizations want each biome: DF's {@code biome_support}, a weight and
 * never a filter (§59.2).
 *
 * <h2>A type of its own because the adjacency is the trap</h2>
 *
 * <p>DF lays {@code biome_support[51]} immediately beside {@code start_biome[51]} and
 * {@code settlement_biome[51]}, and the three are read for opposite purposes: this one adds to a
 * tile's score, the other two reject a tile outright. <b>A weight read as a filter founds nothing
 * and a filter read as a weight founds everywhere</b>, and both are silent. So the weight table
 * gets a class and the filters stay lists of ids — the two cannot be passed for each other, which
 * is the trap closed by the type system rather than by a comment on the field.
 *
 * <p><b>An absent biome is weight zero, and that is not the filters' empty.</b> A table naming
 * nothing pulls a civilization nowhere in particular, which leaves every candidate tied and the
 * tie-break to decide — a legal, uniform world. A <em>filter</em> naming nothing rejects everywhere
 * and founds nobody. The two blanks look identical in a file and mean opposite things, which is why
 * {@link SiteShaping} requires every one of them to be written out (F1.4).
 *
 * <p>Ids are sorted, for the reason every other table in the mod sorts them: the block is walked to
 * build player-facing output, and a hash-ordered walk would name a different biome first on a
 * different JVM.
 *
 * <p><b>Nothing here is resolved against the biome registry.</b> A weight is a datapack statement
 * about a biome id, and the registry it names lives on a level rather than in a reload listener —
 * the same reason an ethic stance is a raw token here and a resolved one at the dereference. A
 * shipped biome id that does not exist is caught in tests, where both tables are in hand at once.
 */
public final class BiomeSupport {
	/** A table that names no biome: no pull anywhere, which is a flat world rather than no world. */
	public static final BiomeSupport FLAT = new BiomeSupport(Map.of());

	public static final Codec<BiomeSupport> CODEC =
			Codec.unboundedMap(Identifier.CODEC, Codec.INT).xmap(BiomeSupport::of,
					BiomeSupport::asMap);

	private final Map<Identifier, Integer> weights;
	private final List<Identifier> biomes;

	private BiomeSupport(Map<Identifier, Integer> weights) {
		this.weights = Map.copyOf(weights);

		List<Identifier> sorted = new ArrayList<>(this.weights.keySet());
		sorted.sort(null);
		this.biomes = List.copyOf(sorted);
	}

	public static BiomeSupport of(Map<Identifier, Integer> weights) {
		Objects.requireNonNull(weights, "weights");

		for (Map.Entry<Identifier, Integer> weight : weights.entrySet()) {
			if (weight.getValue() < 0) {
				throw new IllegalArgumentException("a template supports " + weight.getKey() + " at "
						+ weight.getValue() + "; support is a term added to a tile's score and a "
						+ "negative one is a penalty nothing in DF's scoring writes. A biome a "
						+ "people will not found in is left out of the founding filter, which is the "
						+ "field that says no");
			}
		}

		return weights.isEmpty() ? FLAT : new BiomeSupport(weights);
	}

	/**
	 * What {@code biome} is worth to a civilization of this template, zero if the table says nothing.
	 *
	 * <p>Total rather than optional: absence and zero are the same statement here — DF's array is 51
	 * int32s defaulting to zero, and a tile whose biome carries no weight still scores its other
	 * terms. That is the opposite of {@link SiteShaping#canFoundIn}, where absence is a refusal.
	 */
	public int weight(Identifier biome) {
		return weights.getOrDefault(Objects.requireNonNull(biome, "biome"), 0);
	}

	/** Every biome this table names, sorted. */
	public List<Identifier> biomes() {
		return biomes;
	}

	public int size() {
		return biomes.size();
	}

	public boolean isEmpty() {
		return biomes.isEmpty();
	}

	/** For the codec's encoding direction only. */
	private Map<Identifier, Integer> asMap() {
		return weights;
	}

	@Override
	public boolean equals(Object other) {
		return other instanceof BiomeSupport support && weights.equals(support.weights);
	}

	@Override
	public int hashCode() {
		return weights.hashCode();
	}

	@Override
	public String toString() {
		return "BiomeSupport[" + biomes.size() + " biomes]";
	}
}
