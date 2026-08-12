package com.dwarfcraft.sim.language.gen;

import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Every loaded generator key and the phonology behind it. Immutable; a reload builds a new one.
 *
 * <p>A key is a tongue, not a template for tongues (§S11.2): whatever a world mints for
 * {@code dwarfcraft:divine} is <em>the</em> divine language of that world, and every entity that
 * wants one references it by name.
 *
 * <p>Keys are sorted before being exposed, so minting walks them in the same order on every JVM and
 * a world reproduces from its seed.
 */
public final class LanguageGenerators {
	public static final LanguageGenerators EMPTY = new LanguageGenerators(Map.of());

	private final Map<Identifier, Phonology> byKey;
	private final List<Identifier> keys;

	private LanguageGenerators(Map<Identifier, Phonology> byKey) {
		this.byKey = Map.copyOf(byKey);

		List<Identifier> sorted = new ArrayList<>(this.byKey.keySet());
		sorted.sort(null);
		this.keys = List.copyOf(sorted);
	}

	public static LanguageGenerators of(Map<Identifier, Phonology> byKey) {
		Objects.requireNonNull(byKey, "byKey");
		return byKey.isEmpty() ? EMPTY : new LanguageGenerators(byKey);
	}

	public Optional<Phonology> get(Identifier key) {
		return Optional.ofNullable(byKey.get(key));
	}

	/** Every generator key, sorted. */
	public List<Identifier> keys() {
		return keys;
	}

	public int size() {
		return byKey.size();
	}
}
