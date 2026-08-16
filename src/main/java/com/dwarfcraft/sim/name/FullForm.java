package com.dwarfcraft.sim.name;

import com.dwarfcraft.sim.lexicon.Palette;

import net.minecraft.util.RandomSource;

import java.util.Objects;

/**
 * Everything the descriptive form decides before a single word is looked up (§S10.8, §S10.14):
 * which slots it fills, and which of a palette's two word tables each of them draws from.
 *
 * <p>Separated from the drawing so the rare cases can be <em>forced</em> rather than waited for. The
 * inner adjective lands in about one name in two hundred and the prefix in one in a hundred (§S10.12),
 * so a test that composes names until it sees one is a test that cannot distinguish a working gate
 * from a gate that never fires — which is §S10.12's whole argument about how this entry closes.
 *
 * <h2>The complement rule</h2>
 *
 * <p><b>{@link #adjectiveTable()} is computed, never rolled.</b> One coin picks which table supplies
 * the head noun and the adjective takes the other one — that is Entry 5d's rule and the reason this
 * record holds the noun's coin rather than a table per slot. The answer that looks natural, drawing
 * the adjective from the noun's own table, produces <i>The Bloody Iron Anvil</i>: on-theme to the
 * point of parody. Forced complementarity produces <i>The Lost Anvil</i>, where the noun holds the
 * culture and the modifier reaches anywhere.
 *
 * <p><b>It has no observable effect today (§S10.8).</b> No culture supplies a {@code PaletteSet}, both
 * production callers pass the unrestricted one, and an unrestricted palette's two tables are both
 * the whole lexicon — so the complement of either is the other. The rule is still built now rather
 * than guessed at later, and what gets asserted about it is the computation, because an output-level
 * test would be green for the wrong reason until cultures land.
 *
 * @param nounTable       which table supplies the head noun: the coin, and the only one either
 *                        adjective's table depends on
 * @param adjective       whether the outer adjective is filled at all
 * @param secondAdjective whether the inner one is, which a name only rolls for once it has an outer
 * @param prefix          whether slot 4, the hyphenated prefix, is filled — same rate, one constant
 * @param ofTable         which table supplies the of-phrase object. <b>Its own coin, and that is
 *                        §S10.14's one survivor:</b> DF draws it fresh in the branch this collapses,
 *                        and unlike the rest of the nesting it is a real effect on output rather
 *                        than bookkeeping, so it stays a draw of its own.
 */
record FullForm(int nounTable, boolean adjective, boolean secondAdjective, boolean prefix,
		int ofTable) {

	/** The inner adjective is always table 1 — flat, not a complement of anything (§S10.8). */
	static final int SECOND_ADJECTIVE_TABLE = Palette.SUBSELECT_TABLE;

	FullForm {
		Palette.requireTable(nounTable);
		Palette.requireTable(ofTable);

		// §S10.6: one adjective takes the outer position. An inner adjective with nothing outside it is
		// the list-position defect the two slots are distinguished by, so it is not representable.
		if (secondAdjective && !adjective) {
			throw new IllegalArgumentException("an inner adjective with no outer one; when only one "
					+ "adjective is drawn it takes the outer position (§S10.6)");
		}
	}

	/**
	 * The gates for one name, in draw order.
	 *
	 * <p>The number of values taken from {@code random} depends on whether the outer adjective landed
	 * — the second gate sits inside the adjective block (§S10.14), so a name without a first never rolls
	 * for a second. That is DF's structure and it is what makes the headline 1% conditional.
	 */
	static FullForm draw(RandomSource random) {
		Objects.requireNonNull(random, "random");

		int nounTable = random.nextInt(Palette.TABLES);
		boolean adjective = random.nextDouble() < NameRates.ADJECTIVE;
		boolean secondAdjective = adjective && random.nextDouble() < NameRates.RARE_SLOT;
		boolean prefix = random.nextDouble() < NameRates.RARE_SLOT;

		return new FullForm(nounTable, adjective, secondAdjective, prefix, random.nextInt(Palette.TABLES));
	}

	/**
	 * The table the outer adjective draws from: whichever one the head noun did not.
	 *
	 * <p>Written as the complement rather than as a stored field, so there is nowhere for a rolled
	 * value to live even if somebody later decides one would be simpler.
	 */
	int adjectiveTable() {
		return nounTable == Palette.SELECT_TABLE ? Palette.SUBSELECT_TABLE : Palette.SELECT_TABLE;
	}
}
