package com.dwarfcraft.sim.quota;

import com.dwarfcraft.sim.figure.Figure;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.id.SiteId;

import java.util.Objects;

/**
 * The second door into the mint (§A6.4): the world was short of actors, so the world made one.
 *
 * <p>The twin of {@link com.dwarfcraft.sim.profession.ProfessionMint}, and deliberately its equal
 * rather than its subordinate. Both are named, both are enumerated by the call-site test, and
 * neither can be reached from outside its own package — what changed in §S3.2 is the count, not the
 * discipline.
 *
 * <p><b>Why a quota mints anybody at all.</b> Figure count is bounded by job sites (§S3.6), which
 * guarantees that people exist and guarantees nothing about anything <em>interesting</em> existing:
 * a sparse region can catch up three centuries and produce a record of nobody doing anything. The
 * floor is what stops that, and it is a floor on the cast rather than management of the population
 * (§A6).
 *
 * <p>Cheap to build: it wraps a ledger, which wraps already-resident data. Build one per use.
 */
public final class QuotaMint {
	private final FigureLedger figures;

	public QuotaMint(FigureLedger figures) {
		this.figures = Objects.requireNonNull(figures, "figures");
	}

	/**
	 * Records the actor described by {@code draft}, placed at {@code site} and debiting that site's
	 * statistical headcount in the same operation (§S3.4).
	 *
	 * <p>A quota actor is paid for exactly like anyone else. The floor decides that somebody exists;
	 * it does not decide that they are free, and a mint that skipped the debit would grow the world's
	 * population every year a region was short.
	 */
	public Figure toppedUp(SiteId site, FigureDraft draft) {
		return figures.mint(QuotaTopUp.of(site, draft));
	}

	/**
	 * Records the beast described by {@code draft}, out of the wilds and against nobody's headcount
	 * (§A6.5).
	 *
	 * <p><b>The one mint in the tree that debits nothing, and it is not an exemption.</b> §S3.4's
	 * rule is that a person and the headcount they leave arrive together — a beast leaves no
	 * headcount, because it was never in one. Making it pay anyway is what the world did before, and
	 * what it did was convert nine tenths of its population into monsters.
	 */
	public Figure rousedFromTheWilds(FigureDraft draft) {
		return figures.mint(QuotaTopUp.outOfTheWilds(draft));
	}
}
