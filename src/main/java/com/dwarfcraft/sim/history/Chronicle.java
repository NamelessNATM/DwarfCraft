package com.dwarfcraft.sim.history;

import java.util.Objects;

/**
 * A scope's handle on world-scale state (§A8): what the spans say now, and the writes that change
 * them.
 *
 * <p><b>The handle is not the state.</b> {@link #state()} returns the immutable {@link WorldHistory}
 * and every question is asked of that, so §A8.2's rule — every query takes the year it asks about —
 * stays enforced in exactly one place and cannot be re-implemented here with a "now" overload. What
 * this type adds is the other half: a pass that resolves a dead king has somewhere to say so.
 *
 * <p><b>{@code state()} is re-read, not captured.</b> A scope holding a handle asks it each year and
 * sees what the years before it wrote. A scope holding a {@code WorldHistory} sees the world as it
 * stood when the scope was built, which for a five-hundred-year pre-history is the founding — every
 * reign ended in year 3 invisible to year 4, and the last write of the run silently the only one
 * that survives. That is the bug this interface exists to make unrepresentable.
 *
 * <p>Writes are stated as records rather than as "replace the history with this", because a caller
 * that could swap the whole structure could also drop the part of it that another stage wrote in the
 * same year. Each {@code record} merges into whatever {@code state()} says at the moment of the call.
 */
public interface Chronicle {
	/** The world's spans as they stand. Immutable; every question it answers takes a year (§A8.2). */
	WorldHistory state();

	/** Records {@code civilization}, replacing any record under the same id. */
	void record(Civilization civilization);

	/**
	 * Records {@code reign}, replacing the same ruler's reign over the same civilization — which is
	 * what makes ending a reign an update to the record that exists rather than a second,
	 * contradictory one (§A8.3).
	 */
	void record(Reign reign);

	/**
	 * Records {@code incumbency}, replacing the same holder's tenure of the same office — the same
	 * shape as a reign, and for the same reason: leaving an office updates the record that says the
	 * holder took it.
	 */
	void record(Incumbency incumbency);

	/** Records {@code war}, replacing any record under the same id. */
	void record(War war);

	/**
	 * Records {@code link}, replacing the same figure's link of the same kind to the same entity —
	 * the same shape as a reign, and for the same reason (§59.7).
	 */
	void record(FigureEntityLink link);

	/**
	 * A scope with no world-scale state: it reads empty and refuses to be written to.
	 *
	 * <p>It throws rather than discarding, because a dropped reign is not a smaller version of the
	 * same world — it is a world whose succession stopped without anything saying so. A scope that
	 * expects to be written to declares a chronicle; one that does not gets told when something tried.
	 */
	static Chronicle none() {
		return NoChronicle.INSTANCE;
	}

	/**
	 * A chronicle over {@code seed} that keeps its writes in memory and nowhere else.
	 *
	 * <p>For a scope whose writes are committed by its own path — a region worker's scratch buffer —
	 * and for tests. Not for anything that expects to survive a save on its own.
	 */
	static Chronicle inMemory(WorldHistory seed) {
		Objects.requireNonNull(seed, "seed");

		return new Chronicle() {
			private WorldHistory history = seed;

			@Override
			public WorldHistory state() {
				return history;
			}

			@Override
			public void record(Civilization civilization) {
				history = history.with(civilization);
			}

			@Override
			public void record(Reign reign) {
				history = history.with(reign);
			}

			@Override
			public void record(Incumbency incumbency) {
				history = history.with(incumbency);
			}

			@Override
			public void record(War war) {
				history = history.with(war);
			}

			@Override
			public void record(FigureEntityLink link) {
				history = history.with(link);
			}

			@Override
			public String toString() {
				return "Chronicle[in memory, " + history.civilizations().size() + " civilizations, "
						+ history.reigns().size() + " reigns, " + history.wars().size() + " wars]";
			}
		};
	}

	/** The empty chronicle. Stateless, so it is a singleton without holding any world's data. */
	enum NoChronicle implements Chronicle {
		INSTANCE;

		@Override
		public WorldHistory state() {
			return WorldHistory.EMPTY;
		}

		@Override
		public void record(Civilization civilization) {
			throw refuse("civilization " + civilization.id().display());
		}

		@Override
		public void record(Reign reign) {
			throw refuse("reign of " + reign.ruler().display() + " over " + reign.civ().display());
		}

		@Override
		public void record(Incumbency incumbency) {
			throw refuse(incumbency.holder().display() + " in " + incumbency.position() + " of "
					+ incumbency.civ().display());
		}

		@Override
		public void record(War war) {
			throw refuse("war " + war.id().display());
		}

		@Override
		public void record(FigureEntityLink link) {
			throw refuse(link.figure().display() + " " + link.kind().getSerializedName() + " of "
					+ link.entity().display());
		}

		private static UnsupportedOperationException refuse(String what) {
			return new UnsupportedOperationException("cannot record " + what
					+ ": this scope has no world history to write to (§A8.1). A scope whose stages "
					+ "write world-scale state must declare a chronicle rather than inherit the empty "
					+ "default");
		}

		@Override
		public String toString() {
			return "Chronicle[none]";
		}
	}
}
