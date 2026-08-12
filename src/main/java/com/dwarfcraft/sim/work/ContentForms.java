package com.dwarfcraft.sim.work;

import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Every loaded literary form. Immutable; a reload builds a new one rather than mutating this.
 *
 * <p>Ids are sorted for the reason every other table in the mod sorts them: composition picks a
 * form by walking this list under a seeded stream, and a hash-ordered walk would give the same
 * world a different library on a different JVM.
 *
 * <p>An empty table fails. A world with no forms is not a world without books — it is a composition
 * step with nothing to pick, which would surface as scribes who silently never write anything
 * rather than as the empty pack it is.
 */
public final class ContentForms {
	private final Map<Identifier, ContentForm> forms;
	private final List<Identifier> ids;

	private ContentForms(Map<Identifier, ContentForm> forms) {
		this.forms = Map.copyOf(forms);

		List<Identifier> sorted = new ArrayList<>(this.forms.keySet());
		sorted.sort(null);
		this.ids = List.copyOf(sorted);
	}

	public static ContentForms of(Map<Identifier, ContentForm> forms) {
		Objects.requireNonNull(forms, "forms");

		if (forms.isEmpty()) {
			throw new IllegalArgumentException("no content forms loaded; composition picks a form "
					+ "per work (§2.1), so an empty table is scribes who write nothing rather than "
					+ "a world without literature");
		}

		return new ContentForms(forms);
	}

	/**
	 * The form registered under {@code id}, or empty. A work's form is stored as an id (§S2.1), so
	 * a book written under a form a pack has since removed resolves to an absence and is still
	 * readable — the same shape as an author who is now a stub.
	 */
	public Optional<ContentForm> form(Identifier id) {
		return Optional.ofNullable(forms.get(Objects.requireNonNull(id, "id")));
	}

	/** Every form id, sorted. */
	public List<Identifier> ids() {
		return ids;
	}

	/** Every form, in id order. */
	public List<ContentForm> all() {
		return ids.stream().map(forms::get).toList();
	}

	public int size() {
		return forms.size();
	}
}
