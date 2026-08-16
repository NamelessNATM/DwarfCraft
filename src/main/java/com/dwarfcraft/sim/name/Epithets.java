package com.dwarfcraft.sim.name;

import net.minecraft.util.RandomSource;

import java.util.Objects;

/**
 * The epithet layer (§S10.10): whether a name that already has a compound also carries the descriptive
 * form, and whether the compound survives it.
 *
 * <p><b>It is not earned (§S10.10).</b> R2c traced the layer to dice inside one helper taking the name
 * kind and the RNG and nothing else — no fame test, no stored flag, no caller decision. An earlier
 * pass in this thread read it as "a figure acquires an epithet by becoming legendary"; that trigger
 * does not exist, and it is recorded here rather than only in the entry because it is the more
 * attractive design and someone will re-derive it.
 *
 * <p><b>One record, two grammars.</b> {@link NameType} is the first: a row says how often a kind of
 * name carries each shape, and {@link NameShape#select} draws it. This is the second, and it reaches
 * the same three shapes by a different route — the compound is drawn first and unconditionally, and
 * then either kept, garnished, or thrown away. That difference is observable in the stream and in
 * the output, which is why this is a mechanism beside the table rather than a row in it. There is no
 * {@code dwarfcraft:beast} row and there must not be one, or beasts have two answers to the same
 * question (§S10.7, and N4's test asserts the absence).
 *
 * <p><b>One live consumer (§S10.10).</b> Beasts. Ordinary civilized figures never reach this helper —
 * the sites that name them call the composer directly — civilizations do not exist outside a test
 * (§S10.17), and deities wait on Entry 5c's divine language.
 */
public final class Epithets {
	/**
	 * How often a beast's compound is garnished with an epithet and keeps its name: <i>Ironoath the
	 * Blessed Sword of Legends</i>.
	 *
	 * <p>§S10.10's <b>Figure</b> row, and that is a decision rather than a reading. The table has two
	 * rows — Figure at 40/10 and TrueName at 60/20 — and our beasts are figures: they are minted
	 * into the figure ledger, they age, they are slain and they are tombstoned like everyone else. A
	 * true name in DF is the hidden name of a bound demon, which is a mechanic this game does not
	 * have and cannot exercise. <b>The TrueName row is therefore not built</b>, on the same rule that
	 * keeps monument and vault out of {@link NameTypes}: a rate nobody draws is authoring that reads
	 * as tuning.
	 *
	 * <p><i>Trigger to revisit:</i> Entry 5c's divine language brings deities, and a secret-name
	 * mechanic would bring the second row with it. Then the rates are keyed on a kind that exists,
	 * and this becomes a two-row table — in code, not in data, for §S10.14's reason.
	 */
	static final double LAYERED = 0.40;

	/**
	 * How often the epithet arrives and the personal name is wiped outright, leaving <i>the Blessed
	 * Sword of Legends</i> with nothing in front of it (§S10.10).
	 *
	 * <p><b>Intended output, and it will look like a bug the first time it appears in a founding.</b>
	 * A beast whose name is only an epithet reads as a beast rather than as a person, which is the
	 * register we want, so this is adopted unchanged and asserted rather than guarded against.
	 *
	 * <p><b>Disjoint from {@link #LAYERED}, and that is the reading adopted.</b> §S10.10 gives the two
	 * as separate columns of one row, so half of a beast's names carry an epithet and a fifth of
	 * those are only an epithet. The alternative — the wipe as a second roll nested inside the first,
	 * making the epithet-only arm 4% rather than 10% — is not what the columns say and would make
	 * §S10.10's "will look like a bug" a much rarer sight than the entry expects. Named here so it is
	 * not silently re-derived the other way.
	 */
	static final double ONLY = 0.10;

	private Epithets() {
	}

	/**
	 * Which shape a beast's name ends up in, as <b>one weighted draw over the three outcomes</b> —
	 * §S10.14's collapse, for the same reason it was right there: DF writes the arms as nested branches
	 * and the distribution is what transfers.
	 *
	 * <p>Exactly one value is taken from {@code random} whichever arm wins, so what a beast is called
	 * cannot depend on the rates through the stream — only through the arm.
	 *
	 * <ul>
	 *   <li>{@link NameShape#BOTH} — the epithet is layered onto the compound;
	 *   <li>{@link NameShape#FULL_FORM_ONLY} — the epithet, and the compound is wiped (§S10.10);
	 *   <li>{@link NameShape#COMPOUND_ONLY} — no epithet, and the name is what it already was.
	 * </ul>
	 */
	static NameShape draw(RandomSource random) {
		Objects.requireNonNull(random, "random");

		double roll = random.nextDouble();

		if (roll < LAYERED) {
			return NameShape.BOTH;
		}

		return roll < LAYERED + ONLY ? NameShape.FULL_FORM_ONLY : NameShape.COMPOUND_ONLY;
	}
}
