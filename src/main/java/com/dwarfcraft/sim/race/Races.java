package com.dwarfcraft.sim.race;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Every loaded race. Immutable; a reload builds a new one rather than mutating this.
 *
 * <p>One table, two halves (§A6.5). {@link #randomPeople} draws what a settlement is founded out of
 * and {@link #randomWild} what a beast is made of; {@link #get} answers for either, because
 * everything downstream of a mint holds a race id and does not care which half it came from.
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

	/** {@link #ids} split by {@link Race#wild}, because the two are drawn from by different code. */
	private final List<Identifier> peoples;
	private final List<Identifier> wilds;

	private Races(Map<Identifier, Race> byId) {
		this.byId = Map.copyOf(byId);

		List<Identifier> sorted = new ArrayList<>(this.byId.keySet());
		sorted.sort(null);
		this.ids = List.copyOf(sorted);

		List<Identifier> settled = new ArrayList<>(sorted.size());
		List<Identifier> beasts = new ArrayList<>();

		for (Identifier id : sorted) {
			(this.byId.get(id).wild() ? beasts : settled).add(id);
		}

		this.peoples = List.copyOf(settled);
		this.wilds = List.copyOf(beasts);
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

	/**
	 * A uniformly random people a settlement can be founded out of, or empty if the pack ships none
	 * (§A6.5).
	 *
	 * <p>Wild races are excluded, and this is the reason the split exists: a site founded holding
	 * twenty dragons would be a village of monsters, and every one of them would then be drawn out
	 * of it as an ordinary resident.
	 */
	public Optional<Race> randomPeople(RandomSource random) {
		return pick(peoples, random);
	}

	/**
	 * A uniformly random wild race, or empty if the pack ships none (§A6.5).
	 *
	 * <p>Empty is a legal answer and means this world has no beasts to mint — the quota stage reads
	 * it as "nobody was available", which is the same answer an exhausted region gives, so the floor
	 * goes unfilled rather than anything failing.
	 */
	public Optional<Race> randomWild(RandomSource random) {
		return pick(wilds, random);
	}

	/** Every people a settlement can hold, sorted. */
	public List<Identifier> peoples() {
		return peoples;
	}

	/** Every wild race a beast can be, sorted. */
	public List<Identifier> wilds() {
		return wilds;
	}

	public int size() {
		return ids.size();
	}

	public boolean isEmpty() {
		return ids.isEmpty();
	}

	private Optional<Race> pick(List<Identifier> from, RandomSource random) {
		Objects.requireNonNull(random, "random");

		if (from.isEmpty()) {
			return Optional.empty();
		}

		return Optional.of(byId.get(from.get(random.nextInt(from.size()))));
	}

	@Override
	public String toString() {
		return "Races" + ids;
	}
}
