package com.dwarfcraft.sim.race;

import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Every loaded civilization template. Immutable; a reload builds a new one rather than mutating
 * this.
 *
 * <p>A table beside {@link Races} rather than a field on it (T2.4b): a template names the peoples
 * that found it, and one people can be named by more than one template, so neither table can be
 * derived from the other. What flattens the two into placements is {@link
 * com.dwarfcraft.sim.history.PlacementPool}.
 *
 * <p>Ids are sorted, for the reason every other table in the mod sorts them: the placement pool is
 * built by walking this table, and a hash-ordered walk would give the same seed a different world
 * on a different JVM.
 *
 * <p><b>Empty is legal, here and at the loader</b> — unlike {@link Races}, where a pack shipping
 * none is a world nobody can live in. A pack that ships peoples and no templates is a world whose
 * peoples found nothing, which §S3.2.4 already has a name and a player setting for: the placement
 * loop reads it as a cycle that placed nothing and fails or falls short as the toggle says. Refusing
 * it here would take that decision away from the loop that owns it.
 */
public final class CivTemplates {
	/** No templates at all: a world whose peoples found no civilizations. */
	public static final CivTemplates EMPTY = new CivTemplates(Map.of());

	private final Map<Identifier, CivTemplate> byId;
	private final List<Identifier> ids;
	private final List<CivTemplate> all;

	private CivTemplates(Map<Identifier, CivTemplate> byId) {
		this.byId = Map.copyOf(byId);

		List<Identifier> sorted = new ArrayList<>(this.byId.keySet());
		sorted.sort(null);
		this.ids = List.copyOf(sorted);

		List<CivTemplate> templates = new ArrayList<>(sorted.size());

		for (Identifier id : sorted) {
			templates.add(this.byId.get(id));
		}

		this.all = List.copyOf(templates);
	}

	public static CivTemplates of(Map<Identifier, CivTemplate> byId) {
		Objects.requireNonNull(byId, "byId");
		return byId.isEmpty() ? EMPTY : new CivTemplates(byId);
	}

	/**
	 * The template registered under {@code id}, or empty. A civilization stores this id and
	 * dereferences it at use, so a civ written against a template a pack has since removed still
	 * reads — it holds no position on anything, which is what §S3.6.3 requires of every dangling
	 * reference.
	 */
	public Optional<CivTemplate> get(Identifier id) {
		return Optional.ofNullable(byId.get(Objects.requireNonNull(id, "id")));
	}

	/** Every template id, sorted. */
	public List<Identifier> ids() {
		return ids;
	}

	/** Every template, in the order {@link #ids} is in — the order the placement pool is built in. */
	public List<CivTemplate> all() {
		return all;
	}

	public int size() {
		return ids.size();
	}

	public boolean isEmpty() {
		return ids.isEmpty();
	}

	@Override
	public String toString() {
		return "CivTemplates" + ids;
	}
}
