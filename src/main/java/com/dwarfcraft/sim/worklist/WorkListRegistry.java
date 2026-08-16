package com.dwarfcraft.sim.worklist;

import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Who fills each named list and who reads it (§A3). The registry the stage machine runs over.
 *
 * <p><b>Stages do not reach into the ledgers; they consume named lists.</b> This class is that
 * indirection made concrete: producers and consumers register against a {@link WorkListKey} and
 * never against each other, so adding a list, or a consumer for one, is a registration and not an
 * edit to anything that already runs. The stage ordering is an execution order over this, not the
 * architecture.
 *
 * <p><b>Membership is derived at rebuild, never assigned.</b> {@link #rebuild} asks every producer
 * again, every year, and returns a fresh snapshot. There is no membership set held between years,
 * which is why a figure who became a beast this year is on {@code beast} and off {@code civ_actor}
 * next year with nothing having called a removal — the old list was not edited, it was replaced.
 *
 * <p>Immutable and thread-safe once built: rebuilding takes nothing from this but the producers, so
 * the same registry serves global scope on the server thread and a region catch-up on a worker.
 * Wiring errors are refused at {@link Builder#build()}, which is the last moment before the machine
 * would otherwise start running a stage against a list nobody fills.
 */
public final class WorkListRegistry {
	private final Map<Identifier, WorkListProducer<?>> producers;

	/**
	 * The lists somebody reads, in registration order. Only these are built (§A3).
	 *
	 * <p><b>Ordered, and copied into an ordered map rather than {@code Set.copyOf} (§S7.7).</b> This
	 * is what {@link #rebuild} walks, so it is the order the lists are built in and therefore the
	 * order the shuffle stage draws them in. The immutable collections iterate in an order salted per
	 * JVM run, which made a founding's relationships differ between two runs of one seed while every
	 * count stayed identical — the lists all got shuffled, each from a different offset in the
	 * stage's stream.
	 */
	private final Set<Identifier> consumed;

	private WorkListRegistry(Map<Identifier, WorkListProducer<?>> producers, Set<Identifier> consumed) {
		this.producers = new LinkedHashMap<>(producers);
		this.consumed = new LinkedHashSet<>(consumed);
	}

	public static Builder builder() {
		return new Builder();
	}

	/** The lists that will be built by a rebuild: the ones with both a producer and a consumer. */
	public Set<Identifier> built() {
		return Collections.unmodifiableSet(consumed);
	}

	public boolean produces(WorkListKey<?> key) {
		return producers.containsKey(Objects.requireNonNull(key, "key").id());
	}

	/**
	 * Builds every consumed list for {@code scope} as of {@code year}.
	 *
	 * <p>Called once per year per scope. Producers see the durable state as it stands at the moment
	 * of the call and nothing else; two rebuilds of an unchanged world produce equal snapshots, and
	 * a rebuild after a promotion produces a different one without either rebuild knowing that a
	 * promotion happened.
	 */
	public WorkListSnapshot rebuild(WorkListScope scope, int year) {
		Objects.requireNonNull(scope, "scope");
		Map<Identifier, WorkList<?>> built = new LinkedHashMap<>(consumed.size());

		for (Identifier id : consumed) {
			built.put(id, build(producers.get(id), scope, year));
		}

		return new WorkListSnapshot(scope.name(), year, built);
	}

	/**
	 * As above, for {@code only} — the entity lists, or the actor lists, when the machine builds
	 * them in separate stages (§A4).
	 *
	 * <p>A key nobody consumes is skipped rather than refused, exactly as it is in a whole rebuild.
	 * A build stage names the lists it is responsible for, and whether anything reads them is the
	 * consumers' business: refusing here would make declaring a stage depend on a registration
	 * somewhere else, which is the coupling §A3 removes.
	 */
	public WorkListSnapshot rebuild(WorkListScope scope, int year, Collection<WorkListKey<?>> only) {
		Objects.requireNonNull(scope, "scope");
		Set<Identifier> wanted = new LinkedHashSet<>();

		for (WorkListKey<?> key : only) {
			wanted.add(Objects.requireNonNull(key, "key").id());
		}

		Map<Identifier, WorkList<?>> built = new LinkedHashMap<>(wanted.size());

		for (Identifier id : consumed) {
			if (wanted.contains(id)) {
				built.put(id, build(producers.get(id), scope, year));
			}
		}

		return new WorkListSnapshot(scope.name(), year, built);
	}

	private static <T> WorkList<T> build(WorkListProducer<T> producer, WorkListScope scope, int year) {
		WorkListKey<T> key = producer.produces();
		List<T> members = new ArrayList<>(producer.produce(scope, year));

		try {
			return new WorkList<>(key, members);
		} catch (IllegalArgumentException e) {
			// Fail loudly, and name the producer: the list is what every consumer of it will read,
			// and "some list is malformed" is not enough to find which system built it wrong.
			throw new IllegalArgumentException("producer " + producer.getClass().getName()
					+ " filled " + key + " for " + scope.name() + " in year " + year
					+ " with something it cannot hold", e);
		}
	}

	@Override
	public String toString() {
		return "WorkListRegistry" + consumed;
	}

	/** Collects registrations and checks them once, at {@link #build()}. */
	public static final class Builder {
		private final Map<Identifier, WorkListProducer<?>> producers = new LinkedHashMap<>();
		private final Set<Identifier> consumed = new LinkedHashSet<>();

		/** Who names each consumed list, kept only to say so in the failure message. */
		private final Map<Identifier, String> consumers = new LinkedHashMap<>();

		private Builder() {
		}

		/**
		 * Registers what fills a list. One producer per list: two would mean the list's contents
		 * depend on registration order, and the loser would be silently dropped.
		 */
		public Builder produce(WorkListProducer<?> producer) {
			Objects.requireNonNull(producer, "producer");
			WorkListKey<?> key = producer.produces();
			WorkListProducer<?> existing = producers.putIfAbsent(key.id(), producer);

			if (existing != null) {
				throw new IllegalArgumentException("work-list " + key + " already has a producer ("
						+ existing.getClass().getName() + "); one list, one producer");
			}

			return this;
		}

		/** Registers what reads lists. Registering twice for the same list is harmless. */
		public Builder consume(WorkListConsumer consumer) {
			Objects.requireNonNull(consumer, "consumer");

			for (WorkListKey<?> key : consumer.consumes()) {
				Objects.requireNonNull(key, "consumed key");
				consumed.add(key.id());
				consumers.merge(key.id(), consumer.name(), (first, next) -> first + ", " + next);
			}

			return this;
		}

		/**
		 * @throws IllegalStateException if anything consumes a list nothing produces — the wiring
		 *         error that would otherwise run for centuries as an empty list
		 */
		public WorkListRegistry build() {
			for (Identifier id : consumed) {
				if (!producers.containsKey(id)) {
					throw new IllegalStateException("work-list " + id + " is consumed by "
							+ consumers.get(id) + " but nothing produces it; a stage reading a list "
							+ "nobody fills would run for centuries and record nothing");
				}
			}

			return new WorkListRegistry(producers, consumed);
		}
	}
}
