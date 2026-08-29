package com.dwarfcraft.sim.history;

import com.dwarfcraft.DwarfCraft;
import com.dwarfcraft.sim.race.CivTemplate;
import com.dwarfcraft.sim.race.CivTemplates;
import com.dwarfcraft.sim.race.Race;
import com.dwarfcraft.sim.race.Races;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * What a founding civilization is drawn out of, and the quota that empties it (§S3.2.2, §S3.2.3).
 *
 * <h2>The pool is the template/race relation flattened (T2.4b)</h2>
 *
 * <p>A {@link CivTemplate} names the peoples it can be founded by, and a people can be named by more
 * than one template. The pool is that relation as pairs: one {@link Placement} per (template,
 * people), so a template naming fourteen creature tokens contributes fourteen entries — all holding
 * the <em>same</em> template instance, which is what the quota below tallies on.
 *
 * <p>A pool is drawn down rather than sampled: every eligible pair enters the pool once per cycle,
 * shuffled, and a draw takes the front of it. An empty pool is refilled — <b>without the pairs whose
 * template has spent its quota</b>. With three templates rather than DF's five the pool empties every
 * third placement, so refill-and-retry is the ordinary case here and not an edge one (§S3.2.3).
 *
 * <p>This is the pool half only. The countdown and the stall detector are {@link PlacementPass}'s and
 * the mint is §S3.3's, and the split is why {@link #draw} and {@link #placed} are two calls: a slot
 * is spent on a <em>completed</em> civ, so a placement that fails downstream loops back having drawn
 * without having tallied, and neither the countdown nor the quota moves.
 *
 * <h2>The tally is by template identity, and that is the whole reason the reference is shared</h2>
 *
 * <p>DF stores the template pointer verbatim and never clones it, and the evidence is this counter:
 * it tallies civilizations by pointer equality, which is only a count of a template at all if every
 * civ of it holds the one pointer. {@link Civilization} keeps that property by storing a template id
 * and dereferencing at use (§S3.1), and this map keeps the other end of it — an {@link
 * IdentityHashMap}, so a clone of a template counts against a quota of its own and the many pairs a
 * template contributes share one quota between them.
 *
 * <p>An {@link IdentityHashMap} rather than a {@link Map} keyed on the record, and not for speed:
 * {@link CivTemplate} is a record with value equality, so two templates that happen to declare
 * byte-identical blocks would silently share one quota under a {@code HashMap} — a data coincidence
 * deciding a placement outcome. Identity says exactly what §S3.2.2 says: one template, one quota.
 *
 * <h2>The quota is inert as shipped, and is built anyway</h2>
 *
 * <p>{@link #QUOTA} civilizations of one template, against a dial that stops at 300 over three
 * templates: nothing reaches it, and DF's own raws say as much in their margin. What it buys is that
 * an all-goblin world — one template shipped, or a quota turned down — is a configuration of the
 * data rather than a special case in the loop, and that the placement architecture is the one
 * §S3.2.3 describes rather than a shuffle that happens to work at three.
 */
public final class PlacementPool {
	/**
	 * How many civilizations of one template a world places before that template leaves the pool for
	 * good — DF's raws value, and inert at every count this build's dial can ask for (§S3.2.2).
	 *
	 * <p>This is the number {@link com.dwarfcraft.sim.sizing.CivilizationCount#MAX} is derived from:
	 * three templates ship, so 300 is the most any world could seat before the pool refills empty.
	 * Moving this moves that ceiling.
	 */
	public static final int QUOTA = 100;

	/** Every (template, people) pair a civilization can be founded from, in registry order. */
	private final List<Placement> candidates;

	/** The distinct templates behind {@link #candidates}, in registry order. */
	private final List<CivTemplate> templates;

	/** The same templates by identity, so a placement from another table is refused rather than counted. */
	private final Set<CivTemplate> mine = Collections.newSetFromMap(new IdentityHashMap<>());

	/** Civilizations placed per template, by template identity. */
	private final Map<CivTemplate, Integer> tally = new IdentityHashMap<>();

	private final int quota;

	/** What is left to draw this cycle. Drawn down by {@link #draw}, rebuilt by {@link #refill}. */
	private final List<Placement> pool = new ArrayList<>();

	private PlacementPool(List<Placement> candidates, List<CivTemplate> templates, int quota) {
		this.candidates = candidates;
		this.templates = templates;
		this.quota = quota;
		this.mine.addAll(templates);
	}

	/**
	 * One entry of the pool: a template and one of the peoples that can found it.
	 *
	 * <p>Both halves are the registry's own instances, and the template one has to be — the quota is
	 * tallied by its identity, so a pair carrying a copy would open a second count of one template
	 * (§S3.1).
	 */
	public record Placement(CivTemplate template, Race people) {
		public Placement {
			Objects.requireNonNull(template, "template");
			Objects.requireNonNull(people, "people");
		}

		@Override
		public String toString() {
			return template.id() + "/" + people.id();
		}
	}

	/** The pool a world is founded from: every eligible pair across {@code templates}. */
	public static PlacementPool of(Races races, CivTemplates templates) {
		return of(races, templates, QUOTA);
	}

	/**
	 * The same pool at a quota of {@code quota}.
	 *
	 * <p>Public because the quota is a number in the data and not a law of the loop: turning it down
	 * to one is how a world of one civilization per template is asked for, and it is how the
	 * exhaustion path is exercised at all, the shipped value being unreachable (§S3.2.2).
	 */
	public static PlacementPool of(Races races, CivTemplates templates, int quota) {
		Objects.requireNonNull(races, "races");
		Objects.requireNonNull(templates, "templates");

		if (quota < 1) {
			throw new IllegalArgumentException("a placement quota of " + quota + " erases every "
					+ "template before the first draw; a world that founds no civilizations is the "
					+ "dial at zero, which is a count and not a quota");
		}

		List<Placement> candidates = new ArrayList<>();
		List<CivTemplate> contributing = new ArrayList<>();

		// Registry order, which is sorted, and declaration order within a template: a hash-ordered
		// pool would give one seed a different world on a different JVM.
		for (CivTemplate template : templates.all()) {
			int before = candidates.size();

			for (Identifier id : template.races()) {
				Optional<Race> people = races.get(id);

				if (people.isEmpty()) {
					// A template naming a people the pack has since dropped. A dangling id is a
					// legal, degrading state (§S3.6.3) — but a template that quietly founds less
					// than it says is the shortfall-with-no-cause this section refuses to ship, so
					// it is logged where a pack author can read it.
					DwarfCraft.LOGGER.warn("civ template {} names {}, which no pack ships; that "
							+ "pairing cannot be placed", template.id(), id);
					continue;
				}

				if (admits(template, people.get())) {
					candidates.add(new Placement(template, people.get()));
				}
			}

			if (candidates.size() > before) {
				contributing.add(template);
			}
		}

		return new PlacementPool(List.copyOf(candidates), List.copyOf(contributing), quota);
	}

	/**
	 * DF's eligibility filter, in DF's order, and <b>the order is the whole point</b>: a race is
	 * admitted if it breeds, and only a race that does not falls through to a lifespan test that
	 * rejects a band of one age or less.
	 *
	 * <p>Written the other way round — "the lifespan band is wider than one" — it reads as the same
	 * filter and is not. Our goblins declare no lifespan at all (§A7.3), because age does not kill
	 * them; a lifespan-first filter drops them outright, the evil people silently stops being
	 * foundable, and the census reports a world three peoples short of what it promised with no
	 * cause attached to it.
	 *
	 * <p>The second arm is therefore unreachable for every people shipped, and is built anyway
	 * because it is the arm that says what the first one means. {@link Race.Lifespan} already
	 * refuses a band with no width, so a declared band always passes it and only an absent one can
	 * reach the {@code false}: a people that neither breeds nor ages is a people whose numbers can
	 * only fall, and a civilization founded on it is one nobody will live in.
	 */
	private static boolean admits(CivTemplate template, Race people) {
		if (people.wild()) {
			throw new IllegalArgumentException("civ template " + template.id() + " names the wild "
					+ "race " + people.id() + "; a beast is what a monster is made of and founds "
					+ "nothing (§A6.5), so the offices and ethics of that pairing are data no path "
					+ "can ever read");
		}

		if (people.breeds()) {
			return true;
		}

		boolean ages = people.lifespan().map(band -> band.width() > 1).orElse(false);

		if (!ages) {
			DwarfCraft.LOGGER.warn("civ template {} names {}, which neither breeds nor ages; it "
					+ "founds nothing (§S3.2.2)", template.id(), people.id());
		}

		return ages;
	}

	/** Whether the pool has to be refilled before anything else can be drawn. */
	public boolean isEmpty() {
		return pool.isEmpty();
	}

	/**
	 * Rebuilds the pool from the candidates, leaving out every pair whose template is spent, and
	 * shuffles what is left — the deal happens here so that {@link #draw} is a take from the front
	 * and the order within a cycle is decided once.
	 *
	 * <p>A refill that adds nothing is legal and is the exhausted world: the loop reads it through
	 * {@link #isEmpty} and its stall detector decides what that means (§S3.2.3), because "the
	 * terrain cannot support it" and "every template is spent" are the same observation from here.
	 *
	 * @throws IllegalStateException if the pool is not empty. Refilling early would deal a pair a
	 *         second entry in a cycle it is already in, which is the quota being outrun by the pool
	 *         it is supposed to bound.
	 */
	public void refill(RandomSource random) {
		Objects.requireNonNull(random, "random");

		if (!pool.isEmpty()) {
			throw new IllegalStateException("refilling a placement pool that still holds "
					+ pool.size() + " placements; a cycle deals each of them once and is refilled "
					+ "when it is empty (§S3.2.3)");
		}

		for (Placement placement : candidates) {
			if (!exhausted(placement.template())) {
				pool.add(placement);
			}
		}

		// Fisher-Yates against the world's own source rather than Collections.shuffle: the seed is
		// what makes a founding reproducible, and java.util.Random is not it.
		for (int i = pool.size() - 1; i > 0; i--) {
			Collections.swap(pool, i, random.nextInt(i + 1));
		}
	}

	/**
	 * Takes the front pair off the pool. The caller places a civilization of it and reports back
	 * through {@link #placed}; nothing here assumes it succeeded.
	 *
	 * <p>No {@link RandomSource}: the cycle was shuffled at {@link #refill}, so a draw is a deal off
	 * the top and consumes nothing from the world's stream.
	 *
	 * <p><b>A drawn pair is not necessarily a placeable one</b>, and the caller tests {@link
	 * #exhausted} before minting: a template that spends its quota partway through a cycle still has
	 * its remaining pairs sitting in the pool, and the refill that drops them has not happened yet.
	 * That test is DF's erase-and-retest and {@link PlacementPass} is where it lives — a deal that
	 * silently skipped a spent pair here would make a cycle deal fewer pairs than it holds, which is
	 * the one thing {@link #refill} is written to prevent.
	 *
	 * @throws IllegalStateException if the pool is empty — the loop tests {@link #isEmpty} and
	 *         refills first, and a draw from nothing is that test having been skipped
	 */
	public Placement draw() {
		if (pool.isEmpty()) {
			throw new IllegalStateException("drawing from an empty placement pool; the loop refills "
					+ "an empty pool and fails on a cycle that placed nothing (§S3.2.3)");
		}

		return pool.removeFirst();
	}

	/**
	 * Records that a civilization of {@code placement} was placed, against its template's quota.
	 *
	 * <p>Called with the completed civ and not before (§S3.2.3). The placement must be one this pool
	 * dealt — holding the registry's own template instance — because the tally is by template
	 * identity and a copy from somewhere else would open a second count of one template.
	 */
	public void placed(Placement placement) {
		CivTemplate template = known(placement);
		int placed = count(template);

		if (placed >= quota) {
			throw new IllegalStateException("a civilization of " + placement + " was placed at its "
					+ "template's quota of " + quota + "; an exhausted template leaves the pool at "
					+ "the next refill and cannot be drawn again (§S3.2.2)");
		}

		tally.put(template, placed + 1);
	}

	/** Whether {@code template} has spent its quota and leaves the pool at the next refill. */
	public boolean exhausted(CivTemplate template) {
		return count(Objects.requireNonNull(template, "template")) >= quota;
	}

	/**
	 * How many civilizations have been placed against {@code template} — <em>its</em> count, so
	 * every pair that carries it reads the same number.
	 */
	public int placedCount(CivTemplate template) {
		return count(Objects.requireNonNull(template, "template"));
	}

	/** Every pair a civilization can be founded from, spent or not, in registry order. */
	public List<Placement> candidates() {
		return candidates;
	}

	/**
	 * The distinct templates the candidates carry, in registry order. One quota each — which is why
	 * this and not {@link #candidates} is what the dial's ceiling is derived from (§S3.2.1).
	 */
	public List<CivTemplate> templates() {
		return templates;
	}

	/** How many pairs are left to deal this cycle. */
	public int size() {
		return pool.size();
	}

	public int quota() {
		return quota;
	}

	private int count(CivTemplate template) {
		return tally.getOrDefault(template, 0);
	}

	private CivTemplate known(Placement placement) {
		Objects.requireNonNull(placement, "placement");

		if (!mine.contains(placement.template())) {
			throw new IllegalArgumentException(placement + " is not a placement this pool dealt; "
					+ "the quota tallies by template identity, so a template resolved from another "
					+ "table counts against a quota of its own (§S3.1)");
		}

		return placement.template();
	}

	@Override
	public String toString() {
		StringBuilder text = new StringBuilder("PlacementPool[quota ").append(quota).append(", ");

		for (int i = 0; i < templates.size(); i++) {
			CivTemplate template = templates.get(i);
			text.append(i == 0 ? "" : ", ").append(template.id().getPath()).append(' ')
					.append(placedCount(template));

			if (exhausted(template)) {
				text.append(" spent");
			}
		}

		return text.append(", ").append(candidates.size()).append(" pairs, ").append(pool.size())
				.append(" left this cycle]").toString();
	}
}
