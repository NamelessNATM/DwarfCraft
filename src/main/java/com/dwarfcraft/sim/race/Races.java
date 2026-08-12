package com.dwarfcraft.sim.race;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Every loaded people. Immutable; a reload builds a new one rather than mutating this.
 *
 * <p>Ids are sorted, for the reason every other table in the mod sorts them: region generation
 * picks a site's people with a seeded stream, and a hash-ordered pick would give the same seed a
 * different world on a different JVM.
 *
 * <p><b>Empty is legal here and refused at the loader.</b> The distinction matters: a world whose
 * pack ships no races cannot populate a single site, so the loader treats zero entries as the
 * broken pack it is (§S11.1) — but a caller assembling a table by hand, and every region generated
 * before the first datapack load, needs an empty one to mean "nobody, and nothing was recruited"
 * rather than throwing from inside a worker.
 */
public final class Races {
	/** No peoples at all: what a region generated without datapack tables populates its sites from. */
	public static final Races EMPTY = new Races(Map.of());

	private final Map<Identifier, Race> byId;
	private final List<Identifier> ids;

	private Races(Map<Identifier, Race> byId) {
		this.byId = Map.copyOf(byId);

		List<Identifier> sorted = new ArrayList<>(this.byId.keySet());
		sorted.sort(null);
		this.ids = List.copyOf(sorted);
	}

	public static Races of(Map<Identifier, Race> byId) {
		Objects.requireNonNull(byId, "byId");
		return byId.isEmpty() ? EMPTY : new Races(byId);
	}

	/**
	 * The race registered under {@code id}, or empty. A race is stored as an id on every figure and
	 * every headcount, so a record written under a race a pack has since removed still resolves to
	 * its id and is still readable — the same shape as a work whose form is gone.
	 */
	public Optional<Race> get(Identifier id) {
		return Optional.ofNullable(byId.get(Objects.requireNonNull(id, "id")));
	}

	/** Every race id, sorted. */
	public List<Identifier> ids() {
		return ids;
	}

	/** A uniformly random people, or empty if none are loaded. */
	public Optional<Race> random(RandomSource random) {
		Objects.requireNonNull(random, "random");

		if (ids.isEmpty()) {
			return Optional.empty();
		}

		return Optional.of(byId.get(ids.get(random.nextInt(ids.size()))));
	}

	public int size() {
		return ids.size();
	}

	public boolean isEmpty() {
		return ids.isEmpty();
	}

	@Override
	public String toString() {
		return "Races" + ids;
	}
}
