package com.dwarfcraft.sim.work;

import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.id.WorkId;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * The global content registry: the only way to turn a {@link WorkId} into what is known about the
 * work it names (§2.1).
 *
 * <p><b>The resolve contract (§S2.3).</b> {@link #resolve} returns a record or a well-formed
 * absence. It never returns null, never fails, and never triggers a region load — structurally,
 * because the ledger is always resident (§S6.2) and this class holds no region storage at all. A
 * book whose work has been forgotten resolves to an absence rather than to an error path, which is
 * why there is no dangling-reference class of bug here and no load-time repair sweep.
 *
 * <p><b>There is nothing here that counts copies.</b> Copying emits an event and events are never
 * pruned (§1.9, §2.1), so how many copies exist is a query against the log; a method here would be
 * a second answer to it, and the two would disagree the first time a copy was made in a region that
 * was later dropped. Fame and rarity read the same query — no flag, no tier, no curated list.
 *
 * <p>Cheap to build: it wraps the already-loaded records. Callers make one per use rather than
 * holding it across ticks. Server thread only.
 */
public final class ContentLedger {
	private final ContentLedgerData data;

	public ContentLedger(ContentLedgerData data) {
		this.data = Objects.requireNonNull(data, "data");
	}

	/**
	 * What is known about {@code id}, or nothing at all. Callers branch on how much they got, never
	 * on whether the call worked — it always works.
	 *
	 * <p>A null id is a caller bug rather than an absence, and is rejected. Every other input,
	 * including an id no world ever composed, answers without throwing.
	 */
	public Optional<WrittenContent> resolve(WorkId id) {
		return data.find(id);
	}

	/** Whether anything is recorded under {@code id}. Also never loads a region. */
	public boolean isRecorded(WorkId id) {
		return data.contains(id);
	}

	/** Every work the world remembers, including ones no copy of survives. */
	public int size() {
		return data.size();
	}

	/**
	 * Every work composed at {@code site} — the writing half of what a place has on its shelves
	 * (§2.4).
	 *
	 * <p>A query, and there is nowhere for it to be stored: a site record listing its own works
	 * would be region-scoped state that a dropped region would have to carry back, and the work
	 * records already say where each was written. A site that never wrote anything answers with an
	 * empty list, which is also what a site nobody has ever heard of answers — the two are not told
	 * apart here, and nothing downstream needs them to be.
	 *
	 * <p>Never loads a region, like every other read on this ledger: the content ledger is resident,
	 * and a site id is a key into it rather than a place to go looking.
	 */
	public List<WorkId> composedAt(SiteId site) {
		return data.composedAt(site);
	}

	/**
	 * The id of the next work composed during play in the world with {@code worldSeed} (§2.7).
	 *
	 * <p><b>Allocation, not minting.</b> An id costs nothing and promises nothing until a record
	 * carrying it is registered (§S3.4), so a composition that is abandoned between the two leaves a
	 * gap in the ordinal space and nothing else. What it must never do is come back, which is why the
	 * counter behind this is persisted rather than read off the size of the ledger: a record removed
	 * by an operator (§2.7) would otherwise hand the next author an id that books already in the
	 * world point at.
	 *
	 * <p>Here rather than on a mint of its own because this is the only object that knows how many
	 * works the world has named on this clock, and a second place that knew it could disagree with it.
	 * The generation clock never calls this — a region derives its own ids from its own ordinal space,
	 * with no counter and no coordination (§S4.5).
	 */
	public WorkId nextLiveWorkId(long worldSeed) {
		return WorkId.ofWorld(worldSeed, data.allocateLiveOrdinal());
	}

	/**
	 * Records a composed work (§2.4 — a region's poet and a player's scribe arrive here by the same
	 * route, and nothing downstream can tell which).
	 *
	 * <p>Registering the identical record twice is a no-op, so a retried generation pass installs
	 * what it installed before. Registering a <em>different</em> record under an id the ledger
	 * already holds throws: every physical copy in the world points at that id and there is meant to
	 * be exactly one author fact per work, permanently (§2.1). Overwriting would rewrite the
	 * provenance of books that already exist, and it would do it silently.
	 */
	public void register(WrittenContent content) {
		Objects.requireNonNull(content, "content");

		if (data.isRedacted(content.id())) {
			throw new IllegalArgumentException("work " + content.id().display()
					+ " was removed by an operator (§2.7) and cannot be registered again; a record "
					+ "written back under a removed id would restore it to every copy that points at "
					+ "it, which is exactly what the removal undid");
		}

		Optional<WrittenContent> existing = data.find(content.id());

		if (existing.isEmpty()) {
			data.put(content);
			return;
		}

		if (!existing.get().equals(content)) {
			throw new IllegalArgumentException("work " + content.id().display()
					+ " is already recorded as " + existing.get() + " and cannot be re-registered as "
					+ content + "; copying never mints a new record (§2.1), so two different works "
					+ "under one id means an id was allocated twice");
		}
	}

	/**
	 * An operator removes the record for {@code work} in {@code year} (§2.7).
	 *
	 * <p><b>One removal reaches every copy, because there was only ever one thing to remove.</b> A
	 * physical book carries ids and resolves them here at the moment it is read, titled or shelved
	 * (§2.1) — so dropping the record empties every copy of it at once, wherever they are, including
	 * the ones in unloaded chunks, in unopened chests that have not rolled yet, and in the inventory
	 * of a player who is not online. Nothing sweeps the world, nothing rewrites an item, and there is
	 * no hunt: that asymmetry is the whole reason §2.7 offers the content record as the thing an
	 * operator acts on rather than the book.
	 *
	 * <p><b>What survives is the copy log and a tombstone.</b> Copy events are never pruned (§1.9) and
	 * are not touched here: they record acts that happened, and a work with no record answers zero
	 * copies anyway ({@link CopyLedger#copies}) because the count asks whether the work exists first.
	 * The {@link ContentRedaction} left behind keeps the removal from being a silent drop, and keeps
	 * the id from ever being written again.
	 *
	 * @return what was removed, or nothing if the ledger held no record under {@code work} — which is
	 *     also what a second removal of the same id answers
	 */
	public Optional<ContentRedaction> remove(WorkId work, int year) {
		Objects.requireNonNull(work, "work");
		return data.remove(work, year);
	}

	/** What an operator removed under {@code work}, if anything. For reports, never for a byline. */
	public Optional<ContentRedaction> redaction(WorkId work) {
		return data.redaction(work);
	}

	/** Every removal, ordered by id. The audit half of {@link #remove}. */
	public List<ContentRedaction> redactions() {
		return data.redactions();
	}
}
