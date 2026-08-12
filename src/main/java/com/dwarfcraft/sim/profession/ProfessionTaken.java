package com.dwarfcraft.sim.profession;

import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.id.SiteId;

import java.util.Objects;

/**
 * The fact that someone took a profession, and the one argument {@link FigureLedger#mint} accepts.
 *
 * <p><b>This class is the trigger, expressed as a type.</b> It has no public constructor and no
 * public factory, and the only code that can build one is {@link ProfessionMint}, next door. A
 * caller in any other package therefore cannot call the mint at all — not "should not", cannot,
 * because it cannot produce the argument. §S3.2 says role makes the figure; this is what makes that
 * a compiler rule rather than a convention, in the same way {@link com.dwarfcraft.sim.figure.Figure}'s
 * private constructor makes §S3.4's debit impossible to skip.
 *
 * <p>Carrying the origin site beside the draft is not convenience: minting and debiting are one
 * operation (§S3.4), so the person and the headcount they leave arrive together or not at all.
 */
public final class ProfessionTaken {
	private final SiteId origin;
	private final FigureDraft draft;

	private ProfessionTaken(SiteId origin, FigureDraft draft) {
		this.origin = Objects.requireNonNull(origin, "origin");
		this.draft = Objects.requireNonNull(draft, "draft");
	}

	/** Package-private on purpose: {@link ProfessionMint} is the only thing that may say this. */
	static ProfessionTaken of(SiteId origin, FigureDraft draft) {
		return new ProfessionTaken(origin, draft);
	}

	/** The site whose statistical headcount pays for this person (§S3.4). */
	public SiteId origin() {
		return origin;
	}

	/** Who they are about to become. Still a draft: nothing is recorded until the mint returns. */
	public FigureDraft draft() {
		return draft;
	}
}
