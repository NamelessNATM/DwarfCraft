package com.dwarfcraft.sim.actor;

import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SimIdCodecs;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Who is an actor, and of what kind (§A3). The durable state the actor work-lists are a snapshot of.
 *
 * <p><b>Membership is stored, never inferred.</b> A figure is a plotter because something made them
 * one — not because a rule looked at their profession, their ethics and their year of birth and
 * concluded they ought to be. Recomputing category from scratch at every rebuild would make an
 * actor's standing a function of the current ruleset rather than of what happened to them, so a
 * balance change would quietly rewrite who the world's monsters are.
 *
 * <p><b>Sparse: absence is the common case.</b> Most figures are on no actor list at all — they are
 * covered by the universal pass (§A7) and never by the expensive actor step. Nothing writes a
 * default standing for them, so this table is sized by how many actors the world has rather than by
 * how many people it has, which is what keeps it small enough to be always resident beside the
 * figure ledger (§S6.2).
 *
 * <p><b>Immutable.</b> {@link #with} returns a new roster, so the region worker that reads one
 * during a pass cannot have it changed underneath, and a snapshot handed to a rebuild is the state
 * as of that moment by construction rather than by copying discipline.
 *
 * <p>Nothing here removes. There is no {@code without}: a figure stops being a civilized actor by
 * becoming a beast, and the only other way out of the cast is death, which takes them out of scope
 * rather than out of the table.
 */
public record ActorRoster(Map<FigureId, ActorStanding> standings) {
	public static final ActorRoster EMPTY = new ActorRoster(Map.of());

	/**
	 * A sorted list of entries rather than a map, so an unchanged roster always encodes to identical
	 * bytes — a map codec would emit whatever order the hash gave it.
	 */
	public static final Codec<ActorRoster> CODEC = Entry.CODEC.listOf()
			.flatXmap(ActorRoster::fromEntries, ActorRoster::toEntries);

	public ActorRoster {
		Objects.requireNonNull(standings, "standings");

		for (Map.Entry<FigureId, ActorStanding> entry : standings.entrySet()) {
			Objects.requireNonNull(entry.getKey(), "figure");
			Objects.requireNonNull(entry.getValue(), "standing");
		}

		standings = Map.copyOf(standings);
	}

	/** What {@code figure} is now, or an absence for the great majority who are not actors. */
	public Optional<ActorStanding> standing(FigureId figure) {
		return Optional.ofNullable(standings.get(Objects.requireNonNull(figure, "figure")));
	}

	/**
	 * What {@code figure} was as of {@code year}: their standing if it had begun by then, and an
	 * absence if it had not.
	 *
	 * <p>The year filter is what makes a region catching up from year 40 see the year-40 cast
	 * (§A2). Without it a rebuild would put every actor the world will ever promote onto the first
	 * list it builds.
	 */
	public Optional<ActorCategory> categoryIn(FigureId figure, int year) {
		return standing(figure).filter(standing -> standing.heldIn(year)).map(ActorStanding::category);
	}

	/** Whether {@code figure} held {@code category} in {@code year}. */
	public boolean isIn(FigureId figure, ActorCategory category, int year) {
		Objects.requireNonNull(category, "category");
		return categoryIn(figure, year).filter(category::equals).isPresent();
	}

	/**
	 * This roster with {@code figure} standing as {@code category} since {@code year}.
	 *
	 * <p>Replaces whatever they were. That single write <em>is</em> the promotion: nothing takes
	 * them off the list they were on, because the lists do not exist between rebuilds (§A3).
	 */
	public ActorRoster with(FigureId figure, ActorCategory category, int year) {
		Objects.requireNonNull(figure, "figure");
		Objects.requireNonNull(category, "category");

		ActorStanding standing = new ActorStanding(category, year);

		if (standing.equals(standings.get(figure))) {
			return this;
		}

		Map<FigureId, ActorStanding> merged = new HashMap<>(standings);
		merged.put(figure, standing);
		return new ActorRoster(merged);
	}

	/** How many actors the world has. Not how many figures. */
	public int size() {
		return standings.size();
	}

	public boolean isEmpty() {
		return standings.isEmpty();
	}

	/**
	 * Sorted, so two equal rosters built in different orders print identically. Equality is the
	 * record's own, over the map, and does not depend on this.
	 */
	@Override
	public String toString() {
		Map<FigureId, ActorStanding> sorted = new LinkedHashMap<>();

		for (Entry entry : entries()) {
			sorted.put(entry.figure(), entry.standing());
		}

		return sorted.toString();
	}

	private List<Entry> entries() {
		List<Entry> entries = new ArrayList<>(standings.size());

		for (Map.Entry<FigureId, ActorStanding> standing : standings.entrySet()) {
			entries.add(new Entry(standing.getKey(), standing.getValue()));
		}

		entries.sort(Comparator.comparing(entry -> entry.figure().uuid()));
		return entries;
	}

	private static DataResult<ActorRoster> fromEntries(List<Entry> entries) {
		Map<FigureId, ActorStanding> standings = new HashMap<>(entries.size());
		Set<FigureId> seen = new HashSet<>(entries.size());

		for (Entry entry : entries) {
			if (!seen.add(entry.figure())) {
				// Two standings for one figure is unrecoverable: which one survives would depend on
				// file order, and the two put them on different work-lists.
				return DataResult.error(() -> "figure " + entry.figure().display()
						+ " holds two actor standings");
			}

			standings.put(entry.figure(), entry.standing());
		}

		return DataResult.success(new ActorRoster(standings));
	}

	private static DataResult<List<Entry>> toEntries(ActorRoster roster) {
		return DataResult.success(roster.entries());
	}

	/** One figure's standing, as written. */
	private record Entry(FigureId figure, ActorStanding standing) {
		static final Codec<Entry> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				SimIdCodecs.FIGURE.fieldOf("figure").forGetter(Entry::figure),
				ActorStanding.CODEC.forGetter(Entry::standing))
				.apply(instance, Entry::new));
	}
}
