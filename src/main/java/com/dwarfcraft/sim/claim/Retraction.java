package com.dwarfcraft.sim.claim;

import com.dwarfcraft.DwarfCraft;
import com.dwarfcraft.sim.id.SimId;

import net.minecraft.resources.Identifier;

import java.util.Objects;

/**
 * A holder withdrawing what they had to say — about one aspect, or about a subject entirely.
 *
 * <p>It carries no value. That is the whole point: a retraction composed over a global prior yields
 * nothing rather than falling back, so a knower can genuinely have stopped knowing where something
 * is. Blanking a field by asserting a "nowhere" {@link Place} would be a claim about a location, and
 * the next system to read it would have to special-case a magic value.
 *
 * <p>Like every statement it is dated by the state of the world it describes, so it competes with
 * claims on recency: withdrawing in year 350 beats a prior formed in 344, and a prior refreshed in
 * 360 beats the withdrawal. Neither wins by being a retraction, which keeps §S12.2 intact — a
 * withdrawal is not a correction, and nothing here says the holder was wrong before.
 */
public record Retraction(HolderId holder, SimId about, Identifier aspectId, int asOf)
		implements Statement {
	/**
	 * The aspect a subject-wide withdrawal is filed under. Not a claimable aspect and never
	 * registrable as one ({@link ClaimTypes} refuses the path), so it can share the ledger's key
	 * space with real aspects without ever colliding with one.
	 */
	public static final Identifier EVERYTHING = DwarfCraft.id("everything");

	public Retraction {
		Objects.requireNonNull(holder, "holder");
		Objects.requireNonNull(about, "about");
		Objects.requireNonNull(aspectId, "aspectId");
	}

	/** {@code holder} no longer has anything to say about this one aspect. */
	public static Retraction of(HolderId holder, ClaimSubject<?> subject, int asOf) {
		Objects.requireNonNull(subject, "subject");
		return new Retraction(holder, subject.about(), subject.aspect().id(), asOf);
	}

	/** {@code holder} no longer has anything to say about {@code about} at all, in any aspect. */
	public static Retraction everything(HolderId holder, SimId about, int asOf) {
		return new Retraction(holder, about, EVERYTHING, asOf);
	}

	/** Whether this covers every aspect of its subject rather than the single one named. */
	public boolean coversEverything() {
		return EVERYTHING.equals(aspectId);
	}

	@Override
	public String toString() {
		return "Retraction[" + holder + " withdraws "
				+ (coversEverything() ? "everything about " + about.display() : aspectId + " of " + about.display())
				+ ", as of year " + asOf + "]";
	}
}
