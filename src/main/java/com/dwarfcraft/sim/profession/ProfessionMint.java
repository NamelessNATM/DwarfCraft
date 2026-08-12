package com.dwarfcraft.sim.profession;

import com.dwarfcraft.sim.figure.Figure;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.id.SiteId;

import java.util.Objects;

/**
 * The single trigger for minting (§S3.2): someone took a profession, so someone became a figure.
 *
 * <p>Two things reach this class, and they are the same event seen from different distances. A
 * villager claiming a workstation in a loaded chunk arrives from {@link WorkstationHook}. A person
 * who claimed one three centuries before the player existed arrives from
 * {@link com.dwarfcraft.sim.region.RegionCommitter}, when the pass that simulated their life is
 * installed. §S3.2 says minting during generation is simply the case where it happened before the
 * player arrived, so it would be wrong for it to have its own door.
 *
 * <p><b>Why this is a class and not a method someone calls on the ledger.</b>
 * {@link FigureLedger#mint} takes a {@link ProfessionTaken}, which only this package can build. So
 * the set of code that can mint is not "whoever is disciplined about it" but "whatever lives in
 * this package" — and this package holds exactly the trigger. Encounter, trade, combat and
 * proximity cannot reach the mint because they cannot express the call; the test suite pins the
 * call sites, and the compiler pins everything else.
 *
 * <p>Cheap to build: it wraps a ledger, which itself wraps already-resident data. Callers construct
 * one per use rather than holding it across ticks.
 */
public final class ProfessionMint {
	private final FigureLedger figures;

	public ProfessionMint(FigureLedger figures) {
		this.figures = Objects.requireNonNull(figures, "figures");
	}

	/**
	 * Records that the person described by {@code draft} took a profession, debiting {@code origin}'s
	 * statistical headcount in the same operation (§S3.4) and returning their new record.
	 *
	 * <p>Idempotent per person (§S3.5), because the ledger is: a second claim by someone already
	 * minted — a villager who lost a job site and claimed another — returns the record they already
	 * have and debits nothing. That guarantee rests on the caller's id being stable per person,
	 * which is why {@link ClaimantResolver} is required to derive it rather than allocate it.
	 */
	public Figure professionTaken(SiteId origin, FigureDraft draft) {
		return figures.mint(ProfessionTaken.of(origin, draft));
	}
}
