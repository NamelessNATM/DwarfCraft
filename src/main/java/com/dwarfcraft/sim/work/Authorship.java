package com.dwarfcraft.sim.work;

import com.dwarfcraft.sim.claim.Claim;
import com.dwarfcraft.sim.claim.ClaimLedger;
import com.dwarfcraft.sim.claim.ClaimSubject;
import com.dwarfcraft.sim.claim.ClaimTypes;
import com.dwarfcraft.sim.claim.HolderId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.WorkId;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Who a holder thinks wrote a work, which is not always who did (§2.6).
 *
 * <p>This is the read side of misattribution, and it is a composition rather than a field: the
 * content record's own {@code author} is what the world knows, and a
 * {@link ClaimTypes#AUTHORSHIP} claim is an unprivileged statement laid over it. <b>The ledger
 * never stops knowing the truth</b> — nothing here writes to {@link WrittenContent}, and
 * {@link #recorded} answers off the record however loudly anyone is arguing.
 *
 * <p>A work misattributed for two centuries is error rather than deception, which is why the
 * mistake lives with the holders who believe it instead of on the work: what everyone has heard
 * ({@link HolderId#common()}) is what a book's cover says, a scholar who knows better holds a
 * delta that answers with the real hand, and neither of them has corrected or corrupted anything.
 * This is a clean divergence from DF, which has one author field, written by the composer and read
 * straight off the record, with no per-knower attribution anywhere.
 *
 * <h2>Two rungs, and why the record is the floor</h2>
 *
 * <p>{@link #believed} answers with a holder's composed claim if there is one, and with the record
 * otherwise — including when the holder has withdrawn what they had to say. That is deliberately
 * unlike a location, where a withdrawal composes to silence (§2.6): nobody always knows where a
 * thing is, but the world always knows who wrote a work, so there is a fact underneath to fall back
 * to and answering "an unknown hand" for a work whose author is recorded would be inventing a
 * second error on top of the first.
 *
 * <p>Cheap to build: it wraps two resident ledgers. Callers make one per use rather than holding it
 * across ticks. Server thread only.
 */
public final class Authorship {
	private final ContentLedger content;
	private final ClaimLedger beliefs;

	public Authorship(ContentLedger content, ClaimLedger beliefs) {
		this.content = Objects.requireNonNull(content, "content");
		this.beliefs = Objects.requireNonNull(beliefs, "beliefs");
	}

	/**
	 * The subject "who wrote this work", which every attribution claim is filed against. One place
	 * rather than each caller pairing the aspect with an id: a claim filed against a different
	 * subject is one no byline would ever read.
	 */
	public static ClaimSubject<FigureId> of(WorkId work) {
		Objects.requireNonNull(work, "work");
		return ClaimTypes.AUTHORSHIP.about(work);
	}

	/**
	 * Who actually wrote it, off the content record. Absent means anonymous — nobody was ever
	 * recorded, which is the ordinary case for an old manuscript — or that the ledger has forgotten
	 * the work entirely, and those are the same answer to a byline (§2.1).
	 */
	public Optional<FigureId> recorded(WorkId work) {
		Objects.requireNonNull(work, "work");
		return content.resolve(work).flatMap(WrittenContent::author);
	}

	/**
	 * Who {@code holder} would say wrote it: their own claim over the prior, and the record beneath
	 * both. A holder nobody has told anything answers with the truth, which is why the overwhelming
	 * majority of books are correctly credited without a single claim being stored for them.
	 */
	public Optional<FigureId> believed(HolderId holder, WorkId work) {
		Objects.requireNonNull(holder, "holder");
		Objects.requireNonNull(work, "work");

		return beliefs.belief(holder, of(work))
				.map(Claim::asserted)
				.or(() -> recorded(work));
	}

	/**
	 * Whether {@code holder} credits the work to somebody other than its composer — the state a
	 * better-informed scholar exists to correct. A judgement about a holder against the record, and
	 * not a truth field on any claim (§S12.2): what is compared here is two records the world
	 * already keeps.
	 */
	public boolean isMistaken(HolderId holder, WorkId work) {
		return !believed(holder, work).equals(recorded(work));
	}

	/**
	 * Everything anyone has said about who wrote {@code work}, uncomposed and in no order of merit.
	 * What a legibility screen shows: several hands named, with no indication of which is right.
	 */
	public List<Claim<?>> contested(WorkId work) {
		Objects.requireNonNull(work, "work");

		return beliefs.claimsAbout(work).stream()
				.filter(claim -> claim.aspectId().equals(ClaimTypes.AUTHORSHIP.id()))
				.toList();
	}
}
