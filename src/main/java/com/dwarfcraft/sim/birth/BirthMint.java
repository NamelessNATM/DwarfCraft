package com.dwarfcraft.sim.birth;

import com.dwarfcraft.sim.figure.Figure;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.figure.FigureLedger;

import java.util.Objects;

/**
 * The third door into the mint (§7.1): two people had a child, so there is a person who was not
 * there before.
 *
 * <p>The twin of {@link com.dwarfcraft.sim.profession.ProfessionMint} and
 * {@link com.dwarfcraft.sim.quota.QuotaMint}, and their equal rather than their subordinate: named,
 * enumerated by the call-site test, and unreachable from outside its own package.
 *
 * <p><b>What it does not do is as load-bearing as what it does.</b> It takes no site, because a
 * birth debits no settlement (§7.1); it takes a finished draft, because {@link Newborn} makes one
 * complete and there is no intermediate person to promote (§5); and it decides nothing about who
 * the child is, because everything about that was decided from the parents.
 *
 * <p>Cheap to build: it wraps a ledger, which wraps already-resident data. Build one per use.
 */
public final class BirthMint {
	private final FigureLedger figures;

	public BirthMint(FigureLedger figures) {
		this.figures = Objects.requireNonNull(figures, "figures");
	}

	/**
	 * Records the child described by {@code draft}, against nobody's headcount (§7.1).
	 *
	 * <p>Idempotent per person exactly as the other two doors are (§S3.5): a pass replayed over the
	 * year a child was born records one child and hands back the record it already had, because the
	 * child's id is a function of the region and an ordinal rather than of when the pass ran.
	 */
	public Figure born(FigureDraft draft) {
		return figures.mint(Birth.of(draft));
	}
}
