package com.dwarfcraft.sim.lexicon;

import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Every loaded concept, plus the indices name composition reads: by symbol group (§S10.3) and by
 * usage flag. Immutable; a reload builds a new one rather than mutating this.
 *
 * <p>Candidate tables are sorted by concept id. Composition picks from them with a seeded RNG, so a
 * hash-ordered table would make the same seed produce different names on different JVMs — the sort
 * is what makes worldgen reproducible, not a tidiness preference.
 *
 * <p>Loading zero concepts throws. §S10.4 makes the whole lexicon the widest fallback for an
 * unspecified palette, so an empty one turns every fallback into the empty table it exists to
 * prevent, and it is always a broken datapack rather than a legitimate state.
 */
public final class Lexicon {
	private final Map<Identifier, LexiconEntry> entries;
	private final List<Identifier> concepts;
	private final Map<Identifier, List<Identifier>> bySymbolGroup;
	private final Map<Identifier, List<Identifier>> byUsage;

	private Lexicon(Map<Identifier, LexiconEntry> entries) {
		this.entries = Map.copyOf(entries);
		this.concepts = sorted(entries.keySet());

		Map<Identifier, List<Identifier>> groups = new HashMap<>();
		Map<Identifier, List<Identifier>> usage = new HashMap<>();

		entries.forEach((concept, entry) -> {
			entry.symbolGroups().forEach(g -> groups.computeIfAbsent(g, k -> new ArrayList<>()).add(concept));
			entry.usage().forEach(u -> usage.computeIfAbsent(u, k -> new ArrayList<>()).add(concept));
		});

		this.bySymbolGroup = freeze(groups);
		this.byUsage = freeze(usage);
	}

	public static Lexicon of(Map<Identifier, LexiconEntry> entries) {
		Objects.requireNonNull(entries, "entries");

		if (entries.isEmpty()) {
			throw new IllegalArgumentException("the lexicon is empty; §S10.4 makes it the widest "
					+ "fallback, so no palette could resolve to anything");
		}

		return new Lexicon(entries);
	}

	public Optional<LexiconEntry> get(Identifier concept) {
		return Optional.ofNullable(entries.get(concept));
	}

	/**
	 * Every concept, sorted. This is the widest fallback of §S10.4 and is never empty.
	 */
	public List<Identifier> concepts() {
		return concepts;
	}

	/** Concepts in {@code group}, sorted. Empty if no loaded concept declares it. */
	public List<Identifier> symbolGroup(Identifier group) {
		return bySymbolGroup.getOrDefault(group, List.of());
	}

	/** Concepts carrying {@code flag}, sorted. Empty if no loaded concept declares it. */
	public List<Identifier> withUsage(Identifier flag) {
		return byUsage.getOrDefault(flag, List.of());
	}

	/** Every symbol group any loaded concept declares, sorted. */
	public List<Identifier> symbolGroups() {
		return sorted(bySymbolGroup.keySet());
	}

	/** Every usage flag any loaded concept declares, sorted. */
	public List<Identifier> usageFlags() {
		return sorted(byUsage.keySet());
	}

	public int size() {
		return entries.size();
	}

	private static List<Identifier> sorted(Set<Identifier> ids) {
		List<Identifier> list = new ArrayList<>(ids);
		list.sort(null);
		return List.copyOf(list);
	}

	private static Map<Identifier, List<Identifier>> freeze(Map<Identifier, List<Identifier>> index) {
		Map<Identifier, List<Identifier>> frozen = new HashMap<>(index.size());
		index.forEach((key, ids) -> {
			ids.sort(null);
			frozen.put(key, List.copyOf(ids));
		});
		return Map.copyOf(frozen);
	}
}
