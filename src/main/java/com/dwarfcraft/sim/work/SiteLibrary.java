package com.dwarfcraft.sim.work;

import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.id.WorkId;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * What books are at a place, asked of that place's own history and of nothing else (§2.4).
 *
 * <p><b>A library stores ids, not items — and this one stores nothing at all.</b> §2.4 says a
 * building holds a list of copied-work ids while the works live in the global ledger; the list
 * itself turns out not to need storing either, because the two facts it would be built from are
 * already written down elsewhere and permanently: a work record says where it was composed, and a
 * copy event says where a copy was made. A shelf list beside them would be a third answer to a
 * question the first two settle, and it would be the one that went stale when a region was dropped
 * and re-derived.
 *
 * <p><b>This is what keeps the clean-region rule (§S6.3) true for the bulk of books.</b> Realising a
 * ruin asks this, gets ids, and points a container at a loot table. Nothing about the ruin is
 * written into region state, so the region stays clean, and a region dropped and re-derived asks the
 * same question of the same global records and gets the same answer.
 *
 * <p>Both halves count. A work composed here is on the shelf because writing it put the first copy
 * there (§2.1), and every copy event at this site adds one — so the number a place holds is the same
 * fold the world's copy count is, taken over a narrower slice of the same log. That is why nothing
 * here can disagree with {@link CopyLedger#copies}: it is the same events.
 *
 * <p><b>The first copy is an object, and objects move.</b> Where a work was composed is provenance
 * and is true forever; whether the book that composing it produced is still <em>there</em> is the
 * location slot's to say (§2.4), and the two stopped agreeing the moment the mint could hand a
 * manuscript to its author. So the composed-here half is folded over {@link Originals} rather than
 * counted flat: a tracked work counts at the place its slot names and at no other, and only an
 * untracked one — a book written during play, which no proxy locates — is counted where it was
 * written. A site's holdings and where its books are cannot disagree, because they are one answer.
 *
 * <p>Cheap to build: it wraps already-loaded ledgers. Callers make one per use rather than
 * holding it across ticks. Server thread only, and never loads a region — a site id is a key into
 * resident records rather than a place to go looking (§S2.3).
 */
public final class SiteLibrary {
	private final ContentLedger content;
	private final CopyLedger copies;
	private final Originals originals;

	/**
	 * {@code originals} is not optional and has no default. A shelf built without one would be a
	 * second answer to where a place's books are, arrived at by ignoring the only record of it — which
	 * is exactly the disagreement this class folds away.
	 */
	public SiteLibrary(ContentLedger content, CopyLedger copies, Originals originals) {
		this.content = Objects.requireNonNull(content, "content");
		this.copies = Objects.requireNonNull(copies, "copies");
		this.originals = Objects.requireNonNull(originals, "originals");
	}

	/**
	 * Which works are at {@code site} and how many of each, ordered by work id.
	 *
	 * <p>Ordered so that two realisations of one ruin draw the same book. The iteration order of a
	 * map built by folding two logs is an implementation accident that changes across a reload, and a
	 * seeded draw over it would quietly stop being reproducible — which is the one property §S6.3
	 * asks a re-derived region to keep.
	 *
	 * <p>A place that wrote nothing and copied nothing holds nothing. So does a place the world has
	 * never heard of; both are an empty map, and no caller has ever needed to tell them apart.
	 */
	public Map<WorkId, Integer> holdings(SiteId site) {
		Objects.requireNonNull(site, "site");

		Map<WorkId, Integer> shelf = new LinkedHashMap<>();

		// Composed here, so the first copy started here: writing it is what put a book on this shelf,
		// and it is the copy every count in §2.1 starts from. No event records it, deliberately — a
		// composition that also logged a copy would make every work born already wanted.
		//
		// Only while nothing tracks the object. A work with a locatable proxy is counted from its
		// slot below and from nowhere else, so a manuscript its author walked off with leaves this
		// shelf the moment the slot says so, and it leaves it here rather than at every reader that
		// remembered to ask.
		for (WorkId work : content.composedAt(site)) {
			if (!originals.isLocatable(work)) {
				shelf.merge(work, 1, Integer::sum);
			}
		}

		// And the first copy of everything whose slot names this place, whether or not it was written
		// here: a book that arrived — carried by a scholar who settled, left by one who died — is on
		// this shelf, and it is on no other.
		for (WorkId work : originals.at(site)) {
			// Against the record, for the same reason the copy fold is: an operator removing a work
			// empties every copy of it at once (§2.7), including the one an artifact proxies.
			if (content.isRecorded(work)) {
				shelf.merge(work, 1, Integer::sum);
			}
		}

		for (CopyEvent event : copies.copiesAt(site)) {
			if (event.object().isPresent()) {
				// The book this act made is an object with a record, and the loop above counted it
				// from that record's slot (Artifacts §8.1). Counting the event as well would shelve
				// every copy twice — and worse, it would go on counting one that has since moved to
				// another library or burned, because an act that happened is never retracted.
				continue;
			}

			// An act from a save written before copies were objects. Nothing stands in for it, so
			// the event is still the only evidence the book exists and is still what counts it.

			// Against the record rather than against the event: an operator removing a work removes it
			// from every copy at once (§2.7), and the copies it had already spread are exactly the
			// ones a shelf is folded out of. The events stay — they are acts that happened and are
			// never pruned (§1.9) — and the fold stops counting them, which is the same distinction
			// the copy count makes when it answers zero for a work the ledger does not hold.
			if (content.isRecorded(event.work())) {
				shelf.merge(event.work(), 1, Integer::sum);
			}
		}

		return sortedByWork(shelf);
	}

	/** How many copies of {@code work} are at {@code site}. Zero for a book that never came here. */
	public int held(WorkId work, SiteId site) {
		Objects.requireNonNull(work, "work");
		return holdings(site).getOrDefault(work, 0);
	}

	/** How many books are at {@code site} altogether, counting every copy of every work. */
	public int volumes(SiteId site) {
		int total = 0;

		for (int count : holdings(site).values()) {
			total += count;
		}

		return total;
	}

	/** {@link Map#copyOf} is not used: it is unordered, and the order is the point. */
	private static Map<WorkId, Integer> sortedByWork(Map<WorkId, Integer> shelf) {
		List<WorkId> works = new ArrayList<>(shelf.keySet());
		works.sort(Comparator.comparing(WorkId::uuid));

		Map<WorkId, Integer> ordered = new LinkedHashMap<>(works.size());

		for (WorkId work : works) {
			ordered.put(work, shelf.get(work));
		}

		return Collections.unmodifiableMap(ordered);
	}
}
