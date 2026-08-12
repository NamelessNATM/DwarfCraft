package com.dwarfcraft.sim.figure;

import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.profession.ProfessionTaken;
import com.dwarfcraft.sim.quota.QuotaTopUp;
import com.dwarfcraft.sim.region.RegionStorage;

import java.util.Objects;
import java.util.Optional;

/**
 * The global figure registry: the only way to turn a {@link FigureId} into what is known about it.
 *
 * <p><b>The resolve contract (§S2.3).</b> {@link #resolve} returns a full {@link Figure}, a
 * {@link Tombstone}, or a well-formed absence. It never returns null, never fails, and never
 * triggers a region load. Two things make the last part structural rather than a promise: both
 * ledgers are always resident (§S6.2), and {@link #resolve} does not read {@link #regions} — the
 * field exists for {@link #mint}, which genuinely must reach region storage.
 *
 * <p>Two files, one lookup: full records live in {@link FigureLedgerData} and stubs in the
 * append-only {@link TombstoneLedgerData}. Callers never learn which file answered — that is the
 * whole point of {@link FigureView}.
 *
 * <p>The consequence is that references are never repaired. There is no load-time sweep and no
 * dangling-reference class of bug, because a reference that has lost its record resolves to an
 * absence rather than to an error path.
 */
public final class FigureLedger {
	private final FigureLedgerData data;
	private final TombstoneLedgerData tombstones;

	/** Reachable from {@link #mint} only. A read path that touched this would be the §S2.3 bug. */
	private final RegionStorage regions;

	public FigureLedger(FigureLedgerData data, TombstoneLedgerData tombstones, RegionStorage regions) {
		this.data = Objects.requireNonNull(data, "data");
		this.tombstones = Objects.requireNonNull(tombstones, "tombstones");
		this.regions = Objects.requireNonNull(regions, "regions");
	}

	/**
	 * What is known about {@code id}: its full record, its stub, or nothing at all. Callers branch
	 * on how much they got, never on whether the call worked — it always works.
	 *
	 * <p>A null id is a caller bug rather than an absence, and is rejected: every other input,
	 * including an id no world ever minted, answers without throwing.
	 */
	public Optional<FigureView> resolve(FigureId id) {
		Optional<Figure> record = data.find(id);
		return record.isPresent()
				? Optional.of(record.get())
				: tombstones.find(id).map(stub -> stub);
	}

	/** Whether anything is recorded under {@code id}, in either shape. Also never loads a region. */
	public boolean isRecorded(FigureId id) {
		return data.contains(id) || tombstones.contains(id);
	}

	/** Everyone the world remembers, in either shape. */
	public int size() {
		return data.size() + tombstones.size();
	}

	/**
	 * Turns a claim into a record and debits the statistical population of its origin site in the
	 * same call (§S3.4) — the person leaves the headcount exactly as they acquire an identity.
	 *
	 * <p><b>This is the only way to obtain a {@link Figure}.</b> There is no path through this
	 * method that records without debiting, and no path outside it that produces a figure at all:
	 * the class has no accessible constructor, so a caller cannot express the mistake of minting
	 * without paying for it.
	 *
	 * <p><b>And there is only one way to reach this method.</b> {@link ProfessionTaken} cannot be
	 * built outside {@link com.dwarfcraft.sim.profession}, so the argument is a capability rather
	 * than a parameter: taking a profession is the single trigger (§S3.2), and code that is not the
	 * trigger cannot call the mint even by accident. Encounter, trade, combat and proximity fail to
	 * compile here, which is a stronger guarantee than failing review.
	 *
	 * <p>Idempotent per person (§S3.5): minting an id the ledger already holds returns the existing
	 * record and debits nothing. Nothing demotes, so a figure is never removed by this class.
	 */
	public Figure mint(ProfessionTaken claim) {
		Objects.requireNonNull(claim, "claim");
		return record(claim.origin(), claim.draft());
	}

	/**
	 * What both doors do once they are through: debit, record, hand back. Private, so the only way
	 * to reach it remains a token one of the two trigger packages built.
	 */
	private Figure record(SiteId origin, FigureDraft draft) {
		Optional<Figure> existing = data.find(draft.id());

		if (existing.isPresent()) {
			return existing.get();
		}

		if (tombstones.contains(draft.id())) {
			// Already remembered, already debited. Re-minting would double-count the transfer and
			// un-strip a record nothing points at any more, and there is nothing to hand back: what
			// the ledger holds for this id is a stub. §S3.5 makes minting one-shot per person, so
			// arriving here means a caller lost the flag that enforces it — a defect, said loudly
			// rather than papered over with a record the ledger does not have.
			throw new IllegalStateException("figure " + draft.id().display()
					+ " was already minted and later stripped; re-minting would debit them twice");
		}

		regions.debitPopulation(origin, draft.race());
		Figure figure = Figure.mint(draft);
		data.put(figure);
		return figure;
	}

	/**
	 * The second door (§A6.4): an actor the world was short of, placed at a site that pays for them.
	 *
	 * <p>Everything {@link #mint(ProfessionTaken)} guarantees is guaranteed here too, by being the
	 * same code — the debit, the idempotence, the refusal to re-mint someone already stripped. What
	 * differs is only which fact justified the person: a role they took, or a floor the region fell
	 * below. Both are named types that only their own package can build, so the set of ways the
	 * world produces people is still small, enumerated and enforced by the compiler rather than by
	 * discipline.
	 *
	 * <p>Two doors and not one because the alternative was worse. Routing a quota actor through
	 * profession-taking would have written down a claim nobody made, and a ledger that records
	 * something untrue to satisfy a structural rule has broken the thing the rule was protecting.
	 */
	public Figure mint(QuotaTopUp topUp) {
		Objects.requireNonNull(topUp, "topUp");
		return record(topUp.site(), topUp.draft());
	}

	/**
	 * Replaces a full record with its stub (§S8.3). Nothing in this build calls it: §S8.4 fixes the
	 * eventual trigger as incoming references reaching zero, never age, and until that counter
	 * exists there is no safe moment to strip. Present because callers already handle both shapes,
	 * which is what makes adding the trigger later a no-migration change (§S8.5).
	 *
	 * <p>Returns the stub, or an absence if there was no full record to strip.
	 */
	public Optional<Tombstone> strip(FigureId id, Optional<Tombstone.DeathPlace> deathLocation) {
		Objects.requireNonNull(deathLocation, "deathLocation");

		Optional<Figure> figure = data.find(id);

		if (figure.isEmpty()) {
			return Optional.empty();
		}

		// Append first: the stub is in the append-only ledger before the full record leaves this
		// one, so a crash between the two costs detail, never the reference.
		Tombstone stub = Tombstone.of(figure.get(), deathLocation);
		tombstones.append(stub);
		data.remove(id);
		return Optional.of(stub);
	}
}
