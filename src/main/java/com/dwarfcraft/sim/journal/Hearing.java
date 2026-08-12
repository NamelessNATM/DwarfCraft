package com.dwarfcraft.sim.journal;

import com.dwarfcraft.sim.claim.Claim;
import com.dwarfcraft.sim.claim.ClaimLedger;
import com.dwarfcraft.sim.claim.HolderId;
import com.dwarfcraft.sim.id.FigureId;

import java.util.Objects;
import java.util.Optional;

/**
 * What happens when somebody is told something (§2.5, §S1). The one door, for every listener.
 *
 * <p>{@link com.dwarfcraft.sim.work.Reading} beside it is the same shape for the other channel, and
 * the pair is deliberate: <b>a fact read and a fact heard are the same kind of thing</b>, and the
 * journal is one channel carrying both. What differs is only what each door knows how to unpack.
 *
 * <p>Two things happen, and they are not the same thing:
 *
 * <ul>
 *   <li><b>The listener comes to believe it</b> — their own copy of the claim, filed under them, is
 *       what the belief ledger composes over the prior when anybody asks them (§S12.3).
 *   <li><b>The journal records that this source said it</b> — filed under the <em>source</em>, with
 *       the source's date, because the entry's job is to say who told you and when they were talking
 *       about.
 * </ul>
 *
 * <h2>The journal records what was said even when the belief does not move</h2>
 *
 * <p>{@link ClaimLedger#hear} declines a statement older than one the listener already holds: stale
 * gossip does not overwrite fresh first-hand knowledge. <b>The journal appends regardless.</b> An
 * entry records a claim, not a truth and not a change of mind — being told an out-of-date account is
 * exactly the case §2.6 asks the player to notice, and a journal that only wrote down the statements
 * that won would have quietly made the comparison on their behalf.
 *
 * <p>That asymmetry is why this is one door rather than two calls at every future call site. A
 * caller that remembered the ledger and forgot the journal would lose the source of a belief; one
 * that mirrored the ledger's decision into the journal would delete the contradiction.
 *
 * <p>Server thread only, and the stores are handed in rather than fetched, for the reason
 * {@code Reading}'s are: the annual pass runs against its own scope, and a static reach for the
 * server would put a live lookup inside generation.
 */
public final class Hearing {
	private Hearing() {
	}

	/**
	 * Tells {@code listener} what {@code told} says, in {@code acquiredYear}.
	 *
	 * @param told the statement as its <em>source</em> holds it — a speaker, or the work being
	 *     quoted. Its holder is who the journal will credit and its {@code asOf} is the year the
	 *     entry carries, which is the year of the state of the world being described and never the
	 *     year this call happens in (§S12.4)
	 * @param acquiredYear when the listener came by it, which gates whether the news could have
	 *     reached them yet and is then discarded — nothing stores it, here or in the ledger
	 * @return what the listener believes about that subject afterwards, which is unchanged if they
	 *     already held something more recent
	 * @throws IllegalArgumentException if the source is the listener themselves, or if
	 *     {@code acquiredYear} precedes the claim's own year
	 */
	public static Optional<? extends Claim<?>> hear(FigureId listener, Claim<?> told,
			int acquiredYear, ClaimLedger beliefs, JournalData journal) {
		Objects.requireNonNull(listener, "listener");
		Objects.requireNonNull(told, "told");
		Objects.requireNonNull(beliefs, "beliefs");
		Objects.requireNonNull(journal, "journal");

		// Built before anything is written: the entry's constructor is what refuses a source that is
		// the listener, and a refusal after the belief had been filed would leave a belief whose
		// source the journal never recorded.
		Acquisition entry = new Acquisition.Asserted(listener, told);

		// The belief first, so that an acquisition year the ledger refuses as impossible throws
		// before the journal has written down something that could not have been heard.
		Optional<? extends Claim<?>> believed = beliefs.hear(adopt(told, listener), acquiredYear);

		journal.record(entry);
		return believed;
	}

	/**
	 * The same statement, held by the listener instead of the source. A copy rather than a move: the
	 * source goes on holding what they said, which is what makes them quotable to the next person
	 * and what the journal's entry points back at.
	 *
	 * <p>Generic so that the asserted value keeps the type its aspect gave it; the wildcard from the
	 * caller is captured here and nowhere else.
	 */
	private static <T> Claim<T> adopt(Claim<T> told, FigureId listener) {
		return new Claim<>(told.subject(), told.asserted(), told.asOf(), HolderId.of(listener));
	}
}
