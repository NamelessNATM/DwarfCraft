package com.dwarfcraft.sim.office;

import com.dwarfcraft.sim.id.EntityId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SeatId;
import com.dwarfcraft.sim.id.SimIdCodecs;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.resources.Identifier;

import java.util.Objects;
import java.util.Optional;

/**
 * One place to sit: an {@link Office} of one entity, materialised, with whoever is in it and whoever
 * was in it last (§60.1).
 *
 * <h2>A vacancy is a value on a record, not the absence of one</h2>
 *
 * <p><b>This falsifies a claim two shipped classes carry</b> ({@link
 * com.dwarfcraft.sim.history.Incumbency}, {@link com.dwarfcraft.sim.site.SiteGovernment}) and a
 * third that was deleted for it (F3.2's {@code Vacancy}): that an empty office is the absence of a
 * record,
 * because storing a row per empty seat would be a permanently resident structure saying nothing. It
 * says two things, and the model that omitted it could state neither.
 *
 * <p>The first is the <em>distinction</em>. An office nobody has materialised a seat for and a seat
 * that exists and is empty are different states, and the difference is load-bearing: the pass
 * allocates only the shortfall and skips superseded offices, and an office it skips is invisible to
 * everything downstream (§4.2). An absence cannot tell those apart, because both are nothing.
 *
 * <p>The second is {@link #lastHolder()}. A seat that has never been sat in and a seat somebody was
 * carried out of are the same absence under the old model, and they are the input to different
 * arms — the heir search switches on the departing holder (§6), and a record that discards them has
 * nothing to search from.
 *
 * <h2>Three states, and the type is which one</h2>
 *
 * <p>Never held is a {@link Vacant} with no last holder, vacated is a {@link Vacant} with one, and
 * held is a {@link Held}. The fourth state — somebody sitting in a seat whose last holder is
 * <em>somebody else</em> — is not rejected here, it is absent: {@link Held} carries one figure, and
 * {@link #current()} and {@link #lastHolder()} are two readings of it rather than two fields that
 * could disagree. A state with no field to live in cannot be written by a bug, and does not have to
 * be checked for by anything downstream of one.
 *
 * <h2>Install refuses an occupied seat, and refuses it by not existing there</h2>
 *
 * <p>DF's install is unconditional: it writes current holder and last holder together over whatever
 * was in the seat, so a caller reaching it on an occupied seat loses the incumbent with nothing
 * recording that it happened (§1.7). Every DF caller that does reach it that way is on a path this
 * tree does not build — live-play unit teardown, the battle resolver, the intrigue driver — so the
 * behaviour is unreachable here and its only possible effect would be to lose a holder silently.
 *
 * <p><b>So {@code install} is declared on {@link Vacant} and nowhere else, and there is no
 * expression in this language that offers it an occupied seat.</b> The same shape retires the other
 * half of the pair: {@link Held#vacate()} is the only vacate, so ending a tenure nobody is serving
 * is unwritable too. What was a guard clause and a thrown exception in V0.2 is now a method that is
 * not there — which is the difference between a rule the build enforces at the moment of the mistake
 * and a rule it enforces at the moment of the run, and the succession pass is a thing that runs
 * three hundred times before anybody looks at it.
 *
 * <p>Replacing a holder is therefore {@code held.vacate().install(successor)} and can be nothing
 * else, which is exactly the sequence that leaves the departing figure in {@link #lastHolder()} for
 * the heir arm to search from.
 *
 * <h2>The id is not a field</h2>
 *
 * <p>{@link #id()} recomputes from the three components that name the seat, and nothing stores the
 * answer (see {@link SeatId}). A seat is therefore identified by what it <em>is</em> rather than by
 * when it was created, and two workers that materialise the same seat independently agree without
 * coordinating. It is the same id on both states: a succession does not produce a different seat.
 */
