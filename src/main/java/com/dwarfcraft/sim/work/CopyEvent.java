package com.dwarfcraft.sim.work;

import com.dwarfcraft.sim.id.ArtifactId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SimIdCodecs;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.id.WorkId;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.Objects;
import java.util.Optional;

/**
 * One act of copying, as it happened (§2.4): which work, where, in which year, and — when there was
 * somebody to name — whose hand.
 *
 * <p><b>This record is the copy count.</b> There is no {@code copyCount} field anywhere in §2
 * because copying emits one of these and events are never pruned (§1.9), so how many copies of a
 * work exist is a query over the log. A stored number would be a second answer to a question the log
 * already answers, and the two would disagree the first time a copy was made in a region that was
 * later dropped. Rarity and fame read the same query: a work in two copies is rare because two
 * events exist, with no flag, no tier and no curated list (§2.1).
 *
 * <p><b>One record, both clocks.</b> A generation copy is an annual-pass operation at a site and
 * names nobody; a live copy is an ordinary activity and is stamped with the figure who did it. That
 * is the whole difference between the two, and it is one optional field rather than two record
 * types — the count, the fame query and the ledger cannot tell which clock a copy came from, which
 * is the property that keeps a player's scribe and a region's the same act.
 *
 * <p><b>The mark is on the event, never on the copy.</b> The physical book a copy produces is a
 * {@link WorkCarrier} pointing at the same {@link WrittenContent} as every other copy — no scribe,
 * no author of the copy, no generation number, and no copy depth (§2.4). Who copied it is a fact the
 * world's log holds about an act; it is not a property of the object, and a reader holding the book
 * cannot tell an original from a copy by anything written on it.
 *
 * <h2>And which object the act made</h2>
 *
 * <p>A copy is a wholly separate artifact (Artifacts §8.1) — its own id, its own name, its own dated
 * creation — and {@link #object} is where that object is named. <b>This is the relation between a
 * copy and the work it was made from, and it is deliberately held here rather than on either
 * record.</b> §8.1's whole point is that neither object points at the other: a copy carrying a
 * copied-from would be a lineage to repair when the thing it named was destroyed, and this log has
 * nothing to repair because an act that happened stays true whatever became of what it produced.
 *
 * <p>It does not make an original tellable from a copy. Both carry the same work, both were bound
 * from the same length, and neither says which came first; what this adds is that the world knows
 * <em>which book</em> a given year of copying put on a given shelf.
 *
 * <p><b>Empty means the act produced no object this world can name</b> — a save written before copies
 * were objects, a scope shipped no object register, or the live clock, which does not name one yet.
 * None of the three is a copy that failed. Those events go on counting — they are acts that happened
 * (§1.9) — and a shelf folded over the log counts them exactly because no record stands in for them.
 */
public record CopyEvent(WorkId work, SiteId site, int year, Optional<FigureId> scribe,
		Optional<ArtifactId> object) {
	/**
	 * <b>One layout, with the object optional, rather than a current shape and a frozen old one.</b>
	 * Absent is not only what a save written before copies were objects looks like — it is a live
	 * state this build still writes, for an act by a scope that had no register to name what it made.
	 * So there is one shape that expresses both, every reader already handles it, and an event does
	 * not have to be told which era it came from to be encoded.
	 */
	public static final Codec<CopyEvent> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			SimIdCodecs.WORK.fieldOf("work").forGetter(CopyEvent::work),
			SimIdCodecs.SITE.fieldOf("site").forGetter(CopyEvent::site),
			Codec.INT.fieldOf("year").forGetter(CopyEvent::year),
			SimIdCodecs.FIGURE.optionalFieldOf("scribe").forGetter(CopyEvent::scribe),
			SimIdCodecs.ARTIFACT.optionalFieldOf("object").forGetter(CopyEvent::object))
			.apply(instance, CopyEvent::new));

	public CopyEvent {
		Objects.requireNonNull(work, "work");
		Objects.requireNonNull(site, "site");
		Objects.requireNonNull(scribe, "scribe");
		Objects.requireNonNull(object, "object");
	}

	/**
	 * A copy made during generation: a year of a site's scribes, with nobody named, and the book it
	 * put on that site's shelf.
	 *
	 * <p>Anonymous because the annual pass has a site and not a person — the per-site step's whole
	 * vocabulary is "this place copied one" (§A4 stage 6). Naming one of the site's figures would be
	 * inventing a provenance fact the pass did not produce. The <em>object</em> is not an invention
	 * of the same kind: the pass really did make a book, and this is which one.
	 */
	public static CopyEvent atSite(WorkId work, SiteId site, int year, ArtifactId object) {
		return new CopyEvent(work, site, year, Optional.empty(),
				Optional.of(Objects.requireNonNull(object, "object")));
	}

	/**
	 * The same act by a pass that cannot name what it made — a scope shipped no object register, the
	 * way a scope shipped no title sets writes untitled works (§2.2).
	 *
	 * <p><b>An unnamed object is not a state this system has</b> (Artifacts §1.0.1), so the answer is
	 * no object rather than a nameless one: the act is logged, the copy count and the fame query are
	 * unaffected, and a shelf counts the event because nothing stands in for it. That is the same
	 * shape a save written before copies were objects reads as, and deliberately — there is one
	 * "this act produced nothing the world can name" and every reader already handles it.
	 */
	public static CopyEvent atSite(WorkId work, SiteId site, int year) {
		return unrecorded(work, site, year, Optional.empty());
	}

	/** A copy made during play, stamped with the scribe who made it (§2.4). */
	public static CopyEvent byScribe(WorkId work, SiteId site, int year, FigureId scribe,
			ArtifactId object) {
		return new CopyEvent(work, site, year, Optional.of(Objects.requireNonNull(scribe, "scribe")),
				Optional.of(Objects.requireNonNull(object, "object")));
	}

	/**
	 * The same act by a live path that has not named what it made — see {@link ScribeCopy}, which is
	 * where the live clock's half of Artifacts §8.1 is still open.
	 */
	public static CopyEvent byScribe(WorkId work, SiteId site, int year, FigureId scribe) {
		return unrecorded(work, site, year,
				Optional.of(Objects.requireNonNull(scribe, "scribe")));
	}

	/** An act whose book this world has nothing to name — see the two factories above. */
	private static CopyEvent unrecorded(WorkId work, SiteId site, int year,
			Optional<FigureId> scribe) {
		return new CopyEvent(work, site, year, scribe, Optional.empty());
	}

	@Override
	public String toString() {
		return "CopyEvent[" + work.display() + " at " + site.display() + ", year " + year
				+ scribe.map(hand -> ", by " + hand.display()).orElse("")
				+ object.map(made -> ", as " + made.display()).orElse("") + "]";
	}
}
