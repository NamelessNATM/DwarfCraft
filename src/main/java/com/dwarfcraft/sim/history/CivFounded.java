package com.dwarfcraft.sim.history;

import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.figure.FigureLedger;

import java.util.Objects;

/**
 * The fact that a civilization was founded, and the fourth argument {@link FigureLedger#mint}
 * accepts (§S3.3.1).
 *
 * <p><b>A fourth named door, for the reason there was a second and a third</b>
 * ({@link com.dwarfcraft.sim.quota.QuotaTopUp}, {@link com.dwarfcraft.sim.birth.Birth}): what §S3.2
 * protects is that the set of ways the world produces people is small, named and enforced by the
 * compiler, not that the number is one. A founding ruler took no workstation, filled no regional
 * floor and was not born to anybody the world has a record of — routing them through any of the three
 * would have written down something untrue to satisfy a structural rule.
 *
 * <p><b>Nobody pays, and there is nobody who could.</b> The other doors debit the statistical
 * headcount a person left; this one is called in year 1, before any region has been generated, so no
 * settlement exists to have held them and no population pool exists to be double-counted. That is the
 * same shape as a birth's absent origin rather than a new exemption: the rule §S3.4 states is that a
 * person and the headcount they leave arrive together, and a founding ruler left none.
 *
 * <p>No public constructor and no public factory. {@link CivFounder} next door is the only thing that
 * can build one, so no other package can reach the mint even by accident.
 */
public final class CivFounded {
	private final FigureDraft draft;

	private CivFounded(FigureDraft draft) {
		this.draft = Objects.requireNonNull(draft, "draft");
	}

	/** Package-private on purpose: {@link CivFounder} is the only thing that may say this. */
	static CivFounded of(FigureDraft draft) {
		return new CivFounded(draft);
	}

	/** Who they are about to become. Still a draft: nothing is recorded until the mint returns. */
	public FigureDraft draft() {
		return draft;
	}
}
