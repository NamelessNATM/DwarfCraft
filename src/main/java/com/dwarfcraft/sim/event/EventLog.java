package com.dwarfcraft.sim.event;

import com.dwarfcraft.sim.id.EventId;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Everything the world records as having happened, oldest first (§S6.2).
 *
 * <p>Read-only, and that is the whole surface: composition reads it to bring an author's subject
 * pool up to date and to resolve what that pool drew (§2.4), and whoever writes an event does it
 * through the ledger that owns the record rather than through the seam its readers hold. A
 * {@code record(Event)} here would let any reader append one.
 *
 * <h2>A list, read forwards once per author</h2>
 *
 * <p>§2.4's narrative engine filters the log by three membership tests, which is DF's own shape and
 * is kept — but it does it against a cursor ({@link com.dwarfcraft.sim.work.SubjectPool}) rather
 * than from the top, so the cost is the events logged since that author last looked and not one
 * pass over history per work.
 *
 * <p><b>{@link #event} is what makes that worth doing</b>, and implementations owe it a lookup
 * rather than a search. A pool holds ids, so composing resolves one id per work; an implementation
 * that answered by walking {@link #events()} would put back exactly the per-work pass the pool
 * exists to remove.
 *
 * <p><b>Nothing in this build produces events</b>, so every shipped scope answers {@link #none()}
 * and §2.4's narrative engine selects nothing in a generated world. That is the event ledger
 * missing, not the engine: when the ledger lands it implements this interface and the works that
 * come out of the next founding have subjects without anything downstream changing.
 */
public interface EventLog {
	/**
	 * Every event, oldest first.
	 *
	 * <p>Order is load-bearing and is the ledger's own: it is what decides the order a subject pool
	 * fills in, so a log that returned its rows in a different order on the next load would hand its
	 * authors a different pool than the one their earlier books came out of (§S10.1).
	 */
	List<Event> events();

	/**
	 * The event {@code id} points at, or empty for an id this log does not hold.
	 *
	 * <p>Empty is not an error. A subject pool is persisted and the log is not yet, so a pool can
	 * outlive the rows it was filled from; the engine treats an id that no longer resolves as a draw
	 * that missed and takes another ({@link com.dwarfcraft.sim.work.NarrativeReferences}).
	 */
	Optional<Event> event(EventId id);

	/** A world that has recorded nothing. What every scope answers until the ledger lands. */
	static EventLog none() {
		return of(List.of());
	}

	/**
	 * A log over a fixed list, held in memory and nowhere else.
	 *
	 * <p>For tests, and for the region-scoped stand-in a pass would carry if it produced events.
	 * Not a store: nothing here survives a save, and a caller that expected it to would be persisting
	 * through the read seam.
	 */
	static EventLog of(List<Event> events) {
		List<Event> held = List.copyOf(Objects.requireNonNull(events, "events"));
		Map<EventId, Event> index = new LinkedHashMap<>(held.size());

		for (Event event : held) {
			// Two rows under one id is a fixture or a ledger that has minted the same id twice, and it
			// makes the log disagree with itself about what an event was: the list would harvest one
			// event's cast and the lookup the other's. Refuse it here rather than pick.
			if (index.putIfAbsent(event.id(), event) != null) {
				throw new IllegalArgumentException("event log holds two events under "
						+ event.id().display());
			}
		}

		return new EventLog() {
			@Override
			public List<Event> events() {
				return held;
			}

			@Override
			public Optional<Event> event(EventId id) {
				return Optional.ofNullable(index.get(Objects.requireNonNull(id, "id")));
			}
		};
	}
}
