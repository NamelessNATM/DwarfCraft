package com.dwarfcraft.sim.birth;

import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.figure.FigureLedger;

import java.util.Objects;

/**
 * The fact that somebody was born, and the third argument {@link FigureLedger#mint} accepts (§7.1).
 *
 * <p><b>A third door, on the same terms as the second.</b> §S3.2 made profession-taking the only
 * way the world produces a person and §A6.4 amended it to two, on the argument that what the rule
 * protects is that the set of ways is small, named and enumerated — not that the number is one. A
 * child took no workstation and filled no floor: routing a birth through either existing door would
 * have written into the ledger that a newborn claimed a profession, or that a region was short of
 * actors, and a record that says something untrue to satisfy a structural rule has broken the thing
 * the rule protects. The structural test now asserts three, and still fails on a fourth.
 *
 * <p><b>And this door debits nobody</b> (§7.1). A birth is a new person, not a promotion: the
 * statistical pool is the anonymous residents a name can be drawn <em>from</em>, and a child was
 * never one of them. That is what DF does — births produce historical figures, and the abstract
 * population is a separate ledger they never feed. It is the same shape as a beast out of the wilds
 * (§A6.5) and for the opposite reason: a beast leaves no headcount because it was never in one, and
 * a child leaves none because it was never counted anywhere at all.
 *
 * <p><b>So this is the first producer of ordinary people in the project.</b> Everyone alive today is
 * an actor a quota recruited to fill a floor or a villager who claimed a workstation; a child born
 * to two of them is the first person in the world who exists for no reason except that they were
 * born.
 *
 * <p>Like {@link com.dwarfcraft.sim.profession.ProfessionTaken} and
 * {@link com.dwarfcraft.sim.quota.QuotaTopUp}, this has no public constructor and no public
 * factory: {@link BirthMint} next door is the only thing that can build one, so no other package can
 * call the mint even by accident.
 */
public final class Birth {
	private final FigureDraft draft;

	private Birth(FigureDraft draft) {
		this.draft = Objects.requireNonNull(draft, "draft");
	}

	/** Package-private on purpose: {@link BirthMint} is the only thing that may say this. */
	static Birth of(FigureDraft draft) {
		return new Birth(draft);
	}

	/**
	 * Who was born. A full figure already (§5) — {@link Newborn} produced it complete, and nothing
	 * between here and the ledger adds to it or promotes it from anything.
	 */
	public FigureDraft draft() {
		return draft;
	}
}
