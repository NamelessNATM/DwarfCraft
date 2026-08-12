package com.dwarfcraft.sim.value;

import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Every loaded value type. Immutable; a reload builds a new one rather than mutating this.
 *
 * <p>Deliberately not a sibling of {@link com.dwarfcraft.sim.ethics.Ethics} in anything but shape:
 * the two tables share a loader and nothing else, and no method here reads an ethic or is derived
 * from one (§E1). A convenience that computed a value strength from a stance would be the defect
 * §E1 names.
 *
 * <p>Ids are sorted for the same reason ethics' are: profile generation walks this list, and a
 * hash-ordered walk would give the same seed a different religion on a different JVM.
 *
 * <p>An empty table fails. Every tier of §E4's chain is a profile over the loaded types, so zero
 * types is not a world where nobody cares about anything — it is a chain with no slots, which
 * silently makes conversation's only consumer (§E8) produce nothing.
 */
public final class Values {
	private final Map<Identifier, ValueType> types;
	private final List<Identifier> ids;

	private Values(Map<Identifier, ValueType> types) {
		this.types = Map.copyOf(types);

		List<Identifier> sorted = new ArrayList<>(this.types.keySet());
		sorted.sort(null);
		this.ids = List.copyOf(sorted);
	}

	public static Values of(Map<Identifier, ValueType> types) {
		Objects.requireNonNull(types, "types");

		if (types.isEmpty()) {
			throw new IllegalArgumentException("no value types loaded; §E4's chain is a profile over "
					+ "them, so an empty table is a chain with no slots rather than an indifferent "
					+ "world");
		}

		return new Values(types);
	}

	public Optional<ValueType> type(Identifier id) {
		return Optional.ofNullable(types.get(id));
	}

	/** Every value type id, sorted. */
	public List<Identifier> ids() {
		return ids;
	}

	public int size() {
		return types.size();
	}
}