public sealed interface Seat permits Seat.Vacant, Seat.Held {
	/**
	 * What goes on disk. One shape for both states, holding the pair {@link #current()} and {@link
	 * #lastHolder()} read off whichever state this is, because <b>which state a seat is in is a fact
	 * about who is in it and must not be stored a second time as a tag</b> (§2.8): a row saying
	 * "vacant" beside a row saying who is sitting there is two answers, and the reader would have to
	 * pick one.
	 *
	 * <p>Reading is the one place the fourth state can arrive, because a file is the one input no
	 * writer of ours produced. It is refused rather than repaired — a seat naming two different
	 * figures has already lost the information that would say which of them is right.
	 */
	Codec<Seat> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			SimIdCodecs.ENTITY.fieldOf("entity").forGetter(Seat::entity),
			Identifier.CODEC.fieldOf("office").forGetter(Seat::office),
			Codec.INT.fieldOf("index").forGetter(Seat::index),
			SimIdCodecs.FIGURE.optionalFieldOf("current").forGetter(Seat::current),
			SimIdCodecs.FIGURE.optionalFieldOf("last_holder").forGetter(Seat::lastHolder),
			Codec.BOOL.fieldOf("active").forGetter(Seat::active))
			.apply(instance, Seat::readBack));

	/**
	 * Who holds the office open — a civilization or a site government, because the pass is universal
	 * over entities that declare offices, which is both of them (§60.2).
	 */
	EntityId entity();

	/**
	 * The id the roster declared. Unresolved for {@link com.dwarfcraft.sim.history.Incumbency}'s
	 * reason: the roster names offices, and an office the pack has since dropped is an absence at use
	 * rather than a record that cannot load (§S3.6.3).
	 */
	Identifier office();

	/** Which of this office's seats this is, from 0. An office declaring several gets several. */
	int index();

	/**
	 * Whether the entity has met what the office requires — for us the population threshold (§8.2).
	 * Sticky: nothing un-qualifies a seat once it has qualified (§8.1), so there is no writer that
	 * clears it.
	 */
	boolean active();

	/** The figure sitting in it, or empty. */
	Optional<FigureId> current();

	/**
	 * The figure who most recently sat in it, retained when the seat is vacated, and empty only on a
	 * seat nobody has ever held.
	 */
	Optional<FigureId> lastHolder();

	/**
	 * The entity has met what the office requires. Idempotent, and there is no counterpart: a
	 * requirement met once is never unmet, so a settlement shrinking un-seats nobody (§8.1).
	 *
	 * <p>Returns the state it was handed, narrowed on each implementation, so activating a seat does
	 * not cost the caller what it knew about who was in it.
	 */
	Seat activated();

	/**
	 * A seat with nobody in it and nobody ever in it, inactive until the entity meets what the office
	 * asks. What the pass allocates for the shortfall between an office's declared seats and the seats
	 * that already exist (§4.2).
	 *
	 * <p>Inactive is the honest starting value rather than a pessimistic one: activation is a
	 * comparison against a population the allocator has not been handed, and a seat that defaulted to
	 * active would be one the cascade fills before the settlement that owes it exists.
	 */
	static Vacant materialised(EntityId entity, Identifier office, int index) {
		return new Vacant(entity, office, index, Optional.empty(), false);
	}

	/** What names this seat, recomputed rather than stored (§60.1). */
	default SeatId id() {
		return SeatId.of(entity(), office(), index());
	}

	/** Whether nobody is sitting in it. Read the seat for this, never the roster or liveness (§2.8). */
	default boolean isVacant() {
		return this instanceof Vacant;
	}

	/**
	 * Whether anybody has ever sat in it. The distinction a model of vacancy-as-absence cannot make,
	 * and the one the heir arm needs before it has a departing holder to search from.
	 */
	default boolean wasEverHeld() {
		return lastHolder().isPresent();
	}

	/**
	 * The state a seat is read back into, chosen by who the record says is in it and by nothing else.
	 *
	 * @throws IllegalArgumentException if the row names a current holder who is not also its last
	 *         holder. No writer here can produce that pair — {@link Vacant#install} writes one figure
	 *         into both readings — so a file carrying it is a file that has been edited or corrupted,
	 *         and loading it as though the disagreement were resolvable would be inventing the answer
	 */
	private static Seat readBack(EntityId entity, Identifier office, int index,
			Optional<FigureId> current, Optional<FigureId> lastHolder, boolean active) {
		if (current.isEmpty()) {
			return new Vacant(entity, office, index, lastHolder, active);
		}

		if (!current.equals(lastHolder)) {
			throw new IllegalArgumentException("seat " + index + " of " + office + " is held by "
					+ current.get().display() + " but names " + lastHolder.map(FigureId::display)
							.orElse("nobody")
					+ " as its last holder; taking office writes one figure into both, so an occupied "
					+ "seat's last holder is whoever is sitting in it (§1.7)");
		}

		return new Held(entity, office, index, current.get(), active);
	}

	/** Shared by both states, because an index is which seat this is however full it is. */
	private static void checkIndex(Identifier office, int index) {
		if (index < 0) {
			throw new IllegalArgumentException("seat " + index + " of " + office + "; an index is "
					+ "which of an office's seats this is and the first one is 0");
		}
	}

	/**
	 * A seat with nobody in it: either one nobody has ever held, or one whose holder has left.
	 *
	 * <p><b>This is the only state that has an {@link #install}</b>, and that is the whole of §3's
	 * divergence from DF (see the class note). A seat is filled from here or it is not filled.
	 *
	 * @param lastHolder who left it, or empty on a seat nobody has ever sat in. The pair is what the
	 *        heir arm switches on
	 */
	record Vacant(EntityId entity, Identifier office, int index, Optional<FigureId> lastHolder,
			boolean active) implements Seat {
		public Vacant {
			Objects.requireNonNull(entity, "entity");
			Objects.requireNonNull(office, "office");
			Objects.requireNonNull(lastHolder, "lastHolder");
			checkIndex(office, index);
		}

		/** Empty, and not a field: a vacant seat is vacant by being one. */
		@Override
		public Optional<FigureId> current() {
			return Optional.empty();
		}

		/**
		 * {@code figure} takes the seat. Current holder and last holder are written together, which is
		 * DF's install instruction and the whole of it — here they are written together by being one
		 * value.
		 */
		public Held install(FigureId figure) {
			Objects.requireNonNull(figure, "figure");

			return new Held(entity, office, index, figure, active);
		}

		@Override
		public Vacant activated() {
			return active ? this : new Vacant(entity, office, index, lastHolder, true);
		}

		@Override
		public String toString() {
			return office + "#" + index + " of " + entity.display() + " ("
					+ lastHolder.map(figure -> "vacant, last held by " + figure.display())
							.orElse("never held")
					+ (active ? ")" : ", inactive)");
		}
	}

	/**
	 * A seat somebody is sitting in.
	 *
	 * @param holder the figure in it, which is both {@link #current()} and {@link #lastHolder()}.
	 *        <b>One field, so the two can never disagree</b> — see the class note on the fourth state
	 */
	record Held(EntityId entity, Identifier office, int index, FigureId holder, boolean active)
			implements Seat {
		public Held {
			Objects.requireNonNull(entity, "entity");
			Objects.requireNonNull(office, "office");
			Objects.requireNonNull(holder, "holder");
			checkIndex(office, index);
		}

		@Override
		public Optional<FigureId> current() {
			return Optional.of(holder);
		}

		@Override
		public Optional<FigureId> lastHolder() {
			return Optional.of(holder);
		}

		/**
		 * The holder leaves — by death, deposition, resignation or the entity's dissolution. The seat
		 * and its last holder both survive; that is what the record is for, and it is what makes this
		 * the only step that can precede a successor taking the seat.
		 *
		 * <p><b>Not public, and that is the second half of §5's one instruction.</b> Leaving a seat
		 * and pushing it onto the entity's queue are one event, and {@link Polity#vacate} is where
		 * the pair is written; a route that could reach this directly could write the first half and
		 * not the second, which is a vacancy nothing resolves and nothing reports.
		 */
		Vacant vacate() {
			return new Vacant(entity, office, index, Optional.of(holder), active);
		}

		@Override
		public Held activated() {
			return active ? this : new Held(entity, office, index, holder, true);
		}

		@Override
		public String toString() {
			return office + "#" + index + " of " + entity.display() + " (held by " + holder.display()
					+ (active ? ")" : ", inactive)");
		}
	}
}
