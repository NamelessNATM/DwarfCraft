package com.dwarfcraft.sim.value;

import com.mojang.serialization.Codec;

import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * What one race template says about every value, keyed by value type id (§S3.1.1).
 *
 * <p>Ids are sorted, for the reason every other table in the mod sorts them: the civ mint walks
 * this table drawing the ones that declare a range, and a hash-ordered walk would give the same
 * seed a different civilization on a different JVM.
 *
 * <p><b>Nothing here is checked against {@link Values}.</b> The value-type table and the race table
 * are separate reload listeners with no ordering between them, so a load-time cross-check would be
 * a guess about which one ran first. A declaration naming a type no pack ships is a row nothing
 * reads, and a type no template declares resolves the way every unstanced value already does — the
 * completeness that matters is asserted against the shipped pack in tests, where both tables are in
 * hand at once.
 */
public final class ValueDeclarations {
	public static final Codec<ValueDeclarations> CODEC =
			Codec.unboundedMap(Identifier.CODEC, ValueDeclaration.CODEC)
					.xmap(ValueDeclarations::of, ValueDeclarations::asMap);

	private final Map<Identifier, ValueDeclaration> byId;
	private final List<Identifier> ids;

	private ValueDeclarations(Map<Identifier, ValueDeclaration> byId) {
		this.byId = Map.copyOf(byId);

		List<Identifier> sorted = new ArrayList<>(this.byId.keySet());
		sorted.sort(null);
		this.ids = List.copyOf(sorted);
	}

	public static ValueDeclarations of(Map<Identifier, ValueDeclaration> byId) {
		return new ValueDeclarations(Objects.requireNonNull(byId, "byId"));
	}

	/**
	 * What this people declares about {@code id}, or empty. Absent is an ordinary answer: a template
	 * that says nothing about a value has civs that feel nothing either way about it, which is what
	 * §E6's chain already resolves an unheld value to.
	 */
	public Optional<ValueDeclaration> get(Identifier id) {
		return Optional.ofNullable(byId.get(Objects.requireNonNull(id, "id")));
	}

	/** Every declared value type id, sorted. The order the mint draws in. */
	public List<Identifier> ids() {
		return ids;
	}

	/** The ids whose strength differs between two civs of this race — the ones with a range. */
	public List<Identifier> rolled() {
		return ids.stream().filter(id -> byId.get(id).range().isPresent()).toList();
	}

	public int size() {
		return ids.size();
	}

	public boolean isEmpty() {
		return ids.isEmpty();
	}

	/** For the codec's encoding direction only. */
	private Map<Identifier, ValueDeclaration> asMap() {
		return byId;
	}

	@Override
	public boolean equals(Object other) {
		return other instanceof ValueDeclarations values && byId.equals(values.byId);
	}

	@Override
	public int hashCode() {
		return byId.hashCode();
	}

	@Override
	public String toString() {
		return "ValueDeclarations" + ids;
	}
}
