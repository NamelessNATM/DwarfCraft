package com.dwarfcraft.sim.history;

import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.id.SiteId;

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
 * <p><b>Somebody pays, and F2.9 is where that changed.</b> ~~Nobody pays, and there is nobody who
 * could: this is called in year 1, before any region has been generated, so no settlement exists to
 * have held them.~~ <b>Struck.</b> D1 moved the site above the civilization, and F2.9 seeds its
 * headcount above the ruler — so at the moment this door is called there <em>is</em> a settlement,
 * it holds ninety to a hundred and ten anonymous people, and the officeholder is one of them given a
 * name (§59.6). A door that recorded him for free would be the unpaired decrement's mirror image:
 * a named agent with no headcount behind him, which is a settlement that quietly gained a person.
 *
 * <p>So the site is a component here and it is required, not an {@link java.util.Optional}. Every
 * figure this door mints came out of the place the founding secured, and there is no founding path
 * on which one did not — the same reason a birth has no site argument at all rather than an absent
 * one.
 *
 * <p>No public constructor and no public factory. {@link CivFounder} next door is the only thing that
 * can build one, so no other package can reach the mint even by accident.
 */
public final class CivFounded {
	private final FigureDraft draft;
	private final SiteId origin;

	private CivFounded(FigureDraft draft, SiteId origin) {
		this.draft = Objects.requireNonNull(draft, "draft");
		this.origin = Objects.requireNonNull(origin, "origin");
	}

	/** Package-private on purpose: {@link CivFounder} is the only thing that may say this. */
	static CivFounded of(FigureDraft draft, SiteId origin) {
		return new CivFounded(draft, origin);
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
