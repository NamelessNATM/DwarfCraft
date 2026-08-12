package com.dwarfcraft.sim.work;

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
 * cannot tell an original from a copy because there is nothing on it that would say.
 */
public record CopyEvent(WorkId work, SiteId site, int year, Optional<FigureId> scribe) {
	public static final Codec<CopyEvent> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			SimIdCodecs.WORK.fieldOf("work").forGetter(CopyEvent::work),
			SimIdCodecs.SITE.fieldOf("site").forGetter(CopyEvent::site),
			Codec.INT.fieldOf("year").forGetter(CopyEvent::year),
			SimIdCodecs.FIGURE.optionalFieldOf("scribe").forGetter(CopyEvent::scribe))
			.apply(instance, CopyEvent::new));

	public CopyEvent {
		Objects.requireNonNull(work, "work");
		Objects.requireNonNull(site, "site");
		Objects.requireNonNull(scribe, "scribe");
	}

	/**
	 * A copy made during generation: a year of a site's scribes, with nobody named.
	 *
	 * <p>Anonymous because the annual pass has a site and not a person — the per-site step's whole
	 * vocabulary is "this place copied one" (§A4 stage 6). Naming one of the site's figures would be
	 * inventing a provenance fact the pass did not produce.
	 */
	public static CopyEvent atSite(WorkId work, SiteId site, int year) {
		return new CopyEvent(work, site, year, Optional.empty());
	}

	/** A copy made during play, stamped with the scribe who made it (§2.4). */
	public static CopyEvent byScribe(WorkId work, SiteId site, int year, FigureId scribe) {
		return new CopyEvent(work, site, year, Optional.of(Objects.requireNonNull(scribe, "scribe")));
	}

	@Override
	public String toString() {
		return "CopyEvent[" + work.display() + " at " + site.display() + ", year " + year
				+ scribe.map(hand -> ", by " + hand.display()).orElse("") + "]";
	}
}
