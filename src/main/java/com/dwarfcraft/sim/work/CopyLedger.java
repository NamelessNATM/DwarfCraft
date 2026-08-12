package com.dwarfcraft.sim.work;

import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.id.WorkId;

import java.util.List;
import java.util.Objects;

/**
 * The world's answer to "how many copies of this exist", asked of the log and of nothing else
 * (§2.1, §2.4).
 *
 * <p><b>There is no setter here and there is no field to set.</b> A copy is recorded by appending a
 * {@link CopyEvent}; the count is {@link #copies}, which folds the log. The two cannot disagree
 * because there is only one of them. Fame, rarity and "is this the last surviving copy" are the same
 * query at different thresholds — no flag, no tier, no curated list.
 *
 * <p><b>A copy is not a composition.</b> Nothing in this class can reach {@link ContentLedger#register}
 * and nothing in it builds a {@link WrittenContent}: copying points another physical object at a
 * record that already exists (§2.1), so there is exactly one author fact per work, permanently. The
 * ledger refuses an event naming a work it does not hold, because a copy of nothing is a carrier
 * pointing at nothing and inventing the record to make it valid is how one author fact becomes two.
 *
 * <p>Cheap to build: it wraps the already-loaded events. Callers make one per use rather than
 * holding it across ticks. Server thread only.
 */
public final class CopyLedger {
	private final ContentLedger content;
	private final CopyLedgerData data;

	/**
	 * The content ledger is required rather than optional, and it is the only thing this class reads
	 * from it: whether a work exists at all. That is what makes {@link #copies} able to distinguish
	 * "one copy, nobody ever wanted another" from "no such work" without either of them being stored.
	 */
	public CopyLedger(ContentLedger content, CopyLedgerData data) {
		this.content = Objects.requireNonNull(content, "content");
		this.data = Objects.requireNonNull(data, "data");
	}

	/**
	 * Records that a copy was made (§2.4). The live clock's door: a scribe copied something during
	 * play, and the event carries whose hand it was.
	 *
	 * <p>Appends unconditionally. An event identical to one already logged is a second copy of the
	 * same work by the same scribe in the same year at the same place, which is a thing that can
	 * happen and is two copies — collapsing them would lose one, and the count is the one number in
	 * §2 that is supposed to mean something.
	 */
	public void record(CopyEvent event) {
		requireCopyable(event);
		data.append(event);
	}

	/**
	 * Installs a copy event produced by a generation pass, and answers whether it was new.
	 *
	 * <p><b>Why this is not {@link #record}.</b> A region can be generated and committed twice — ids
	 * are derived, so the second install recognises what the first wrote rather than duplicating it
	 * (§S4.5), and every other store gets that for free because its records are keyed. Events are not
	 * keyed: they are a sequence, and appending the same century of copying twice would double every
	 * count in the region silently. The generation clock copies at most once per site per year
	 * (§A4 stage 6), so an anonymous event repeating itself exactly is a re-commit and never a second
	 * copy — which is exactly the distinction this method turns into a skip.
	 *
	 * @throws IllegalArgumentException if {@code event} names a scribe; the generation clock has a
	 *     site and not a person, and a signed event arriving here is a live copy on the commit path
	 */
	public boolean install(CopyEvent event) {
		requireCopyable(event);

		if (event.scribe().isPresent()) {
			throw new IllegalArgumentException(event + " was installed as a generation copy but names "
					+ "a scribe; a signed event is a live copy and appends rather than being installed");
		}

		if (data.holdsAnonymous(event)) {
			return false;
		}

		data.append(event);
		return true;
	}

	/**
	 * How many copies of {@code work} exist: the one that writing it implies, plus one per copy event
	 * (§2.1). Zero for a work the world has no record of — which is a different fact from a work
	 * nobody copied, and the only place the two are told apart.
	 */
	public int copies(WorkId work) {
		Objects.requireNonNull(work, "work");
		return content.isRecorded(work) ? 1 + data.count(work) : 0;
	}

	/** Every act of copying {@code work}, oldest first. The provenance behind the number. */
	public List<CopyEvent> events(WorkId work) {
		return data.of(work);
	}

	/**
	 * Every copy made at {@code site}, oldest first — the copying half of what a place has on its
	 * shelves (§2.4).
	 *
	 * <p>A copy stays where it was made, so this <em>is</em> the shelf: a ruin's books are a query
	 * against that site's own history rather than a list anybody wrote down. Nothing here checks
	 * whether the place still stands, and nothing should — the last library of a fallen civilization
	 * is exactly the case §2.4 says the copies outlive.
	 */
	public List<CopyEvent> copiesAt(SiteId site) {
		return data.at(site);
	}

	/** How many acts of copying the world remembers, over every work. */
	public int size() {
		return data.size();
	}

	/** How many works anybody ever wanted a second copy of. The fame set, as a number (§S9.3). */
	public int copiedWorkCount() {
		return data.workCount();
	}

	private void requireCopyable(CopyEvent event) {
		Objects.requireNonNull(event, "event");

		if (!content.isRecorded(event.work())) {
			throw new IllegalArgumentException(event + " copies a work the content ledger does not "
					+ "hold; copying never mints a content record (§2.1), so an unknown work here is "
					+ "an id that was never registered rather than a book to invent");
		}
	}
}
