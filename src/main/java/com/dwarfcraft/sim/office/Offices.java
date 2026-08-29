package com.dwarfcraft.sim.office;

import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Every loaded office. Immutable; a reload builds a new one rather than mutating this.
 *
 * <p>A table beside the civ templates rather than a block inside one, for the reason {@link Office}
 * gives: one office is named by several rosters, so neither table derives from the other.
 *
 * <p>Ids are sorted, for the reason every other table in the mod sorts them: a hash-ordered walk
 * would give the same seed a different world on a different JVM.
 *
 * <p><b>Empty is legal.</b> A pack that curates the offices out has civilizations whose rosters
 * name ids that resolve to nothing — which is the same state as one missing office, and the
 * dangling-reference rule (§S3.6.3) says that degrades rather than throws. {@link #get} is the
 * degrading read, and the loader logs the empty case so a shortfall arrives with a cause attached.
 */
public final class Offices {
	/** No offices at all: every roster entry is a dangling id. */
	public static final Offices EMPTY = new Offices(Map.of());

	private final Map<Identifier, Office> byId;
	private final List<Identifier> ids;

	private Offices(Map<Identifier, Office> byId) {
		this.byId = Map.copyOf(byId);

		List<Identifier> sorted = new ArrayList<>(this.byId.keySet());
		sorted.sort(null);
		this.ids = List.copyOf(sorted);
	}

	public static Offices of(Map<Identifier, Office> byId) {
		Objects.requireNonNull(byId, "byId");
		return byId.isEmpty() ? EMPTY : new Offices(byId);
	}

	/**
	 * The office registered under {@code id}, or empty. A roster stores ids and dereferences them at
	 * use, so a template naming an office the pack has since dropped is an absence rather than a
	 * load failure — and an absence holds no position on precedence or on any threshold.
	 */
	public Optional<Office> get(Identifier id) {
		return Optional.ofNullable(byId.get(Objects.requireNonNull(id, "id")));
	}

	/** Every office id, sorted. */
	public List<Identifier> ids() {
		return ids;
	}

	/** Every office, in id order. */
	public List<Office> all() {
		return ids.stream().map(byId::get).toList();
	}

	public int size() {
		return ids.size();
	}

	public boolean isEmpty() {
		return ids.isEmpty();
	}

	@Override
	public String toString() {
		return "Offices" + ids;
	}
}
