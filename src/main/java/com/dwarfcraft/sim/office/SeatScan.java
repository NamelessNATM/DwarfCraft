package com.dwarfcraft.sim.office;

import com.dwarfcraft.sim.id.EntityId;

import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Pass B — materialise and scan (§4.2): the step that turns an entity's declared offices into seats
 * and hands every later tier the only worklist it has.
 *
 * <h2>Creator and scanner in one, and that is not a simplification to tidy</h2>
 *
 * <p>An office is a declaration until this runs — a roster naming an id (§S3.6.3). This is where the
 * declaration becomes a record with an identity, which is what lets the <em>same</em> seat be
 * retried in year 41 that was vacant in year 40 rather than a fresh one being invented each pass.
 * Splitting the creation from the scan would put the two on either side of a question neither could
 * answer alone: which of an office's seats already exist is exactly what decides both how many to
 * allocate and which ones to enqueue.
 *
 * <p><b>An office this pass skips is invisible to the entire cascade.</b> The drain and the residue
 * walk what comes out of here, so a superseded office contributing no seat and no queue entry is not
 * a filter applied later — it is an absence at the only door.
 *
 * <h2>Only the shortfall</h2>
 *
 * <p>Existing seats are counted: an occupied one is counted and dropped, a vacant one is counted and
 * <em>enqueued</em>, and only the difference is allocated. Running this pass twice on one entity
 * therefore allocates nothing the second time, which is what makes it the annual step it is rather
 * than a founding step — a year's pass that re-materialised its seats would hand the residue a new
 * empty record every year and could never tell a seat nobody has filled from a seat nobody has yet
 * been asked to fill.
 *
 * <h2>Activation is set and never cleared</h2>
 *
 * <p>{@link #of} is handed the headcount the entity's requirement is read against, and a seat whose
 * office's threshold is met comes out active (§8.2). Once set it stays set (§8.1): a settlement
 * shrinking below the threshold un-seats nobody and un-activates nothing, so the flag is only ever
 * turned on here. <b>An inactive seat is a real record that no tier visits</b> — it is not enqueued,
 * and that pairing is the point of materialising it at all.
 */
public record SeatScan(List<Seat> seats, List<Seat.Vacant> vacancies, boolean receivedOffices) {
	/**
	 * How many seats one office declares.
	 *
	 * <p>DF reads this off the position raws and §3 says an office declaring several gets several
	 * indices; no office in this tree declares a count, so every shipped office is one seat and the
	 * shortfall arithmetic below is the general form with the demand it is handed today. Re-arms on
	 * an office template declaring a seat count — at which point this becomes a read off
	 * {@link Office} and nothing else in the loop changes.
	 */
	public static final int SEATS_PER_OFFICE = 1;

	public SeatScan {
		seats = List.copyOf(Objects.requireNonNull(seats, "seats"));
		vacancies = List.copyOf(Objects.requireNonNull(vacancies, "vacancies"));
	}

	/**
	 * Runs Pass B over one entity.
	 *
	 * @param entity the entity being stepped; every seat in {@code existing} must be one of its own,
	 *        because a pass that silently accepted somebody else's seat would count it against this
	 *        entity's shortfall and leave the real seat unallocated
	 * @param order the entity's declared offices in Pass A's order — least senior first (§4.1). The
	 *        order is carried into the queue, and it is what decides which seat spends the cascade's
	 *        first draw (§10)
	 * @param existing every seat this entity already has. Seats of an office not in {@code order} —
	 *        superseded, dropped from the roster, or named by no pack — are carried through
	 *        untouched: this pass materialises, and nothing in the tree deletes a seat
	 * @param population the headcount the population requirement is read against (§8.2)
	 * @param supersededOffices the offices of this entity that a different office's requirements have
	 *        retired (§8.3). <b>Per entity and not per seat</b>, because an office can be superseded
	 *        before it was ever materialised and that case is precisely the one where the skip does
	 *        the most: it produces no seat at all. Nothing in this tree sets it yet — the setter is
	 *        held on a template declaring a superseding office — and the skip is built regardless,
	 *        because the skip is what a later tier's invisibility is made of. Named for its subject
	 *        rather than as a bare adjective: an unqualified {@code superseded} is the word §2.4's
	 *        guard owns for one written work replacing another, and offices are a different subject
	 *        that should say so
	 */
	public static SeatScan of(EntityId entity, List<Office> order, List<Seat> existing,
			int population, Set<Identifier> supersededOffices) {
		Objects.requireNonNull(entity, "entity");
		Objects.requireNonNull(order, "order");
		Objects.requireNonNull(existing, "existing");
		Objects.requireNonNull(supersededOffices, "supersededOffices");

		if (population < 0) {
			throw new IllegalArgumentException("entity " + entity.display() + " is scanned against a "
					+ "population of " + population + "; a requirement is a headcount crossed, and "
					+ "nobody is 0");
		}

		Map<Identifier, List<Seat>> byOffice = index(entity, existing);

		List<Seat> seats = new ArrayList<>(existing.size() + order.size());
		List<Seat.Vacant> vacancies = new ArrayList<>();
		Set<Identifier> materialised = new LinkedHashSet<>();
		boolean receivedOffices = false;

		for (Office office : order) {
			if (supersededOffices.contains(office.id())) {
				continue;
			}

			if (!materialised.add(office.id())) {
				// A roster naming one office twice declares one office. Two entries would derive two
				// seats at index 0 of the same office, which is one id for two records.
				continue;
			}

			// Inside the loop rather than before it: an entity whose every declared office is
			// superseded received none of them, and an entity with no roster at all received none
			// either. The stamp says offices were materialised here, not that the pass ran.
			receivedOffices = true;

			List<Seat> present = byOffice.getOrDefault(office.id(), List.of());
			boolean met = office.isMetBy(population);

			for (Seat seat : present) {
				Seat scanned = met ? seat.activated() : seat;

				seats.add(scanned);
				enqueue(scanned, vacancies);
			}

			// The shortfall, at the indices nothing occupies. Counting alone would be enough while
			// the seats present are always 0 and 1 of them, but a seat's id is derived from its
			// index, so allocating a taken index is not a duplicate record — it is one id naming two.
			int index = 0;

			for (int allocated = present.size(); allocated < SEATS_PER_OFFICE; allocated++) {
				while (occupies(present, index)) {
					index++;
				}

				Seat.Vacant fresh = Seat.materialised(entity, office.id(), index);

				if (met) {
					fresh = fresh.activated();
				}

				index++;
				seats.add(fresh);
				enqueue(fresh, vacancies);
			}
		}

		for (Seat seat : existing) {
			if (!materialised.contains(seat.office())) {
				seats.add(seat);
			}
		}

		return new SeatScan(seats, vacancies, receivedOffices);
	}

	/** The seats of {@code office} this scan came out holding, in index order. */
	public List<Seat> seatsOf(Identifier office) {
		Objects.requireNonNull(office, "office");

		return seats.stream().filter(seat -> seat.office().equals(office)).toList();
	}

	private static void enqueue(Seat seat, List<Seat.Vacant> vacancies) {
		// The active gate sits here, at the enqueue, rather than at each tier's entry. DF asks it per
		// seat as the cascade opens; asking it once as the worklist is built is the same question
		// with one asker, and it is what makes "a seat no tier visits" a property of the queue
		// instead of a check three tiers have to keep agreeing on. No draw rides on it either way —
		// an inactive seat is refused before the cascade spends anything (§1.4).
		if (seat instanceof Seat.Vacant vacant && vacant.active()) {
			vacancies.add(vacant);
		}
	}

	private static boolean occupies(List<Seat> present, int index) {
		for (Seat seat : present) {
			if (seat.index() == index) {
				return true;
			}
		}

		return false;
	}

	private static Map<Identifier, List<Seat>> index(EntityId entity, List<Seat> existing) {
		Map<Identifier, List<Seat>> byOffice = new LinkedHashMap<>();

		for (Seat seat : existing) {
			if (!seat.entity().equals(entity)) {
				throw new IllegalArgumentException("seat " + seat + " was handed to " + entity.display()
						+ "'s pass; a seat belongs to the entity that materialised it, and counting "
						+ "somebody else's against this entity's shortfall would leave a seat "
						+ "unallocated on both sides");
			}

			byOffice.computeIfAbsent(seat.office(), office -> new ArrayList<>()).add(seat);
		}

		for (Map.Entry<Identifier, List<Seat>> entry : byOffice.entrySet()) {
			List<Seat> seats = entry.getValue();

			seats.sort(Comparator.comparingInt(Seat::index));

			for (int i = 1; i < seats.size(); i++) {
				if (seats.get(i).index() == seats.get(i - 1).index()) {
					throw new IllegalArgumentException(entity.display() + " holds two seats at index "
							+ seats.get(i).index() + " of " + entry.getKey() + "; a seat's id is "
							+ "derived from that triple (§60.1), so these are two records under one "
							+ "identity and no later pass could tell which one it filled");
				}
			}
		}

		return byOffice;
	}
}
