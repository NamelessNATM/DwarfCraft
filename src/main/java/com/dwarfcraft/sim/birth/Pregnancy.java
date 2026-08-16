package com.dwarfcraft.sim.birth;

import com.dwarfcraft.sim.gene.Genome;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SimIdCodecs;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.Objects;

/**
 * A conception that happened and a birth that has not (§4.3): the couple, the father's genes as they
 * stood when it happened, and the year the child is owed.
 *
 * <p><b>This is the second hop's output and the third hop's input.</b> A {@link Conception} is a
 * booking the sweep made and nothing has honoured; this is what one becomes once the couple has been
 * re-validated a year later. The two stores are separate rather than one store with a state flag,
 * because they are drained by different stages asking different questions — and a row that carried
 * its own stage number would let a drain honour a hop it is not.
 *
 * <p><b>The father's genome is a snapshot, and it is the whole reason this record exists</b> (§4.3).
 * It is taken at the conception, off a father the drain could still see, and travels with the row —
 * so the birth mixes against stored genes rather than a live parent. A father who dies, moves or is
 * evicted between the conception and the birth still fathers the child he conceived, and nothing at
 * the birth resolves him. Taking it at the booking instead would have been a year too early: the
 * booking reserves nobody and its couple may never conceive at all.
 *
 * <p><b>An empty genome is the ordinary case today</b> and not a missing snapshot. No shipped race
 * declares a trait (§D3), so a father whose people has an empty trait table has an empty genome, and
 * the field encodes to nothing.
 *
 * <p><b>Keyed by the mother, like the booking it came from.</b> A woman carries one pregnancy at a
 * time, so a second conception naming a mother who is already expecting keeps the first — the case
 * the key exists to make impossible rather than one to disambiguate.
 *
 * <p><b>{@code dueIn} is a year and not a date</b>, for the reason {@link Conception#dueIn} is one:
 * an annual pass has no day to land on, so "the following year" is the next pass and nothing else.
 */
public record Pregnancy(FigureId mother, FigureId father, Genome fatherGenes, int conceivedIn,
		int dueIn) {
	public static final Codec<Pregnancy> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			SimIdCodecs.FIGURE.fieldOf("mother").forGetter(Pregnancy::mother),
			SimIdCodecs.FIGURE.fieldOf("father").forGetter(Pregnancy::father),
			Genome.CODEC.optionalFieldOf("fatherGenes", Genome.EMPTY).forGetter(Pregnancy::fatherGenes),
			Codec.INT.fieldOf("conceivedIn").forGetter(Pregnancy::conceivedIn),
			Codec.INT.fieldOf("dueIn").forGetter(Pregnancy::dueIn))
			.apply(instance, Pregnancy::new));

	public Pregnancy {
		Objects.requireNonNull(mother, "mother");
		Objects.requireNonNull(father, "father");
		Objects.requireNonNull(fatherGenes, "fatherGenes");

		if (mother.equals(father)) {
			throw new IllegalArgumentException("figure " + mother.display() + " conceived with "
					+ "themselves in year " + conceivedIn + "; that is a re-validation that read a "
					+ "figure's own spouse link as naming them");
		}

		if (dueIn <= conceivedIn) {
			// The gap is what the third hop's re-validation exists to let things go wrong in (§4.3),
			// and a pregnancy due in the year it began has no gap to have one in.
			throw new IllegalArgumentException("the child of " + mother.display() + " and "
					+ father.display() + " was conceived in year " + conceivedIn + " and is due in "
					+ dueIn + "; a birth is scheduled ahead of the pass that conceived it");
		}
	}

	/** A conception in {@code year}, due in the following one — the whole of "the coming year". */
	public static Pregnancy inTheComingYear(FigureId mother, FigureId father, Genome fatherGenes,
			int year) {
		return new Pregnancy(mother, father, fatherGenes, year, year + 1);
	}

	/** Whether {@code figure} is one of the two. */
	public boolean involves(FigureId figure) {
		return mother.equals(figure) || father.equals(figure);
	}

	@Override
	public String toString() {
		return mother.display() + " expecting by " + father.display() + ", conceived " + conceivedIn
				+ ", due " + dueIn;
	}
}
