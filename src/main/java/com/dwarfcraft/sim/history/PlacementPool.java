package com.dwarfcraft.sim.history;

import com.dwarfcraft.sim.race.CivTemplate;
import com.dwarfcraft.sim.race.Race;
import com.dwarfcraft.sim.race.Races;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * What a founding civilization is drawn out of, and the quota that empties it (§S3.2.2, §S3.2.3).
 *
 * <p>A pool is drawn down rather than sampled: each people that declares a civilization block enters
 * the pool once per cycle, a draw takes it out, and an empty pool is refilled from the race registry
 * — <b>without the peoples whose quota is spent</b>. With three templates rather than DF's five the
 * pool empties every third placement, so refill-and-retry is the ordinary case here and not an edge
 * one (§S3.2.3).
 *
 * <p>This is the pool half only. The countdown, the stall detector and the mint are the loop's
 * (§S3.2.3, §S3.2.4), and the split is why {@link #draw} and {@link #placed} are two calls: a slot
 * is spent on a <em>completed</em> civ, so a placement that fails downstream loops back having drawn
 * without having tallied, and neither the countdown nor the quota moves.
 *
 * <h2>The tally is by template identity, and that is the whole reason the reference is shared</h2>
 *
 * <p>DF stores the template pointer verbatim and never clones it, and the evidence is this counter:
 * it tallies civilizations by pointer equality, which is only a count of a people at all if every
 * civ of that people holds the one pointer. {@link Civilization} keeps that property by storing a
 * race id and dereferencing at use (§S3.1), and this map keeps the other end of it — an {@link
 * IdentityHashMap}, so a clone of a template counts against a quota of its own and a template two
 * peoples genuinely share is one quota covering both.
 *
 * <p>An {@link IdentityHashMap} rather than a {@link Map} keyed on the record, and not for speed:
 * {@link CivTemplate} is a record with value equality, so two peoples that happen to declare
 * byte-identical blocks would silently share one quota under a {@code HashMap} — a data coincidence
 * deciding a placement outcome. Identity says exactly what §S3.2.2 says: one template, one quota.
 *
 * <h2>The quota is inert as shipped, and is built anyway</h2>
 *
 * <p>{@link #QUOTA} civilizations of one people, against a dial that stops at 300 over three
 * templates: nothing reaches it, and DF's own raws say as much in their margin. What it buys is that
 * an all-goblin world — one people declaring a block, or a quota turned down — is a configuration of
 * the data rather than a special case in the loop, and that the placement architecture is the one
 * §S3.2.3 describes rather than a shuffle that happens to work at three.
 */
public final class PlacementPool {
	/**
	 * How many civilizations of one template a world places before that template leaves the pool for
	 * good — DF's raws value, and inert at every count this build's dial can ask for (§S3.2.2).
	 *
	 * <p>This is the number {@link com.dwarfcraft.sim.sizing.CivilizationCount#MAX} is derived from:
	 * three peoples declare a civilization block, so 300 is the most any world could seat before the
	 * pool refills empty. Moving this moves that ceiling.
	 */
	public static final int QUOTA = 100;

	/** Every people that founds civilizations, in registry order, holding the registry's instances. */
	private final List<Race> candidates;

	/** The registry's template instance per candidate, by candidate identity. */
	private final Map<Race, CivTemplate> templates;

	/** Civilizations placed per template, by template identity. */
	private final Map<CivTemplate, Integer> tally = new IdentityHashMap<>();

	private final int quota;

	/** What is left to draw this cycle. Drawn down by {@link #draw}, rebuilt by {@link #refill}. */
	private final List<Race> pool = new ArrayList<>();

	private PlacementPool(List<Race> candidates, Map<Race, CivTemplate> templates, int quota) {
		this.candidates = candidates;
		this.templates = templates;
		this.quota = quota;
	}

	/** The pool a world is founded from: every people in {@code races} that declares a block. */
	public static PlacementPool of(Races races) {
		return of(races, QUOTA);
	}

	/**
	 * The same pool at a quota of {@code quota}.
	 *
	 * <p>Public because the quota is a number in the data and not a law of the loop: turning it down
	 * to one is how a world of one civilization per people is asked for, and it is how the exhaustion
	 * path is exercised at all, the shipped value being unreachable (§S3.2.2).
	 */
	public static PlacementPool of(Races races, int quota) {
		Objects.requireNonNull(races, "races");

		if (quota < 1) {
			throw new IllegalArgumentException("a placement quota of " + quota + " erases every "
					+ "people before the first draw; a world that founds no civilizations is the "
					+ "dial at zero, which is a count and not a quota");
		}

		List<Race> candidates = new ArrayList<>();
		Map<Race, CivTemplate> templates = new IdentityHashMap<>();

		// Registry order, which is sorted: a hash-ordered pool would give one seed a different
		// world on a different JVM.
		for (Identifier id : races.peoples()) {
			Race people = races.get(id).orElseThrow();

			people.civilization().ifPresent(template -> {
				candidates.add(people);
				templates.put(people, template);
			});
		}

		return new PlacementPool(List.copyOf(candidates), templates, quota);
	}

	/** Whether the pool has to be refilled before anything else can be drawn. */
	public boolean isEmpty() {
		return pool.isEmpty();
	}

	/**
	 * Rebuilds the pool from the race registry, leaving out every people whose quota is spent.
	 *
	 * <p>A refill that adds nothing is legal and is the exhausted world: the loop reads it through
	 * {@link #isEmpty} and its stall detector decides what that means (§S3.2.3), because "the
	 * terrain cannot support it" and "every template is spent" are the same observation from here.
	 *
	 * @throws IllegalStateException if the pool is not empty. Refilling early would deal a people a
	 *         second entry in a cycle it is already in, which is the quota being outrun by the pool
	 *         it is supposed to bound.
	 */
	public void refill() {
		if (!pool.isEmpty()) {
			throw new IllegalStateException("refilling a placement pool that still holds "
					+ pool.size() + " peoples; a cycle deals each people once and is refilled when "
					+ "it is empty (§S3.2.3)");
		}

		for (Race people : candidates) {
			if (!exhausted(people)) {
				pool.add(people);
			}
		}
	}

	/**
	 * Takes a people out of the pool. The caller places a civilization of it and reports back
	 * through {@link #placed}; nothing here assumes it succeeded.
	 *
	 * @throws IllegalStateException if the pool is empty — the loop tests {@link #isEmpty} and
	 *         refills first, and a draw from nothing is that test having been skipped
	 */
	public Race draw(RandomSource random) {
		Objects.requireNonNull(random, "random");

		if (pool.isEmpty()) {
			throw new IllegalStateException("drawing from an empty placement pool; the loop refills "
					+ "an empty pool and fails on a cycle that placed nothing (§S3.2.3)");
		}

		return pool.remove(random.nextInt(pool.size()));
	}

	/**
	 * Records that a civilization of {@code people} was placed, against its template's quota.
	 *
	 * <p>Called with the completed civ and not before (§S3.2.3). The people must be one the pool
	 * holds — the registry's own instance — because the tally is by template identity and a copy
	 * from somewhere else would open a second count of one people.
	 */
	public void placed(Race people) {
		CivTemplate template = templateOf(people);
		int placed = count(template);

		if (placed >= quota) {
			throw new IllegalStateException("a civilization of " + people.id() + " was placed at its "
					+ "quota of " + quota + "; an exhausted template leaves the pool at the next "
					+ "refill and cannot be drawn again (§S3.2.2)");
		}

		tally.put(template, placed + 1);
	}

	/** Whether {@code people}'s template has spent its quota and leaves the pool at the next refill. */
	public boolean exhausted(Race people) {
		return count(templateOf(people)) >= quota;
	}

	/**
	 * How many civilizations have been placed against {@code people}'s template — <em>its
	 * template's</em> count, so two peoples sharing one template read the same number.
	 */
	public int placedCount(Race people) {
		return count(templateOf(people));
	}

	/** Every people that founds civilizations, spent or not, in registry order. */
	public List<Race> candidates() {
		return candidates;
	}

	/** How many peoples are left to deal this cycle. */
	public int size() {
		return pool.size();
	}

	public int quota() {
		return quota;
	}

	private int count(CivTemplate template) {
		return tally.getOrDefault(template, 0);
	}

	private CivTemplate templateOf(Race people) {
		Objects.requireNonNull(people, "people");
		CivTemplate template = templates.get(people);

		if (template == null) {
			throw new IllegalArgumentException(people.id() + " is not a people this placement pool "
					+ "was built from; the quota tallies by template identity, so a race resolved "
					+ "from another table counts against a quota of its own (§S3.1)");
		}

		return template;
	}

	@Override
	public String toString() {
		StringBuilder text = new StringBuilder("PlacementPool[quota ").append(quota).append(", ");

		for (int i = 0; i < candidates.size(); i++) {
			Race people = candidates.get(i);
			text.append(i == 0 ? "" : ", ").append(people.id().getPath()).append(' ')
					.append(placedCount(people));

			if (exhausted(people)) {
				text.append(" spent");
			}
		}

		return text.append(", ").append(pool.size()).append(" left this cycle]").toString();
	}
}
