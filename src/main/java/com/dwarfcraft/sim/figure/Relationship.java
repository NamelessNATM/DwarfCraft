package com.dwarfcraft.sim.figure;

import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SimIdCodecs;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.resources.Identifier;

import java.util.Objects;

/**
 * That two figures know each other, how, and since when.
 *
 * <p><b>Stored between the pair rather than on either of them.</b> A relationship on a figure record
 * would be a list that grows for life — the shape §S8.1 rejects for deeds — and would have to be
 * written twice to stay symmetric, with nothing enforcing that the two copies agree.
 *
 * <p>The pair is ordered by uuid at construction, so "A knows B" and "B knows A" are the same
 * record and cannot be recorded twice with different kinds. Which of them did the knowing is not a
 * fact this holds: a friendship is mutual by construction, and a one-sided regard is a different
 * record that nothing has asked for yet.
 *
 * <p>{@code since} is the year it formed, not a duration — the same reasoning as everywhere else
 * (§A2): a duration would have to be maintained every year by something, and the year it began
 * answers every question a duration would, against whichever year is being asked about.
 */
public record Relationship(FigureId first, FigureId second, Identifier kind, int since) {
	public static final Codec<Relationship> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			SimIdCodecs.FIGURE.fieldOf("first").forGetter(Relationship::first),
			SimIdCodecs.FIGURE.fieldOf("second").forGetter(Relationship::second),
			Identifier.CODEC.fieldOf("kind").forGetter(Relationship::kind),
			Codec.INT.fieldOf("since").forGetter(Relationship::since))
			.apply(instance, Relationship::new));

	public Relationship {
		Objects.requireNonNull(first, "first");
		Objects.requireNonNull(second, "second");
		Objects.requireNonNull(kind, "kind");

		if (first.equals(second)) {
			throw new IllegalArgumentException("figure " + first.display()
					+ " cannot hold a relationship with themselves");
		}

		if (first.uuid().compareTo(second.uuid()) > 0) {
			FigureId swapped = first;
			first = second;
			second = swapped;
		}
	}

	/** Whether {@code figure} is one of the two. */
	public boolean involves(FigureId figure) {
		return first.equals(figure) || second.equals(figure);
	}

	/** The other party, or an absence if {@code figure} is not in this relationship at all. */
	public FigureId other(FigureId figure) {
		if (first.equals(figure)) {
			return second;
		}

		if (second.equals(figure)) {
			return first;
		}

		throw new IllegalArgumentException("figure " + figure.display() + " is not part of " + this);
	}

	@Override
	public String toString() {
		return first.display() + " " + kind + " " + second.display() + " since " + since;
	}
}
