package com.dwarfcraft.sim.office;

import com.dwarfcraft.sim.id.EntityId;
import com.dwarfcraft.sim.id.SeatId;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * The seat state as the pass is walking it, which is more than one entity because a resignation is
 * (§5, §4.3).
 *
 * <h2>Why the pass's state stopped being one entity's</h2>
 *
 * <p>Every other step of the pass is about the entity being stepped and could be written against a
 * map of its seats. Route 2 cannot: a general promoted to monarch may also be mayor of a hillock,
 * and the mayoralty is a seat of a site government that lives in a different store and is stepped
 * from a different place in the annual cycle. The refill is <em>immediate</em> and depth-first, so
 * the seat that opens over there has to be resolvable here, in this call, which means its entity's
 * record has to be in the room.
 *
 * <p><b>So this is the room, and it is deliberately not a store.</b> It holds the entities the
 * caller's link walk handed the pass and no others — the same rule {@link TenureEnd#byDeath} is
 * written to, for the same reason: a pass that could reach every polity in the world to find one
 * promotee's second office is the whole-world scan this project does not write. An office held in an
 * entity the caller did not name is not resigned, and the honest consequence is that the caller's
 * walk is what decides how far a promotion reaches.
 *
 * <h2>Mutable, and only for the length of one call</h2>
 *
 * <p>{@link Polity} is a record and every write here produces a new one; what this holds is which
 * one is current. Nothing outside {@link SuccessionPass#of} ever sees it, nothing stores it, and the
 * pass hands back the immutable results at the end. The alternative — folding a map of entities
 * through every step — is the same state with the update spelled out at each of eight call sites,
 * and the drain's own note about reading the seat as it stands <em>now</em> is exactly the mistake
 * that shape invites.
 */
final class Realm {
	private final EntityId stepping;
	private final Offices offices;

	/** The current record of each entity, the stepped one first and the rest as they were handed in. */
	private final Map<EntityId, Polity> polities = new LinkedHashMap<>();

	/**
	 * Which entity each seat belongs to. {@link SeatId} is a derived hash and carries no entity, and
	 * every seat that will exist during the pass exists by the time this is built — Pass B has
	 * already materialised the shortfall and nothing in this tree deletes a seat — so the index is
	 * built once and the writes below only ever replace a record under an id already in it.
	 */
	private final Map<SeatId, EntityId> owners = new LinkedHashMap<>();

	private Realm(Polity stepping, List<Polity> elsewhere, Offices offices) {
		this.stepping = stepping.id();
		this.offices = offices;

		admit(stepping);

		for (Polity polity : elsewhere) {
			admit(Objects.requireNonNull(polity, "an entity elsewhere"));
		}
	}

	/**
	 * The room for one pass: the entity being stepped, as Pass B left it, and the others the caller
	 * named.
	 *
	 * @throws IllegalArgumentException if an entity appears twice, or if the stepped entity is also
	 *         named among the others. Two records of one entity is two answers to who is sitting in
	 *         its seats, and the caller can only store one of them — which is
	 *         {@link TenureEnd#byDeath}'s refusal, arriving here because this is where a second copy
	 *         would first be read
	 */
	static Realm of(Polity stepping, List<Polity> elsewhere, Offices offices) {
		Objects.requireNonNull(stepping, "stepping");
		Objects.requireNonNull(elsewhere, "elsewhere");
		Objects.requireNonNull(offices, "offices");

		return new Realm(stepping, elsewhere, offices);
	}

	/** The entity being stepped, as it stands. What the pass returns its seats and queue off. */
	Polity stepping() {
		return polities.get(stepping);
	}

	/**
	 * The other entities, as they stand, in the order they were handed in. Every one of them is the
	 * caller's to store: a promotion resigns seats over there, and an entity dropped here keeps a
	 * figure in a seat they no longer hold anywhere else.
	 */
	List<Polity> elsewhere() {
		List<Polity> others = new ArrayList<>(polities.size() - 1);

		for (Map.Entry<EntityId, Polity> entry : polities.entrySet()) {
			if (!entry.getKey().equals(stepping)) {
				others.add(entry.getValue());
			}
		}

		return List.copyOf(others);
	}

	/** Every entity in the room, stepped one first — what {@link TenureEnd#byPromotion} walks. */
	List<Polity> all() {
		return List.copyOf(polities.values());
	}

	/**
	 * Takes back what a route returned. The list is the one {@link #all()} produced, so it names the
	 * same entities in the same order and the ids are already known here.
	 */
	void replace(List<Polity> ended) {
		for (Polity polity : Objects.requireNonNull(ended, "ended")) {
			EntityId id = Objects.requireNonNull(polity, "an entity").id();

			if (!polities.containsKey(id)) {
				throw new IllegalArgumentException(id.display() + " came back from a route that was "
						+ "not handed it; the entities in the room are fixed for the length of a pass, "
						+ "and one arriving mid-walk has seats no scan ever saw");
			}

			polities.put(id, polity);
		}
	}

	/**
	 * The seat {@code id} names <em>in {@code entity}</em>, or empty. Scoped to one entity because
	 * the two callers that ask — the drain and the residue — are asking about the entity being
	 * stepped, and an id that resolves in a different one is a queue belonging to somebody else
	 * rather than a seat this pass may touch (§4.3).
	 */
	Optional<Seat> seatOf(EntityId entity, SeatId id) {
		if (!entity.equals(owners.get(id))) {
			return Optional.empty();
		}

		return find(polities.get(entity), id);
	}

	/** Somebody has taken a seat: the entity that owns it carries the held record from here on. */
	void seat(Seat.Held held) {
		EntityId owner = ownerOf(held.id());

		polities.put(owner, polities.get(owner).with(held));
	}

	/**
	 * The seat {@code id} names, offered as an opening in {@code year}, or empty if no arm may be
	 * asked about it.
	 *
	 * <p>Four ways to be empty, and every one of them is an absence rather than a rule (§4.2): the
	 * seat is already held, it is inactive, its entity has superseded or dropped the office, or no
	 * pack ships the office at all. That is Pass B's own skip list, asked of an entity that has had
	 * no Pass B this year — the entities elsewhere are stepped in their own step, and a promotion
	 * reaching into one may not fill a seat their own pass would not have visited.
	 *
	 * <p><b>The year is the stepping entity's, not the owner's.</b> A resignation happens in the year
	 * the pass is running, whatever year the record of the entity it reaches into was last stepped
	 * to; liveness and childhood are questions about the year the seat actually opened.
	 */
	Optional<Opening> opening(SeatId id, int year) {
		Polity owner = polities.get(ownerOf(id));

		if (!(find(owner, id).orElseThrow() instanceof Seat.Vacant vacant) || !vacant.active()
				|| owner.supersededOffices().contains(vacant.office())
				|| !owner.positions().contains(vacant.office())) {
			return Optional.empty();
		}

		return offices.get(vacant.office())
				.map(office -> new Opening(vacant, office, owner.seats(), year));
	}

	private EntityId ownerOf(SeatId id) {
		EntityId owner = owners.get(Objects.requireNonNull(id, "id"));

		if (owner == null) {
			throw new IllegalArgumentException("seat " + id.display() + " belongs to no entity in "
					+ "this pass; nothing deletes a seat and no entity joins mid-walk, so the id was "
					+ "derived somewhere else and writing to it here would touch nothing");
		}

		return owner;
	}

	private void admit(Polity polity) {
		if (polities.put(polity.id(), polity) != null) {
			throw new IllegalArgumentException(polity.id().display() + " is in this pass twice; two "
					+ "records of one entity are two answers to who is sitting in its seats, and only "
					+ "one of them can be stored (§5)");
		}

		for (Seat seat : polity.seats()) {
			owners.put(seat.id(), polity.id());
		}
	}

	private static Optional<Seat> find(Polity polity, SeatId id) {
		for (Seat seat : polity.seats()) {
			if (seat.id().equals(id)) {
				return Optional.of(seat);
			}
		}

		return Optional.empty();
	}

	@Override
	public String toString() {
		return "realm of " + stepping.display() + " and " + (polities.size() - 1) + " others";
	}
}
