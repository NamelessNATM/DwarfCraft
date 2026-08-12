package com.dwarfcraft.sim.name;

import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Every loaded {@link PartOfSpeech}, keyed by tag. Immutable; a reload builds a new one.
 *
 * <p>An unknown tag resolves to {@link PartOfSpeech#DEFAULT} rather than failing. A name tuple can
 * outlive the datapack that defined its tags — a save loaded without the pack that wrote it is the
 * ordinary case — and §S10.4's rule is that the fallback widens: the slot renders as a standalone
 * noun, which is legible and wrong-ish, not absent.
 */
public final class Grammar {
	/** Every tag defaulted. What rendering behaves as before any pack defines a grammar. */
	public static final Grammar EMPTY = new Grammar(Map.of());

	private final Map<Identifier, PartOfSpeech> byTag;
	private final List<Identifier> tags;

	private Grammar(Map<Identifier, PartOfSpeech> byTag) {
		this.byTag = Map.copyOf(byTag);

		List<Identifier> sorted = new ArrayList<>(this.byTag.keySet());
		sorted.sort(null);
		this.tags = List.copyOf(sorted);
	}

	public static Grammar of(Map<Identifier, PartOfSpeech> byTag) {
		Objects.requireNonNull(byTag, "byTag");
		return byTag.isEmpty() ? EMPTY : new Grammar(byTag);
	}

	/** The grammar for {@code tag}, widening to {@link PartOfSpeech#DEFAULT} if none is loaded. */
	public PartOfSpeech of(Identifier tag) {
		return byTag.getOrDefault(tag, PartOfSpeech.DEFAULT);
	}

	public boolean defines(Identifier tag) {
		return byTag.containsKey(tag);
	}

	/** Every defined tag, sorted. */
	public List<Identifier> tags() {
		return tags;
	}

	public int size() {
		return byTag.size();
	}
}
