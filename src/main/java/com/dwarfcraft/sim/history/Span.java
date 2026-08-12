package com.dwarfcraft.sim.history;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.Optional;
import java.util.OptionalInt;

/**
 * The years over which something was true (§A8.1).
 *
 * <p><b>State is written as spans rather than as current values.</b> Events are already dated and
 * query correctly; state is the problem — who rules this civ, whether a war is ongoing, whether a
 * civilization still stands. A region catching up at year 40 must see the world as it was in year 40
 * while global history sits at 300, and a field holding the current answer cannot say what the
 * answer used to be. This can, for the cost of one extra int on a small always-resident structure.
 *
 * <p>The alternative — replaying dated events forward to reconstruct year-40 state — is correct and
 * pays a replay per query. This turns the same question into a comparison.
 *
 * <p><b>{@code from} is inclusive and {@code until} is exclusive.</b> A reign that ended in 1140 did
 * not rule in 1140: its successor did. That convention is what makes adjacent reigns unambiguous —
 * with an inclusive end, the year one ruler died and the next acceded would return two rulers, and
 * every caller would need a tie-break rule of its own.
 *
 * @param from the first year it was true
 * @param until the first year it was no longer true, or empty while it still is
 */
public record Span(int from, OptionalInt until) {
	public static final MapCodec<Span> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
			Codec.INT.fieldOf("from").forGetter(Span::from),
			Codec.INT.optionalFieldOf("until").forGetter(span -> span.until.isPresent()
					? Optional.of(span.until.getAsInt())
					: Optional.empty()))
			.apply(instance, (from, until) -> new Span(from,
					until.map(OptionalInt::of).orElseGet(OptionalInt::empty))));

	public Span {
		if (until.isPresent() && until.getAsInt() <= from) {
			throw new IllegalArgumentException("a span from " + from + " cannot end in "
					+ until.getAsInt() + "; it would have been true for no years at all");
		}
	}

	/** Something that began in {@code from} and has not ended. */
	public static Span opened(int from) {
		return new Span(from, OptionalInt.empty());
	}

	/** Something that began in {@code from} and stopped being true in {@code until}. */
	public static Span of(int from, int until) {
		return new Span(from, OptionalInt.of(until));
	}

	/** Whether it was true in {@code year}. The whole point of the type. */
	public boolean contains(int year) {
		return year >= from && (until.isEmpty() || year < until.getAsInt());
	}

	/** Whether it had already ended by {@code year}. */
	public boolean endedBy(int year) {
		return until.isPresent() && until.getAsInt() <= year;
	}

	/** Whether it had not yet begun in {@code year}. */
	public boolean beginsAfter(int year) {
		return from > year;
	}

	public boolean isOpen() {
		return until.isEmpty();
	}

	/**
	 * This span, ended in {@code year}. What closing a reign or a war looks like: the record is not
	 * replaced by a current value, it gains its second date.
	 *
	 * @throws IllegalStateException if it has already ended — an end recorded twice is two different
	 *         accounts of when something stopped, and there is no way to tell which is right later
	 */
	public Span ending(int year) {
		if (until.isPresent()) {
			throw new IllegalStateException("a span from " + from + " already ended in "
					+ until.getAsInt() + " and cannot also end in " + year);
		}

		return of(from, year);
	}

	/**
	 * Whether every year of {@code other} is also a year of this one.
	 *
	 * <p>What containment answers is whether one dated fact fits inside the thing it depends on — a
	 * reign inside its civilization, a war inside both belligerents. A reign that outlives the civ it
	 * ruled is not a span that is merely wrong about a year; it is a claim that somebody ruled
	 * nothing, which is the self-referential state §A8.3 exists to hard-fail on.
	 *
	 * <p>An open span contains an open one. "Still true" nested in "still true" is consistent: what
	 * ends the outer will end the inner, and until something does there is no year in which the inner
	 * is true and the outer is not.
	 */
	public boolean containsAll(Span other) {
		if (other.from < from) {
			return false;
		}

		if (until.isEmpty()) {
			return true;
		}

		return other.until.isPresent() && other.until.getAsInt() <= until.getAsInt();
	}

	/** Whether these two spans share any year. Two reigns of one civ that do are a defect (§A8.3). */
	public boolean overlaps(Span other) {
		int start = Math.max(from, other.from);
		OptionalInt end = earliestEnd(other);
		return end.isEmpty() || start < end.getAsInt();
	}

	@Override
	public String toString() {
		return from + ".." + (until.isPresent() ? String.valueOf(until.getAsInt()) : "");
	}

	private OptionalInt earliestEnd(Span other) {
		if (until.isEmpty()) {
			return other.until;
		}

		if (other.until.isEmpty()) {
			return until;
		}

		return OptionalInt.of(Math.min(until.getAsInt(), other.until.getAsInt()));
	}
}
