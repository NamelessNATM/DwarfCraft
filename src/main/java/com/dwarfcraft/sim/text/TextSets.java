package com.dwarfcraft.sim.text;

import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Every text set a reload made visible, keyed by token name, parsed on first resolve.
 *
 * <p>The file list is settled at reload; the bytes are not read until someone asks for that set.
 * Most worlds touch a handful of sets out of however many a pack ships, and the ones they do touch
 * they touch repeatedly, so the cost is paid once per set actually used and never for the rest.
 *
 * <p>A missing set is {@link Optional#empty()}, not a throw: a form matching no set gets no text at
 * all, by design (§2.2). A set that exists but fails to parse does throw — that is a broken file,
 * not an absent one.
 */
public final class TextSets {
	public static final TextSets EMPTY = new TextSets(Map.of());

	private final Map<Identifier, Resource> sources;
	private final List<Identifier> names;

	/** Populated on first resolve of each set, then read-only for the rest of the reload. */
	private final Map<Identifier, TextSet> parsed = new ConcurrentHashMap<>();

	private TextSets(Map<Identifier, Resource> sources) {
		this.sources = Map.copyOf(sources);

		List<Identifier> sorted = new ArrayList<>(this.sources.keySet());
		sorted.sort(null);
		this.names = List.copyOf(sorted);
	}

	public static TextSets of(Map<Identifier, Resource> sources) {
		Objects.requireNonNull(sources, "sources");
		return sources.isEmpty() ? EMPTY : new TextSets(sources);
	}

	/**
	 * The set named {@code name}, parsing it if this is the first ask, or empty if no pack ships one.
	 *
	 * @throws IllegalStateException if the file exists but cannot be read or holds no lines
	 */
	public Optional<TextSet> get(Identifier name) {
		Objects.requireNonNull(name, "name");

		TextSet cached = parsed.get(name);

		if (cached != null) {
			return Optional.of(cached);
		}

		Resource source = sources.get(name);

		if (source == null) {
			return Optional.empty();
		}

		// computeIfAbsent rather than a plain put: two threads resolving the same set concurrently
		// must agree on one instance, because callers hold keys into the lines they parsed.
		return Optional.of(parsed.computeIfAbsent(name, id -> read(id, source)));
	}

	private static TextSet read(Identifier name, Resource source) {
		try (BufferedReader reader = source.openAsReader()) {
			return TextSet.parse(name, reader);
		} catch (IOException e) {
			throw new UncheckedIOException("failed to read text set " + name, e);
		} catch (IllegalArgumentException e) {
			throw new IllegalStateException("text set " + name + " is malformed", e);
		}
	}

	/** Every visible set name, sorted — a seeded pick over these must reproduce across JVMs. */
	public List<Identifier> names() {
		return names;
	}

	public boolean contains(Identifier name) {
		return sources.containsKey(name);
	}

	public int size() {
		return sources.size();
	}
}
