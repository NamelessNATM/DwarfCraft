package com.dwarfcraft.sim.claim;

import com.dwarfcraft.sim.id.SimId;

import net.minecraft.resources.Identifier;

/**
 * Something a holder has put on the record about one aspect of one thing.
 *
 * <p>Two kinds, and only two: a {@link Claim}, which gives an answer, and a {@link Retraction},
 * which withdraws one. They are siblings rather than a claim with a nullable value because the
 * withdrawal is itself dated and stored — a holder who has stopped believing where the crown is has
 * done something, and something that happened in a year is a record, not an absent one.
 *
 * <p>Both are stored in the same ledger under the same key, so a retraction supersedes the claim it
 * withdraws exactly the way a newer claim would. That is what makes "say nothing at all" reachable:
 * without a stored withdrawal, a knower who gave up an answer would silently fall back to the global
 * prior, and retracting would be indistinguishable from never having diverged.
 */
public sealed interface Statement permits Claim, Retraction {
	HolderId holder();

	/** What this is about. */
	SimId about();

	/**
	 * Which aspect it speaks to, or {@link Retraction#EVERYTHING} for a withdrawal that covers every
	 * aspect of its subject at once.
	 */
	Identifier aspectId();

	/**
	 * The year of the state of the world being described — not the year the holder heard about it
	 * (see {@link Claim#asOf()}).
	 */
	int asOf();
}
