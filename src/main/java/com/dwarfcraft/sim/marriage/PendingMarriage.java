package com.dwarfcraft.sim.marriage;

import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SimIdCodecs;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.Objects;

/**
 * A match the proposal stage made and nothing has honoured yet (§3.1): two figures, the year they
 * were matched, and the year the finalisation is owed.
 *
 * <p><b>It is not a marriage and it is not a reservation.</b> Nothing about this record makes either
 * party unavailable — DF lets a year pass and re-validates from scratch rather than holding the
 * pairing, and the gap is the design rather than a scheduling artifact. Two sites may schedule the
 * same person in the same year, and one of the two will fail its re-validation; the other outcome —
 * a pool that filtered out everyone already promised — would be a reservation system nobody asked
 * for and would hide the very case §3.1 is about.
 *
 * <p><b>{@code dueIn} is a year and not a date.</b> DF picks a day up to a year out, and an annual
 * pass has no day to land on: at this granularity "up to a year out" is the next pass and nothing
 * else. The field exists anyway because the finalisation asks for what is due rather than draining
 * whatever is there, so a store that outlives more than one pass still hands back the right year's
 * matches.
 *
 * <p><b>Canonicalised by uuid order</b>, like a symmetric {@link com.dwarfcraft.sim.figure.LinkKind}:
 * which of the two the site drew first is not a fact this holds, and two records for one pair would
 * be two finalisations of one marriage.
 */
public record PendingMarriage(FigureId one, FigureId other, int proposedIn, int dueIn) {
	public static final Codec<PendingMarriage> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			SimIdCodecs.FIGURE.fieldOf("one").forGetter(PendingMarriage::one),
			SimIdCodecs.FIGURE.fieldOf("other").forGetter(PendingMarriage::other),
			Codec.INT.fieldOf("proposedIn").forGetter(PendingMarriage::proposedIn),
			Codec.INT.fieldOf("dueIn").forGetter(PendingMarriage::dueIn))
			.apply(instance, PendingMarriage::new));

	public PendingMarriage {
		Objects.requireNonNull(one, "one");
		Objects.requireNonNull(other, "other");

		if (one.equals(other)) {
			throw new IllegalArgumentException("figure " + one.display() + " was matched with "
					+ "themselves in year " + proposedIn + "; that is a scheduler that drew one person "
					+ "twice out of one site's pool");
		}

		if (dueIn <= proposedIn) {
			// A match due in the year it was made, or earlier, is one the gap cannot happen in — and
			// the gap is what the re-validation exists to let things go wrong in (§3.1).
			throw new IllegalArgumentException("marriage of " + one.display() + " and "
					+ other.display() + " was proposed in year " + proposedIn + " and is due in "
					+ dueIn + "; a match is scheduled ahead of the pass that made it");
		}

		if (one.uuid().compareTo(other.uuid()) > 0) {
			FigureId swapped = one;
			one = other;
			other = swapped;
		}
	}

	/** A match made in {@code year} for the next pass, which is the whole of "up to a year out". */
	public static PendingMarriage inTheComingYear(FigureId one, FigureId other, int year) {
		return new PendingMarriage(one, other, year, year + 1);
	}

	/** What identifies the match: the pair, whatever year it was made in. */
	public Pair pair() {
		return new Pair(one, other);
	}

	/** Whether {@code figure} is one of the two. */
	public boolean involves(FigureId figure) {
		return one.equals(figure) || other.equals(figure);
	}

	/** The key a match is stored under, canonicalised by this record's constructor. */
	public record Pair(FigureId one, FigureId other) {
	}

	@Override
	public String toString() {
		return one.display() + " and " + other.display() + " matched in " + proposedIn + ", due "
				+ dueIn;
	}
}
