package com.dwarfcraft.sim.name;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * One row of the grammar table (§S10.7): how often a name of this type carries a compound, and how
 * often it carries the full descriptive form.
 *
 * <p><b>Two rates, not three shapes.</b> R2b found the middle class's outcomes <em>overlap</em>,
 * which retires the "compound <em>or</em> full form" framing: a name can be both. So a row is the
 * two marginals and the three shapes fall out of them, rather than the row being a three-way choice
 * with "both" bolted on as a fourth case. That is the architecture; the rows are authoring.
 *
 * <p><b>The fourth corner is illegal, and that is what closes the algebra.</b> A name with neither a
 * compound nor a full form is no name, so {@code P(neither) = 0} — and with that constraint two
 * marginals determine the whole joint distribution:
 *
 * <pre>
 *   both            = compound + fullForm - 1
 *   compound only   = 1 - fullForm
 *   full form only  = 1 - compound
 * </pre>
 *
 * <p>Those three tile the outcome space by construction, which is why nothing validates that they
 * do — what is validated is that {@code compound + fullForm} reaches 1, the input condition that
 * makes the derivation legal. §S10.7's three classes are then the same table read at three points:
 *
 * <table border="1">
 * <caption>§S10.7, as rates</caption>
 * <tr><th>class</th><th>compound</th><th>full form</th><th>reads as</th></tr>
 * <tr><td>A</td><td>1</td><td>0</td><td>the bare compound, always</td></tr>
 * <tr><td>B</td><td>2/3</td><td>2/3</td><td>either shape or both, a third each</td></tr>
 * <tr><td>C</td><td>0</td><td>1</td><td>the full descriptive form, always</td></tr>
 * </table>
 *
 * <p>A and C are the degenerate corners rather than separate mechanisms, so a shape selector reading
 * this table needs one weighted draw over three outcomes and no per-class branch (§S10.14).
 *
 * <p><b>No rate here is keyed on anything but the name type (§S10.7).</b> The category is a separate
 * id that selects word tables and never a probability, so a row carries no palette, no culture and
 * no language — a file that names one fails the load rather than being read by nobody.
 */
public record NameType(double compound, double fullForm) {
	/**
	 * Slack for the reach-1 check and for reading a derived rate back out. Rows are authored as
	 * decimals, so class B's two thirds arrives as the nearest double and {@code compound +
	 * fullForm} lands a few ulps under 1 — rejecting that would be rejecting arithmetic, not a row.
	 */
	private static final double TOLERANCE = 1.0e-9;

	public static final Codec<NameType> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.DOUBLE.fieldOf("compound").forGetter(NameType::compound),
			Codec.DOUBLE.fieldOf("full_form").forGetter(NameType::fullForm))
			.apply(instance, NameType::new));

	/**
	 * Both rates are checked here rather than through the codec, so a hand-built row and a datapack
	 * row fail identically with one message instead of two error shapes for one rule.
	 */
	public NameType {
		requireRate("compound", compound);
		requireRate("full_form", fullForm);

		if (compound + fullForm < 1 - TOLERANCE) {
			throw new IllegalArgumentException("compound " + compound + " and full_form " + fullForm
					+ " leave " + (1 - compound - fullForm) + " of names with neither shape; the two "
					+ "rates overlap rather than partition (§S10.7), so they must reach 1 between them");
		}
	}

	private static void requireRate(String field, double rate) {
		if (!(rate >= 0 && rate <= 1)) {
			throw new IllegalArgumentException(
					field + " is " + rate + "; a name type's rates are probabilities in 0..1");
		}
	}

	/** How often a name of this type carries both shapes at once — §S10.7's overlap. */
	public double both() {
		// Clamped because the reach-1 tolerance admits a row a hair under, and a negative
		// probability would propagate into a weighted draw as a silently skipped outcome.
		return Math.max(0, compound + fullForm - 1);
	}

	/** How often it is a bare compound and nothing else: <em>Ironfist</em>. */
	public double compoundOnly() {
		return 1 - fullForm;
	}

	/** How often it is the full descriptive form and no compound: <em>The Lost Door</em>. */
	public double fullFormOnly() {
		return 1 - compound;
	}
}
