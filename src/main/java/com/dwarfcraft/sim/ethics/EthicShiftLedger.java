package com.dwarfcraft.sim.ethics;

import com.dwarfcraft.sim.claim.Claim;
import com.dwarfcraft.sim.claim.ClaimLedger;
import com.dwarfcraft.sim.claim.ClaimSubject;
import com.dwarfcraft.sim.claim.ClaimTypes;
import com.dwarfcraft.sim.claim.HolderId;
import com.dwarfcraft.sim.id.FigureId;

import net.minecraft.resources.Identifier;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * The write path for §E5.2, and the only one.
 *
 * <p><b>Nothing here decides that a conscience should move.</b> There is no rule about being robbed,
 * no threshold, no reaction: History owns the triggers, mints the event, and calls {@link #record}
 * with it. This class is the discipline that write goes through — through a claim (§S12), dated,
 * attributed, appended — and nothing else.
 *
 * <p><b>The figure record is not touched and cannot be.</b> {@code Figure} has no stance field and
 * no setter to add one; the shift lands in the claim ledger under the figure's id, which is why
 * §S2's "a {@code FigureId} refers to something that does not change after mint" survives a system
 * whose whole purpose is change over time. That is §E5's divergence from DF paying for itself: the
 * mutable per-figure table exists, but it is the claim ledger everything else already writes to,
 * not a new one hanging off the person.
 *
 * <p><b>Storage shape.</b> One claim per figure, holding the whole log — not one claim per shift.
 * The claim ledger is keyed by (holder, subject, aspect) and hearing something new replaces what was
 * there, so a claim per shift would mean each new shift erasing the last. The append lives in
 * {@link EthicShifts} instead, and the ledger sees one belief that grows: the figure's own account
 * of what happened to them.
 *
 * <p><b>Reading happens when the chain is assembled, not while it is walked.</b> {@link #personal}
 * hands out a plain {@link EthicLayer}; §E6's resolution still takes a chain and a trigger and still
 * loads nothing. A ledger reachable from resolution would be the "just look it up" fallback §E6
 * spent its argument removing.
 */
public final class EthicShiftLedger {
	private final ClaimLedger claims;

	/** Cheap — it wraps the already-loaded claim records, so build one per use. */
	public EthicShiftLedger(ClaimLedger claims) {
		this.claims = Objects.requireNonNull(claims, "claims");
	}

	/**
	 * Records that {@code shift} happened to {@code figure} and returns their log afterwards.
	 *
	 * @throws IllegalArgumentException if the shift predates one already recorded for this figure
	 *         (see {@link EthicShifts#append}).
	 */
	public EthicShifts record(FigureId figure, EthicShift shift) {
		Objects.requireNonNull(figure, "figure");
		Objects.requireNonNull(shift, "shift");

		EthicShifts appended = shifts(figure).append(shift);

		// The claim is dated by the newest shift in it, which append guarantees is this one. That
		// keeps the ledger's recency rule (it refuses claims older than what is held) satisfied by
		// construction rather than by luck, since the previous claim was dated by the shift before.
		// It is also first-hand by construction — a figure witnesses their own conscience moving in
		// the year it moves — so there is no acquisition delay to gate on.
		Optional<Claim<EthicShifts>> stored = claims.hear(
				new Claim<>(subject(figure), appended, appended.lastYear(), HolderId.of(figure)));

		if (stored.map(Claim::asserted).filter(appended::equals).isEmpty()) {
			throw new IllegalStateException("the claim ledger refused a shift on " + shift.trigger()
					+ " for " + figure.display() + " as older than what it holds; ethical history is "
					+ "appended, never dropped (§E5)");
		}

		return appended;
	}

	/** What has happened to {@code figure}'s conscience. Empty for nearly everyone (§E5). */
	public EthicShifts shifts(FigureId figure) {
		Objects.requireNonNull(figure, "figure");

		return claims.belief(HolderId.of(figure), subject(figure))
				.map(Claim::asserted)
				.orElse(EthicShifts.EMPTY);
	}

	/**
	 * The personal tier of §E3's chain for this figure: what they were born thinking, with what
	 * happened to them written over the top.
	 *
	 * <p>Shifts sit above the derived overrides rather than beside them. A figure who was rolled
	 * ACCEPTABLE on theft and then robbed holds the stance the robbery left them with — the
	 * derivation is where a conscience starts, not a floor it argues with.
	 */
	public EthicLayer personal(Ethics ethics, FigureId figure, Identifier race, long worldSeed) {
		Objects.requireNonNull(ethics, "ethics");
		Objects.requireNonNull(figure, "figure");
		Objects.requireNonNull(race, "race");

		EthicShifts shifts = shifts(figure);

		if (shifts.isEmpty()) {
			return PersonalEthics.derive(ethics, figure, race, worldSeed);
		}

		EthicLayer written = shifts.layer(ethics);
		EthicLayer derived = PersonalEthics.derive(ethics, figure, race, worldSeed);
		Map<Identifier, Identifier> personal = new LinkedHashMap<>();

		for (Identifier trigger : ethics.triggers()) {
			written.stance(trigger).or(() -> derived.stance(trigger))
					.ifPresent(stance -> personal.put(trigger, stance.id()));
		}

		return EthicLayer.of(EthicTier.PERSONAL, ethics, personal);
	}

	/**
	 * What this figure's ethical history is filed under: their own account of themselves. The holder
	 * is the figure because the personal tier is theirs — a shift is not something a third party
	 * believes about them, and filing it under an observer would make one figure's conscience
	 * unreadable without knowing who watched it move.
	 */
	private static ClaimSubject<EthicShifts> subject(FigureId figure) {
		return ClaimTypes.ETHIC_SHIFT.about(figure);
	}

	/** The last shift on one act, for a tooltip that wants the cause rather than the stance. */
	public Optional<EthicShift> latest(FigureId figure, Identifier trigger) {
		return shifts(figure).latest(trigger);
	}
}
