package com.dwarfcraft.sim.office;

import com.dwarfcraft.sim.id.EntityId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SeatId;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * The routes that end a tenure (§5), which are the callers of {@link Polity#vacate} and nothing
 * else. <b>Death is the first one built, and resignation on promotion is the second.</b>
 *
 * <h2>The walk is here because the links are not the entity's</h2>
 *
 * <p>{@link Polity#vacate} takes a seat id, deliberately: it is one instruction about one seat, and
 * an entity is in no position to know that the figure leaving it is also sitting somewhere else. A
 * death is the opposite shape — one figure, however many seats, across however many entities — so
 * the walk from the departing figure to the seats they were serving lives out here, on the route,
 * and every seat it finds goes through the one instruction (V2.1).
 *
 * <p>The figure's entity links are what the caller walks to build the list handed in: a dead
 * dwarf's civilization and the government of the site they held an office under are two entities
 * in two stores, and neither can see the other's seats. What this does is find the seats <em>in
 * what it was handed</em> — a holder is not searched for in an entity the caller did not name,
 * because a route that scanned every polity in the world to find one dead king is the per-tick
 * whole-world scan this project does not write.
 *
 * <h2>The two routes are one walk with one seat held back</h2>
 *
 * <p>{@link #byPromotion} is the same search as {@link #byDeath} — this figure, every seat of theirs
 * in the entities handed in, each through the one instruction — minus the seat they have just taken.
 * A promotion is a figure leaving everything they held <em>except</em> the office that promoted
 * them, and a death is that with nothing held back, so the exclusion is the whole of the difference
 * and it is one argument rather than two walks that would have to keep agreeing about what a seat
 * is (§2.8).
 *
 * <p><b>Neither route fills, and the difference is who is standing there when they return.</b> A
 * death hands its seats to next year's drain and nothing more (below). A promotion's seats are
 * resolved <em>now</em>, before the drain reaches its next entry, and the resolving is
 * {@link SuccessionPass}'s: this returns the vacated entities and the ids in the order they fell,
 * because a route that also filled would need the arms, the office table and the year, which is the
 * whole pass smuggled into a route.
 *
 * <h2>It does not fill, and that is the interregnum</h2>
 *
 * <p>Every seat this touches comes out vacant and queued, and nothing here resolves any of them:
 * there is no pass call, no arm, and no draw. A figure dying in year N has their seats resolved at
 * the head of that entity's step in year <em>N+1</em>, because the drain is what fills them and the
 * drain runs where the annual cycle puts it (§4.3). That year of vacancy is DF's behaviour and it
 * is produced by <em>placing</em> the drain rather than by writing a delay — filling at the death
 * site is the obvious tidy-up, and it deletes the interregnum silently.
 *
 * <p>Which is also why no year is passed in. A vacate is not dated — the seat keeps its holder as
 * its last holder and nothing else about it moves — and a route that took a year would be a route
 * that looked like it could decide when the seat is filled.
 */
public final class TenureEnd {
	private TenureEnd() {
	}

	/**
	 * <b>Route 1 of §5.</b> {@code dead} has died: every seat they were sitting in, in every entity
	 * handed in, is written empty and pushed onto that entity's queue.
	 *
	 * <p>Synchronous with the death and not deferred: a figure the ledger has buried is a figure the
	 * heir arm can no longer resolve, and a seat still naming them as its holder is an incumbent who
	 * is dead in one record and serving in another. What survives the vacate is the same figure as
	 * the seat's <em>last</em> holder, which is exactly the record next year's heir search reads
	 * (§6).
	 *
	 * <p>An entity the figure held nothing in comes back the record it was handed, not a copy — a
	 * death is not a write to every polity somebody belonged to.
	 *
	 * @param dead who died. Their liveness is the caller's to have decided; this is a route, and the
	 *        one thing it knows about the figure is that their tenures are over
	 * @param polities the entities to end their tenures in — what the caller's walk over the
	 *        figure's entity links resolved to, in whatever order it produced. Each is stepped
	 *        independently, so the answer does not depend on that order
	 * @return the same entities in the same order, each carrying its vacated seats and the entries
	 *         pushed for them. <b>All of them are the caller's to store</b>: an entity dropped here
	 *         keeps a dead figure in its seat, and dropping the one that was returned unchanged is
	 *         only harmless by accident
	 * @throws IllegalArgumentException if two of {@code polities} are the same entity. Both copies
	 *         would be vacated from the state before the death and only one of them can be stored,
	 *         so the other's queue entries are lost — silently, and looking exactly like a year in
	 *         which nobody qualified
	 */
	public static List<Polity> byDeath(FigureId dead, List<Polity> polities) {
		Objects.requireNonNull(dead, "dead");
		Objects.requireNonNull(polities, "polities");

		Set<EntityId> stepped = new LinkedHashSet<>();
		List<Polity> ended = new ArrayList<>(polities.size());
		List<SeatId> vacated = new ArrayList<>();

		for (Polity polity : polities) {
			Objects.requireNonNull(polity, "a polity");
			refuseSecondCopy(stepped, polity, dead);
			// Nothing is held back: a death is the promotion walk with no seat kept.
			ended.add(vacateSeatsOf(dead, Set.of(), polity, vacated));
		}

		return List.copyOf(ended);
	}

	/**
	 * <b>Route 2 of §5.</b> {@code promoted} has just taken {@code taken}: every <em>other</em> seat
	 * they are sitting in, in every entity handed in, is written empty and pushed onto that entity's
	 * queue.
	 *
	 * <p>DF's rule is that a successor holds one office, so the promotion is not complete until the
	 * offices they were already holding are open. Both halves of that are here and neither is
	 * elsewhere: the figure keeps the seat they were promoted into, and leaves the rest wherever the
	 * rest are — a general who becomes monarch is not a monarch who is still general, and a king who
	 * was mayor of a hillock leaves the mayoralty in an entity that lives in a different store.
	 *
	 * <p><b>The seats come back named because somebody has to resolve them.</b> The queues say which
	 * seats fell, but reading them back out would mean subtracting the entries that were already
	 * there, and the order they fell in is what the depth-first refill walks (§5). So the ids are
	 * returned beside the entities, and {@link SuccessionPass} is what offers them — this route
	 * ends tenures and holds no arm, no office table and no year, exactly as {@link #byDeath} does.
	 *
	 * @param promoted who has been promoted, and who is therefore leaving everything else
	 * @param taken the seat they have just taken and are keeping. Held back from the walk, and
	 *        checked against the record: a promotion whose figure is not sitting in the seat it names
	 *        is a caller that has lost track of which promotion this is, and the walk it would
	 *        produce is "every seat this figure holds", which is the death route wearing this one's
	 *        name
	 * @param polities the entities to end their other tenures in — the caller's walk over the
	 *        figure's entity links, including the entity {@code taken} belongs to
	 * @return the same entities in the same order, and the seats resigned in the order the walk found
	 *         them: entity by entity as handed in, each in its own seat order. <b>All of the entities
	 *         are the caller's to store</b>, for {@link #byDeath}'s reason
	 * @throws IllegalArgumentException if two of {@code polities} are the same entity, or if no
	 *         entity among them has {@code taken} with {@code promoted} sitting in it
	 */
	public static Resigned byPromotion(FigureId promoted, SeatId taken, List<Polity> polities) {
		Objects.requireNonNull(promoted, "promoted");
		Objects.requireNonNull(taken, "taken");
		Objects.requireNonNull(polities, "polities");

		if (!isSittingIn(promoted, taken, polities)) {
			throw new IllegalArgumentException(promoted.display() + " is resigning on promotion into "
					+ taken.display() + ", which they are not sitting in among the entities handed in; "
					+ "the seat being kept is what this route holds back, so a promotion that cannot "
					+ "find it would vacate every seat the figure holds and leave nobody promoted (§5)");
		}

		Set<EntityId> stepped = new LinkedHashSet<>();
		List<Polity> ended = new ArrayList<>(polities.size());
		List<SeatId> resigned = new ArrayList<>();

		for (Polity polity : polities) {
			Objects.requireNonNull(polity, "a polity");
			refuseSecondCopy(stepped, polity, promoted);
			ended.add(vacateSeatsOf(promoted, Set.of(taken), polity, resigned));
		}

		return new Resigned(List.copyOf(ended), List.copyOf(resigned));
	}

	/**
	 * What {@link #byPromotion} ended, which is a pair because the entities alone cannot say it.
	 *
	 * @param polities the entities as they stand after the resignations, in the order they were
	 *        handed in. Every one of them is the caller's to store
	 * @param seats the seats resigned, in the order the walk found them. The order is load-bearing:
	 *        it is the order the refill recurses in, and a caller that rebuilt the list from the
	 *        queues would get the entries that were already on them as well
	 */
	public record Resigned(List<Polity> polities, List<SeatId> seats) {
		public Resigned {
			polities = List.copyOf(Objects.requireNonNull(polities, "polities"));
			seats = List.copyOf(Objects.requireNonNull(seats, "seats"));
		}

		/** Whether the promotion opened nothing at all, which is the ordinary case. */
		public boolean isEmpty() {
			return seats.isEmpty();
		}

		@Override
		public String toString() {
			return seats.size() + " resigned across " + polities.size() + " entities";
		}
	}

	/**
	 * Every seat of {@code polity} that {@code figure} is sitting in and {@code keeping} does not
	 * name, vacated one at a time and appended to {@code vacated} in the entity's own seat order.
	 *
	 * <p>The ids are taken off the record as it stands before any of them is vacated, and the folds
	 * are then applied to the running state: reading the seat list again mid-walk would be reading a
	 * list the previous vacate rewrote. Two seats in one entity is the ordinary case — DF's kings
	 * hold their own generalship — and the second one is not a different event from the first.
	 */
	private static Polity vacateSeatsOf(FigureId figure, Set<SeatId> keeping, Polity polity,
			List<SeatId> vacated) {
		List<SeatId> held = new ArrayList<>();

		for (Seat seat : polity.seats()) {
			// Read the seat, never a roster or a link list (§2.8): who is sitting in it is what the
			// seat says. An inactive or superseded seat is vacated the same as any other — a figure
			// left in one would be an incumbent nothing can ever unseat, because the pass cannot see
			// the seat to offer it and the vacate refuses an empty one.
			if (seat.current().filter(figure::equals).isPresent() && !keeping.contains(seat.id())) {
				held.add(seat.id());
			}
		}

		Polity ended = polity;

		for (SeatId seat : held) {
			ended = ended.vacate(seat);
			vacated.add(seat);
		}

		return ended;
	}

	/** Whether {@code taken} is a seat of one of {@code polities} that {@code figure} is sitting in. */
	private static boolean isSittingIn(FigureId figure, SeatId taken, List<Polity> polities) {
		for (Polity polity : polities) {
			for (Seat seat : Objects.requireNonNull(polity, "a polity").seats()) {
				if (seat.id().equals(taken)) {
					return seat.current().filter(figure::equals).isPresent();
				}
			}
		}

		return false;
	}

	/**
	 * The refusal both routes make, for the reason {@link #byDeath} states: each copy is stepped from
	 * the state before the event and only one of them can be stored.
	 */
	private static void refuseSecondCopy(Set<EntityId> stepped, Polity polity, FigureId figure) {
		if (!stepped.add(polity.id())) {
			throw new IllegalArgumentException(polity.id().display() + " is named twice among the "
					+ "entities " + figure.display() + " is being taken out of; each copy would be "
					+ "vacated from the state before the event and only one can be stored, so the "
					+ "other's queue entries are lost (§5)");
		}
	}
}
