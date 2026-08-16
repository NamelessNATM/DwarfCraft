package com.dwarfcraft.sim.birth;

import com.dwarfcraft.sim.id.FigureId;

import net.minecraft.util.RandomSource;

import java.util.Optional;

/**
 * How a scope delivers one child (§5). The seam between the birth drain and whatever can actually
 * produce a person in the scope being stepped, and the exact twin of
 * {@link com.dwarfcraft.sim.quota.ActorMint} for the reason that one exists.
 *
 * <p><b>Two implementations are meant, and they differ in what "produce" means at that tier.</b> In
 * a region catch-up it is the worker's scratch buffer — the child is a draft until the commit stage
 * installs them (§S7.4), and most drafts never are. At global scope it is the third door into the
 * ledger, {@link BirthMint}. The stage cannot tell which it has, which is the rule every other stage
 * follows (§A1).
 *
 * <p><b>What the implementation owns is what the tier knows and the stage cannot.</b> An id is
 * allocated against a region (§S2.1), a name is composed against a lexicon the caller holds
 * (§S10.3), and where the record lands is the tier's business — so those are here rather than in
 * {@link Newborn}, which decides only who the child <em>is</em>.
 *
 * <p><b>An absence is an ordinary outcome, not a failure.</b> A scope with no lexicon and no peoples
 * cannot say who a child would be, and answers that nobody was born — the same shape an exhausted
 * region gives the quota stage, so the drain has one case rather than two.
 */
public interface Midwife {
	/**
	 * Delivers the child of {@code mother} and {@code father} in {@code year}.
	 *
	 * <p>Both parents arrive as values rather than as ids: the mother was resolved by the drain out
	 * of the scope it can see, and the father is a snapshot taken a year ago (§4.3) — so nothing here
	 * resolves him, and a father who has since died still fathers his child.
	 *
	 * @return who was born, or empty if this scope cannot produce a person
	 */
	Optional<FigureId> deliver(Newborn.Mother mother, Newborn.Father father, int year,
			RandomSource random);

	/**
	 * A scope that cannot deliver: a pass with no peoples to name a child in, or one wired without a
	 * midwife. Answers "nobody was born", which is what the drain treats as an ordinary year.
	 */
	static Midwife none() {
		return (mother, father, year, random) -> Optional.empty();
	}
}
