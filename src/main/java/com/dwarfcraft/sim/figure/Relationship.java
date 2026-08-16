package com.dwarfcraft.sim.figure;

import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SimIdCodecs;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.Objects;

/**
 * That two figures are something to each other, what, and since when. Read as <em>{@link #from}'s
 * {@link #kind} is {@link #to}</em>: {@code (child, MOTHER, mother)} says the child's mother is
 * that figure.
 *
 * <p><b>Stored between the pair rather than on either of them.</b> A relationship on a figure record
 * would be a list that grows for life — the shape §S8.1 rejects for deeds — and would have to be
 * written twice to stay symmetric, with nothing enforcing that the two copies agree.
 *
 * <p><b>One record, read from both ends.</b> {@link #kindSeenBy} inverts the kind for whichever
 * party is asking, so a mother finds her children through the same record the child holds its
 * mother through, and there is no second write to keep in step. {@link LinkKind#CHILD} is the
 * result of that inversion and is never a record: the canonical constructor refuses any kind
 * {@link LinkKind#stored()} is false for.
 *
 * <p><b>Symmetric kinds are ordered by uuid; asymmetric ones by meaning.</b> For a friendship or a
 * marriage the pair is sorted at construction, so "A knows B" and "B knows A" are the same record
 * and cannot be recorded twice with different kinds — which of them did the knowing is not a fact
 * this holds, and a one-sided regard is a different record that nothing has asked for yet. For
 * parentage the direction <em>is</em> the meaning, so it is kept: the child is always
 * {@link #from}.
 *
 * <p>{@code since} is the year it formed, not a duration — the same reasoning as everywhere else
 * (§A2): a duration would have to be maintained every year by something, and the year it began
 * answers every question a duration would, against whichever year is being asked about.
 */
public record Relationship(FigureId from, FigureId to, LinkKind kind, int since) {
	public static final Codec<Relationship> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			SimIdCodecs.FIGURE.fieldOf("from").forGetter(Relationship::from),
			SimIdCodecs.FIGURE.fieldOf("to").forGetter(Relationship::to),
			LinkKind.CODEC.fieldOf("kind").forGetter(Relationship::kind),
			Codec.INT.fieldOf("since").forGetter(Relationship::since))
			.apply(instance, Relationship::new));

	public Relationship {
		// Through the bond, which is where the canonical form and every refusal about it live: a
		// record and the key it is stored under cannot be allowed to canonicalise differently.
		Bond canonical = new Bond(from, to, kind);
		from = canonical.from();
		to = canonical.to();
	}

	/**
	 * What identifies this link, which is everything about it except when it started. Two kinds
	 * between one pair are two links — a spouse who is also a rival is two facts — but the same kind
	 * twice is one, and the earlier {@code since} is the one that survives.
	 */
	public Bond bond() {
		return new Bond(from, to, kind);
	}

	/**
	 * The key a link is stored under, and the one place the canonical form is decided — a symmetric
	 * pair sorted by uuid, an asymmetric one left in the order that carries its meaning.
	 *
	 * <p>Constructible on its own so that a store can ask <em>is there a link of this kind between
	 * these two</em> without inventing a year to ask it with. {@link Relations#widow} is the caller
	 * that needs it: converting a link means finding the one already recorded, and a year passed in
	 * to build a lookup key would be a year somebody eventually mistook for the record's.
	 */
	public record Bond(FigureId from, FigureId to, LinkKind kind) {
		public Bond {
			Objects.requireNonNull(from, "from");
			Objects.requireNonNull(to, "to");
			Objects.requireNonNull(kind, "kind");

			if (from.equals(to)) {
				throw new IllegalArgumentException("figure " + from.display()
						+ " cannot hold a " + kind.getSerializedName() + " link with themselves");
			}

			if (!kind.stored()) {
				// The inverse of a link, offered as a link. Writing it would put the second copy of a
				// fact on disk beside the first, and this one could not even say which parent it meant.
				throw new IllegalArgumentException(kind.getSerializedName() + " is how a link reads "
						+ "from the other end, not a link: store the parent link on the child (§5.2)");
			}

			if (kind.symmetric() && from.uuid().compareTo(to.uuid()) > 0) {
				FigureId swapped = from;
				from = to;
				to = swapped;
			}
		}
	}

	/**
	 * This marriage as it reads once one of them has died (§3.4): the same pair under
	 * {@link LinkKind#DECEASED_SPOUSE}, and <b>the same {@code since}</b>.
	 *
	 * <p>The year is the year they married, and it stays that. A widowhood pass knows the year of the
	 * death and has nowhere to put it here, which is correct — the death year is on the figure, and
	 * stamping it over this one would spend the only record of when the marriage began to store a
	 * fact that is already written somewhere else. So the conversion is lossless: one field changes.
	 *
	 * <p>Narrow on purpose. A general "this link under another kind" would be a door for retyping a
	 * mother into a rival, and widowhood is the only thing in the design that changes a kind at all.
	 *
	 * @throws IllegalStateException if this is not a {@link LinkKind#SPOUSE} link
	 */
	public Relationship widowed() {
		if (kind != LinkKind.SPOUSE) {
			throw new IllegalStateException("cannot widow " + this + ": only a spouse link becomes a "
					+ "deceased-spouse link, and this one is a " + kind.getSerializedName());
		}

		return new Relationship(from, to, LinkKind.DECEASED_SPOUSE, since);
	}

	/** Whether {@code figure} is one of the two. */
	public boolean involves(FigureId figure) {
		return from.equals(figure) || to.equals(figure);
	}

	/** The other party, or an absence if {@code figure} is not in this relationship at all. */
	public FigureId other(FigureId figure) {
		if (from.equals(figure)) {
			return to;
		}

		if (to.equals(figure)) {
			return from;
		}

		throw new IllegalArgumentException("figure " + figure.display() + " is not part of " + this);
	}

	/**
	 * What the other party is to {@code figure}: the stored kind for the subject, its inverse for the
	 * object. This is the whole of the bidirectional read — a mother asking gets {@link LinkKind#CHILD}
	 * off the same record the child stored as {@link LinkKind#MOTHER}.
	 */
	public LinkKind kindSeenBy(FigureId figure) {
		if (from.equals(figure)) {
			return kind;
		}

		if (to.equals(figure)) {
			return kind.inverse();
		}

		throw new IllegalArgumentException("figure " + figure.display() + " is not part of " + this);
	}

	@Override
	public String toString() {
		return from.display() + " " + kind.getSerializedName() + " " + to.display() + " since " + since;
	}
}
