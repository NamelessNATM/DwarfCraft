package com.dwarfcraft.sim.quota;

import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.id.SiteId;

import java.util.Objects;
import java.util.Optional;

/**
 * The fact that a region was short of actors, and the second argument {@link FigureLedger#mint}
 * accepts (§A6.4).
 *
 * <p><b>This is a deliberate amendment to §S3.2, not a workaround.</b> That section made
 * profession-taking the single door into the mint, and it was right about the case it was written
 * for: a person becomes a figure because they took a role. A quota actor becomes a figure because
 * the world needed one — there is no workstation, no claim, and nobody took anything. The
 * alternative was routing these mints through a profession nobody took, which would have kept the
 * rule's letter by making the ledger record something untrue.
 *
 * <p>So the structural test changes from one named call site to two named ones, and it still fails
 * on a third. What §S3.2 actually protects is that the set of ways the world produces people is
 * small, named and enumerated — not that the number is one.
 *
 * <p>Like {@link com.dwarfcraft.sim.profession.ProfessionTaken}, this has no public constructor and
 * no public factory: {@link QuotaMint} next door is the only thing that can build one, so no other
 * package can call the mint even by accident.
 */
public final class QuotaTopUp {
	private final Optional<SiteId> site;
	private final FigureDraft draft;

	private QuotaTopUp(Optional<SiteId> site, FigureDraft draft) {
		this.site = Objects.requireNonNull(site, "site");
		this.draft = Objects.requireNonNull(draft, "draft");
	}

	/** Package-private on purpose: {@link QuotaMint} is the only thing that may say this. */
	static QuotaTopUp of(SiteId site, FigureDraft draft) {
		return new QuotaTopUp(Optional.of(Objects.requireNonNull(site, "site")), draft);
	}

	/**
	 * A beast: an actor the world was short of whose body came out of the wilds (§A6.5).
	 *
	 * <p>The same door, because it is the same event — the region was under its floor and the world
	 * supplied somebody. What differs is only who pays, and for a beast the answer is nobody: it
	 * leaves no settlement, so there is no headcount to subtract it from. Package-private for the
	 * reason {@link #of} is.
	 */
	static QuotaTopUp outOfTheWilds(FigureDraft draft) {
		return new QuotaTopUp(Optional.empty(), draft);
	}

	/**
	 * Where the actor is placed, and whose statistical headcount pays for them (§S3.4) — or an
	 * absence, for a beast that came out of the wilds and costs nothing (§A6.5).
	 *
	 * <p>Random, and that is correct (§A6.3): DF places an actor and lets subsequent simulation
	 * explain them, which is cheaper than modelling where a hero would arise and produces better
	 * history than justifying one.
	 */
	public Optional<SiteId> site() {
		return site;
	}

	/** Who they are about to become. Still a draft: nothing is recorded until the mint returns. */
	public FigureDraft draft() {
		return draft;
	}
}
