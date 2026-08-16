package com.dwarfcraft.sim.claim;

import com.dwarfcraft.sim.id.SimId;

import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * The one place beliefs are written and read (§S12.3).
 *
 * <p>Every system that deals in what someone thinks — rumoured locations, mistaken identity in a
 * plot, a stale map, secondhand history, a forged deed — goes through these methods. None of them
 * holds its own store, and none of them needs a truth field, because this ledger does not hold
 * truth: where a work actually is and who actually did a thing are the ordinary records the
 * simulation already keeps, and a claim is an unprivileged statement standing beside them (§S12.2).
 *
 * <h2>Prior and deltas</h2>
 * A subject may carry a claim held by {@link HolderId#common()} — the global prior, what everyone
 * has heard. Every other holder's claims are deltas over it, and {@link #belief} composes the two at
 * ask time: the more recent statement answers, the holder's own winning a tie. <b>The composed
 * answer is never written back.</b> Storing it would give each knower a private copy of the prior
 * that no longer moved when the prior did, which is the bug this shape exists to make impossible —
 * a knower cannot end up staler than common knowledge, because a delta older than the prior is
 * simply shadowed by it.
 *
 * <p>A {@link Retraction} is how a holder gets out from under the prior: a withdrawal newer than the
 * prior composes to nothing at all, so "I no longer know where it is" is expressible and is not the
 * same state as "I never had my own answer".
 *
 * <p><b>Belief changes only by being told (§S12.4).</b> The only mutators are {@link #hear} and
 * {@link #retract}, and something has to call them. There is no periodic reconciliation, no eventual
 * consistency, and no sweep that quietly corrects a holder who is wrong: a message that never
 * arrives is a belief that never updates, permanently. That is the design rather than a gap in it,
 * which is why there is deliberately no method here for "make everyone's beliefs correct".
 */
public final class ClaimLedger {
	private final ClaimLedgerData data;

	public ClaimLedger(ClaimLedgerData data) {
		this.data = Objects.requireNonNull(data, "data");
	}

	/**
	 * Records that {@code claim}'s holder now believes it, first-hand: they are witnessing in the
	 * same year the claim is dated, so there is no acquisition gate to pass.
	 */
	public <T> Optional<Claim<T>> hear(Claim<T> claim) {
		Objects.requireNonNull(claim, "claim");
		return hear(claim, claim.asOf());
	}

	/**
	 * Records that {@code claim}'s holder came to believe it in {@code acquiredYear}, and returns
	 * what they hold about that subject afterwards — empty if what they hold is a withdrawal.
	 *
	 * <p><b>{@code acquiredYear} is a gate, and is then discarded.</b> It decides whether the claim
	 * is usable yet — news of a year 344 state of the world cannot reach anyone in 340 — and nothing
	 * about it is stored. What is stored is the claim's own date, the year of the believed event, so
	 * two holders who heard the same news a decade apart hold the same belief about the same moment.
	 * Persisting acquisition would invert that: the delay would become part of the belief, and every
	 * reader downstream would have to decide which of two dates it meant.
	 *
	 * <p>Being told something older than what is already held changes nothing: the returned claim is
	 * the one already there. That is a judgement about recency and not about truth — the ledger has
	 * no way to tell whether either claim is correct, and the older one may well be the right one. It
	 * is here because the alternative, letting stale gossip overwrite fresh first-hand knowledge,
	 * makes the year a claim carries meaningless.
	 *
	 * @throws IllegalArgumentException if {@code acquiredYear} precedes the claim's own year
	 */
	public <T> Optional<Claim<T>> hear(Claim<T> claim, int acquiredYear) {
		Objects.requireNonNull(claim, "claim");

		if (acquiredYear < claim.asOf()) {
			throw new IllegalArgumentException(claim.holder() + " acquired in year " + acquiredYear
					+ " a claim about year " + claim.asOf() + "; news cannot arrive before the thing "
					+ "it is about happens (§S12.4)");
		}

		Optional<Statement> existing = held(claim.holder(), claim.subject());

		if (existing.isPresent() && existing.get().asOf() > claim.asOf()) {
			return existing.filter(Claim.class::isInstance).map(ClaimLedger::cast);
		}

		data.put(claim);
		return Optional.of(claim);
	}

	/**
	 * Records that {@code holder} withdraws whatever they had to say about this one aspect, as of
	 * {@code asOf}. Blanks that field for them: composed, they now answer with the prior if the prior
	 * is more recent, and with nothing at all if it is not.
	 *
	 * <p>Withdrawing something older than what is held changes nothing, exactly as hearing it would;
	 * the return says which happened.
	 */
	public boolean retract(HolderId holder, ClaimSubject<?> subject, int asOf) {
		return record(Retraction.of(holder, subject, asOf));
	}

	/**
	 * Records that {@code holder} withdraws everything they had to say about {@code about}, in every
	 * aspect at once, as of {@code asOf}. One statement rather than one per aspect: a holder who has
	 * given up on a subject has done a single thing, and enumerating the aspects would leave an
	 * aspect minted later still answered by a knower who had already stopped answering.
	 */
	public boolean retractEverything(HolderId holder, SimId about, int asOf) {
		return record(Retraction.everything(holder, about, asOf));
	}

	/**
	 * What {@code holder} answers about {@code subject}, composed: their own statement over the
	 * global prior, freshest first. A well-formed absence means they say nothing at all — either
	 * nobody has ever spoken to this subject, or the freshest statement covering it is a withdrawal.
	 * Never an error, and never written back.
	 */
	public <T> Optional<Claim<T>> belief(HolderId holder, ClaimSubject<T> subject) {
		return standing(holder, subject).filter(Claim.class::isInstance).map(ClaimLedger::cast);
	}

	/**
	 * The same composition as {@link #belief}, one step earlier: the statement that stands for
	 * {@code holder} about {@code subject}, <b>a withdrawal returned as itself</b> rather than as an
	 * absence.
	 *
	 * <p>For a caller that has a floor of its own underneath this ledger — the artifact census
	 * (Artifacts §6.3) is the one that exists — and therefore has to tell <em>this holder has
	 * stopped answering</em> from <em>nobody ever spoke to this</em>. {@link #belief} collapses the
	 * two into an empty, which is right for a caller with nothing beneath it and would silently turn
	 * every retraction back into the floor for a caller that has one.
	 *
	 * <p>Still composed and still never written back. It is the same private walk both methods use,
	 * exposed at the point where the two answers still differ.
	 */
	public Optional<Statement> standing(HolderId holder, ClaimSubject<?> subject) {
		Objects.requireNonNull(holder, "holder");
		Objects.requireNonNull(subject, "subject");

		return compose(holder, subject.about(), subject.aspect().id());
	}

	/**
	 * Everything {@code holder} can answer about {@code about}, one claim per aspect, composed the
	 * same way {@link #belief} composes one. This is the whole record as that holder would give it:
	 * the prior's fields, with theirs written over the top and their withdrawals blanked out.
	 *
	 * <p>Built per call and never stored. An aspect nobody has spoken to is absent rather than
	 * present-and-empty.
	 */
	public List<Claim<?>> view(HolderId holder, SimId about) {
		Objects.requireNonNull(holder, "holder");
		Objects.requireNonNull(about, "about");

		List<Claim<?>> composed = new ArrayList<>();

		for (Identifier aspect : aspectsSpokenTo(about)) {
			compose(holder, about, aspect).filter(Claim.class::isInstance)
					.ifPresent(statement -> composed.add((Claim<?>) statement));
		}

		return composed;
	}

	/** What everyone has heard about {@code subject}, uncomposed. Absent for most things. */
	public <T> Optional<Claim<T>> prior(ClaimSubject<T> subject) {
		return belief(HolderId.common(), subject);
	}

	/**
	 * The statement {@code holder} has filed about {@code subject} in their own right — no prior
	 * composed in, and a withdrawal returned as itself. What a debug command shows to answer "does
	 * this knower diverge from common knowledge, and how" (legibility).
	 */
	public Optional<Statement> held(HolderId holder, ClaimSubject<?> subject) {
		Objects.requireNonNull(holder, "holder");
		Objects.requireNonNull(subject, "subject");

		return data.find(new ClaimLedgerData.Held(holder, subject.about(), subject.aspect().id()));
	}

	/**
	 * Everything anyone has said about {@code about}, across every aspect, uncomposed. This is the
	 * query a player-facing screen asks: several holders, several answers, no indication of which is
	 * right.
	 */
	public List<Claim<?>> claimsAbout(SimId about) {
		Objects.requireNonNull(about, "about");
		return claims(statement -> statement.about().equals(about));
	}

	/** Everything {@code holder} has claimed in their own right. Deltas, not what they would say. */
	public List<Claim<?>> claimsBy(HolderId holder) {
		Objects.requireNonNull(holder, "holder");
		return claims(statement -> statement.holder().equals(holder));
	}

	/** Every withdrawal {@code holder} has filed. The other half of {@link #claimsBy}. */
	public List<Retraction> retractionsBy(HolderId holder) {
		Objects.requireNonNull(holder, "holder");

		return data.filter(statement -> statement.holder().equals(holder)).stream()
				.filter(Retraction.class::isInstance)
				.map(Retraction.class::cast)
				.toList();
	}

	/** How many statements the world is holding. */
	public int size() {
		return data.size();
	}

	/** True if the withdrawal now stands; false if the holder already held something more recent. */
	private boolean record(Retraction retraction) {
		Optional<Statement> existing = data.find(ClaimLedgerData.Held.of(retraction));

		if (existing.isPresent() && existing.get().asOf() > retraction.asOf()) {
			return false;
		}

		data.put(retraction);
		return true;
	}

	/**
	 * The statement that answers for {@code holder} about one aspect: the fresher of what they hold
	 * and what is commonly known, the holder winning a tie.
	 *
	 * <p>The tie goes to the holder because the prior is the floor, not the authority — a knower who
	 * learned something in the same year the world did is not thereby overruled. The floor is what
	 * makes "no knower is staler than the prior" true: a delta older than the prior never surfaces.
	 */
	private Optional<Statement> compose(HolderId holder, SimId about, Identifier aspect) {
		Statement own = fresher(raw(holder, about, aspect), raw(holder, about, Retraction.EVERYTHING));
		Statement common = holder.equals(HolderId.common()) ? null
				: fresher(raw(HolderId.common(), about, aspect),
						raw(HolderId.common(), about, Retraction.EVERYTHING));

		if (own == null) {
			return Optional.ofNullable(common);
		}

		return Optional.of(common == null || own.asOf() >= common.asOf() ? own : common);
	}

	/** Aspect-specific beats subject-wide on a tie: it is the more particular thing that was said. */
	private static Statement fresher(Statement specific, Statement wide) {
		if (specific == null) {
			return wide;
		}

		return wide == null || specific.asOf() >= wide.asOf() ? specific : wide;
	}

	private Statement raw(HolderId holder, SimId about, Identifier aspect) {
		return data.find(new ClaimLedgerData.Held(holder, about, aspect)).orElse(null);
	}

	/** Every aspect of {@code about} anyone has claimed to, in ledger order. */
	private Set<Identifier> aspectsSpokenTo(SimId about) {
		Set<Identifier> aspects = new LinkedHashSet<>();

		for (Claim<?> claim : claimsAbout(about)) {
			aspects.add(claim.aspectId());
		}

		return aspects;
	}

	private List<Claim<?>> claims(java.util.function.Predicate<Statement> match) {
		List<Claim<?>> found = new ArrayList<>();

		for (Statement statement : data.filter(match)) {
			if (statement instanceof Claim<?> claim) {
				found.add(claim);
			}
		}

		return List.copyOf(found);
	}

	/**
	 * The stored claim was filed under this exact aspect, and an aspect carries the type of its own
	 * asserted value — so a claim found under {@code ClaimType<T>} has a {@code T} in it. The cast
	 * lives here alone so that no caller has to write one.
	 */
	@SuppressWarnings("unchecked")
	private static <T> Claim<T> cast(Statement statement) {
		return (Claim<T>) statement;
	}
}
