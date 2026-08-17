package com.dwarfcraft.sim.sizing;

import java.util.Locale;
import java.util.Objects;

/**
 * What a sizing readout term rests on, printed beside it (§S3.2.1).
 *
 * <p><b>Why every term carries one.</b> The sizing readouts mix three unlike things in one voice: a
 * number read back from a world that exists, a projection from rates measured over real foundings,
 * and a promise about a system nobody has written. Unmarked, they are indistinguishable — and that
 * is not hypothetical. A civilization count that came off a since-deleted ratio was quoted into the
 * changelog as a founding measurement, beside region and site counts that could not be told apart
 * from the readout either. Deleting that one term (T2.1) removed the instance; the readout could
 * still be misread the same way the next time a term outran its evidence.
 *
 * <p><b>So the marker is per term, and the term cannot be printed without one.</b> Every line the
 * readouts emit goes through a helper that demands a {@code Grounding}, which is what makes this a
 * rule rather than a set of caveat sentences somebody has to remember to write. A new term added to
 * the menu, the console readout or {@code /dwarfcraft sizing} has to answer this question to compile.
 *
 * <p><b>The extent model is common to every projection and is not what the marker distinguishes.</b>
 * Which regions a seed civilizes is a draw against {@link CivDensity#civilizedChance} that the
 * estimate sums rather than samples, so every projected term inherits a few percent of slack from it
 * — saying so on each line would say nothing about any of them. What the marker names is the term's
 * own rate: whether the number multiplied by that extent was measured over whole foundings
 * ({@link #FROM_MEASURED_RATES}) or is a model standing in for a measurement ({@link #FROM_MODEL}).
 *
 * <p>The legend is per readout rather than global: only the markers a readout actually used are
 * explained under it, so a short readout does not carry a glossary of terms it never printed.
 */
public enum Grounding {
	/** The dials read back, and anything the model refused of them. A request, not a claim. */
	AS_SET("as set", "what was asked for, read back — not a claim about the world"),

	/**
	 * Read off a thing that exists: this machine's heap and disk, or a founded world's own extent.
	 * The only marker on this list that is not a prediction.
	 */
	MEASURED("measured", "read off this machine or off this world, not projected"),

	/**
	 * Projected from a rate measured over whole foundings (§E6) — the population rates, the per-figure
	 * byte cost and the recorded shares.
	 */
	FROM_MEASURED_RATES("estimate, measured rates",
			"projected from rates measured over whole foundings; a finished world lands a few percent"
					+ " either side"),

	/**
	 * Projected from a model standing in for a measurement nobody has taken: the thinning curve, the
	 * anchored sites per region, the founding-time band and the provisional per-figure heap cost.
	 */
	FROM_MODEL("estimate, modelled",
			"projected from a model standing in for a measurement nobody has taken yet");

	// There was a fifth, UNBUILT, and it existed for exactly one term: the civilization count, which
	// no system honoured. T3.1 built the system, and the census that came with it measured every
	// shape on the menu seating the whole dial — so the count is a dial read back like the other
	// three, and AS_SET is what says that. A marker whose explanation reads "nothing places a
	// civilization" on a build that places them is worse than no marker at all.

	private final String label;

	private final String explanation;

	Grounding(String label, String explanation) {
		this.label = label;
		this.explanation = explanation;
	}

	/** The marker as it is printed: bracketed, so it cannot be read as part of the number. */
	public String marker() {
		return "[" + label + "]";
	}

	/** {@code line} with this marker on the end of it. */
	public String mark(String line) {
		Objects.requireNonNull(line, "line");
		return line + "  " + marker();
	}

	/** The marker and what it means, for the legend under a readout that used it. */
	public String legend() {
		return marker() + " " + explanation;
	}

	/**
	 * The translation key the menu renders this marker through.
	 *
	 * <p>Derived here rather than spelled out on the screen so that a new value cannot ship with a
	 * marker on the console and nothing on the menu. The key is a plain string and costs the server
	 * side nothing; what would be wrong is a readout <em>printing</em> one, which is
	 * {@code SizingReadoutTest}'s standing check.
	 */
	public String translationKey() {
		return "dwarfcraft.sizing.grounding." + name().toLowerCase(Locale.ROOT);
	}

	/** The translation key for this marker's legend line. */
	public String legendKey() {
		return translationKey() + ".legend";
	}
}
