package com.dwarfcraft.sim.gene;

import com.mojang.serialization.Codec;

import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * The traits one race declares, keyed by trait id (§6.1, §D1).
 *
 * <p><b>An empty table is not a field nothing reads. It is a table with no rows.</b> Shape traits
 * ship the mechanism and no data — they need model variants or a scaling rig per race, and neither
 * exists — so every shipped race declares nothing here and the mixer runs over zero traits. The day
 * the art lands, a trait is a row in a JSON file and no Java changes.
 *
 * <p>Ids are sorted, for the reason every other table in the mod sorts them: a child's genes are
 * derived by walking this table, and a hash-ordered walk would give the same parents a different
 * child on a different JVM.
 *
 * <p>A trait id is not checked against anything, and there is nothing to check it against: the
 * consumer of a trait — a render layer tinting an overlay, a model variant picker — reads the id it
 * knows and ignores the rest. A race declaring a trait no renderer consumes has declared a number
 * that is inherited and not yet shown, which is the state every trait passes through while its art
 * is being drawn.
 */
public final class Traits {
	/** No traits: what every shipped race declares today, and a legal thing to declare. */
	public static final Traits EMPTY = new Traits(Map.of());

	public static final Codec<Traits> CODEC =
			Codec.unboundedMap(Identifier.CODEC, Trait.CODEC).xmap(Traits::of, Traits::asMap);

	private final Map<Identifier, Trait> byId;
	private final List<Identifier> ids;

	private Traits(Map<Identifier, Trait> byId) {
		this.byId = Map.copyOf(byId);

		List<Identifier> sorted = new ArrayList<>(this.byId.keySet());
		sorted.sort(null);
		this.ids = List.copyOf(sorted);
	}

	public static Traits of(Map<Identifier, Trait> byId) {
		Objects.requireNonNull(byId, "byId");
		return byId.isEmpty() ? EMPTY : new Traits(byId);
	}

	/**
	 * The trait declared under {@code id}, or empty. Absent is an ordinary answer: a race that does
	 * not declare hair colour is a race whose hair colour nothing inherits, not an error — the
	 * table is per people, and peoples differ in what they have.
	 */
	public Optional<Trait> get(Identifier id) {
		return Optional.ofNullable(byId.get(Objects.requireNonNull(id, "id")));
	}

	/** Every declared trait id, sorted. The order a child's genes are derived in. */
	public List<Identifier> ids() {
		return ids;
	}

	public int size() {
		return ids.size();
	}

	public boolean isEmpty() {
		return ids.isEmpty();
	}

	/** For the codec's encoding direction only. */
	private Map<Identifier, Trait> asMap() {
		return byId;
	}

	@Override
	public boolean equals(Object other) {
		return other instanceof Traits traits && byId.equals(traits.byId);
	}

	@Override
	public int hashCode() {
		return byId.hashCode();
	}

	@Override
	public String toString() {
		return "Traits" + ids;
	}
}
