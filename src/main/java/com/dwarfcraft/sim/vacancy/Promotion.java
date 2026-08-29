package com.dwarfcraft.sim.vacancy;

import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.id.SiteId;

import java.util.Objects;

/**
 * The fact that a seat had nobody to fill it, and the fifth argument {@link FigureLedger#mint}
 * accepts (§59.6, D4).
 *
 * <p><b>A fifth named door, for the reason there was a fourth</b>
 * ({@link com.dwarfcraft.sim.history.CivFounded}): what §S3.2 protects is that the set of ways the
 * world produces people is small, named and enforced by the compiler, not that the number is one. A
 * promoted stranger took no workstation, filled no regional floor, was born to nobody the world has
 * a record of, and did not found anything — routing them through any of the four that exist would
 * have written down something untrue to satisfy a structural rule.
 *
 * <p><b>Somebody pays, always, and the site is required rather than optional.</b> This is the door
 * D4 names: the anonymous layer and the population number are the same object, so a name coming out
 * of one is a person leaving the other in the same call. A promotion that recorded a figure for free
 * would be the unpaired decrement's mirror image — and D16 says exactly what that looks like from
 * the outside, a settlement that quietly gained a person, or the reverse, a headcount drained with
 * nobody to show for it, which presents as spurious extinction and gets debugged in the dissolution
 * system rather than in this one.
 *
 * <p>No public constructor and no public factory. {@link VacancyPass} next door is the only thing
 * that can build one, so no other package can reach the mint even by accident.
 */
public final class Promotion {
	private final FigureDraft draft;
	private final SiteId origin;

	private Promotion(FigureDraft draft, SiteId origin) {
		this.draft = Objects.requireNonNull(draft, "draft");
		this.origin = Objects.requireNonNull(origin, "origin");
	}

	/** Package-private on purpose: {@link VacancyPass} is the only thing that may say this. */
	static Promotion of(FigureDraft draft, SiteId origin) {
		return new Promotion(draft, origin);
	}

	/** Who they are about to become. Still a draft: nothing is recorded until the mint returns. */
	public FigureDraft draft() {
		return draft;
	}

	/** The settlement whose headcount this person is being taken out of (§S3.4). */
	public SiteId origin() {
		return origin;
	}
}
