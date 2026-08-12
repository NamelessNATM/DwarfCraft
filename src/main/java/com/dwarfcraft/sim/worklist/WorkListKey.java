package com.dwarfcraft.sim.worklist;

import net.minecraft.resources.Identifier;

import java.util.Objects;

/**
 * The name of one work-list, and what kind of thing is on it (§A3).
 *
 * <p>Stages do not reach into the figure ledger; they consume a named list. This is that name — the
 * only thing a producer and a consumer of the same list have to agree on, and the reason neither has
 * to know the other exists.
 *
 * <p>Typed in the member so a stage that steps sites cannot be handed figures. {@code member} is
 * carried as a class rather than left to generics alone because a producer is registered behind a
 * wildcard and its output is checked at rebuild: an erased mismatch would otherwise surface as a
 * {@code ClassCastException} inside whichever stage happened to read the list first, centuries into
 * a catch-up.
 */
public record WorkListKey<T>(Identifier id, Class<T> member) {
	public WorkListKey {
		Objects.requireNonNull(id, "id");
		Objects.requireNonNull(member, "member");
	}

	@Override
	public String toString() {
		return id.toString();
	}
}
