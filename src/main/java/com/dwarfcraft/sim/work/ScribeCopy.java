package com.dwarfcraft.sim.work;

import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.id.WorkId;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Copying during play (§2.4): a scribe made another copy of something, and the world logged it.
 *
 * <p><b>The live clock's half of one operation.</b> The generation clock copies through
 * {@link Library#copy} into a region's scratch log and the commit stage installs what it produced;
 * this copies straight into the world's log, because there is no pass to commit and the world is
 * already loaded. Both append the same {@link CopyEvent} and both are counted by the same fold
 * (§2.1) — a work copied twice by a monastery in year 40 and twice by a player's scribe in year 400
 * has four copies, and nothing downstream can tell the two pairs apart.
 *
 * <p><b>The only difference is the stamp.</b> A live copy names the figure who made it, because
 * there is one; a generation copy names a site, because a pass has places and not people. The stamp
 * is on the event and never on the book — see below.
 *
 * <h2>What copying does not do</h2>
 *
 * <p><b>It never mints a content record.</b> There is no path from here to
 * {@link ContentLedger#register} and nothing here builds a {@link WrittenContent}: the copy points
 * at the record that already exists, so a work has exactly one author fact permanently however many
 * copies of it are made (§2.1).
 *
 * <p><b>It leaves no mark on the copy.</b> The volumes handed back are {@link Volumes#bind} of the
 * work's own id and page count — the same carriers the original was bound from, byte for byte. No
 * scribe field, no copied-from, no generation number: <b>there is no copy depth</b> (§2.4) and it is
 * not a signal a player may weigh. A reader holding the book cannot tell it from the original by
 * anything written on it.
 *
 * <h2>What the live clock does not do yet</h2>
 *
 * <p><b>A copy is a wholly separate artifact</b> — its own id, its own name out of the object
 * register, its own dated creation (Artifacts §8.1) — <b>and the generation clock mints one while
 * this clock does not.</b> The event logged here therefore names no object, which is the same shape
 * a pass with no object register produces and reads the same way everywhere downstream.
 *
 * <p>It is a gap in wiring rather than in design, and the reason is a boundary rather than an
 * oversight: naming an object means flagging an item, {@code ArtifactMint} takes an
 * {@link net.minecraft.world.item.ItemStack} and therefore a loaded world, and this is a ledger
 * operation that runs without one. So the mint belongs to whatever turns these carriers into items —
 * and <b>nothing in this build does</b>. There is no live copying path at all: this class is reached
 * by tests and by no caller. The live half of §8.1 lands with that caller, in one place, and what it
 * has to do is allocate a random id (§11.0), project the first volume, and name it.
 *
 * <p>Until then the two clocks disagree about what copying produces, and it is worth being plain
 * that this is the disagreement: an event with no object is an act whose book nothing can refer to.
 *
 * <h2>The toggle</h2>
 *
 * <p><b>This is where a server turns propagation off (§2.7), because this is what propagation is.</b>
 * The switch is not on writing: §2.7 separates the two sentences deliberately — writing is unbounded
 * and propagation is capped — so a gate on composing would be the wrong half, and would tell an
 * author their book did not exist rather than that it did not travel. It is not on the record
 * either, because a work carries no mark of the clock that wrote it (§2.7) and a gate that had to
 * ask would need one.
 *
 * <p>It follows that the toggle governs live copying entire, and that is the honest bound today: the
 * live clock's only copying is the route a player's work takes outward, and the forgery feature is
 * the same route with a false account on it. The generation clock is untouched — a region's centuries
 * of copying go through {@link Library#copy} and are what a world is built out of, not something a
 * server decides about after the fact. <b>When a live pass copies on an NPC's behalf, this gate
 * narrows to the author</b>, and the thing it will ask — is this figure a player's — is the same
 * binding the live door still waits on (§1.4).
 *
 * <p>Server thread only, like every other ledger operation.
 */
public final class ScribeCopy {
	private final ContentLedger content;
	private final CopyLedger copies;
	private final WorkLength lengths;
	private final boolean propagates;

	/**
	 * @param propagates what the server's propagation rule currently says
	 *     ({@code ModRegistries.propagates}). Passed in rather than read here so that the simulation
	 *     stays free of the game-rule tables, and read at construction rather than held across ticks
	 *     because callers build one of these per use, like every other ledger wrapper
	 * @param lengths how long a work runs, which is what it narrates to (§2.3). A seam rather than
	 *     a narrator, so that copying stays a ledger operation and does not pull the sentence banks
	 *     and the claim ledger into a scribe's day
	 */
	public ScribeCopy(ContentLedger content, CopyLedger copies, WorkLength lengths,
			boolean propagates) {
		this.content = Objects.requireNonNull(content, "content");
		this.copies = Objects.requireNonNull(copies, "copies");
		this.lengths = Objects.requireNonNull(lengths, "lengths");
		this.propagates = propagates;
	}

	/**
	 * Whether a copy made through this instance would be allowed. Callers ask before offering the
	 * work, so that a scribe who cannot copy is a scribe with nothing to do rather than a failure
	 * somebody has to explain.
	 */
	public boolean propagates() {
		return propagates;
	}

	/**
	 * {@code scribe} copies {@code work} at {@code site} in {@code year}, and the world remembers
	 * that they did.
	 *
	 * <p>Returns the physical volumes the act produced, which a caller turns into items through
	 * {@link BookProjection}. A work too long for one book comes back as several, exactly as it did
	 * when it was written (§2.1) — copying does not change how long anything is.
	 *
	 * <p>The work's record is untouched, which is what makes a propagated work stay attributable: a
	 * copy points at the author fact rather than carrying one of its own (§2.1), so the figure who
	 * wrote it is named by every copy that ever spreads, and the byline on the hundredth is the one
	 * the ledger has held since it was written.
	 *
	 * @throws IllegalArgumentException if the world holds no record of {@code work}; a copy of
	 *     nothing is a carrier pointing at nothing, and minting the record to make it valid is the
	 *     one thing copying must never do
	 * @throws IllegalStateException if this server has propagation turned off. Loudly rather than
	 *     quietly: a caller that did not ask {@link #propagates()} first has a bug, and an empty list
	 *     handed back instead would be a scribe silently copying nothing for as long as the rule
	 *     stayed off
	 */
	public List<WorkCarrier> copy(WorkId work, SiteId site, int year, FigureId scribe) {
		Objects.requireNonNull(work, "work");

		if (!propagates) {
			throw new IllegalStateException("scribe " + scribe.display() + " copied work "
					+ work.display() + " while this server has propagation turned off (§2.7); ask "
					+ "propagates() before offering a work to a scribe");
		}

		Optional<WrittenContent> record = content.resolve(work);

		if (record.isEmpty()) {
			throw new IllegalArgumentException("scribe " + scribe.display() + " copied work "
					+ work.display() + " at " + site.display() + " in year " + year
					+ ", which the content ledger does not hold; copying never mints a record (§2.1)");
		}

		copies.record(CopyEvent.byScribe(work, site, year, scribe));

		// From the work's own length, not from anything about this act: the copy is the same object
		// the original is, and binding it a second time has to produce the same volumes.
		return Volumes.bind(work, lengths.pages(work));
	}
}
