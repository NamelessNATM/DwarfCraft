package com.dwarfcraft.sim.loot;

import com.dwarfcraft.sim.artifact.ArtifactLedger;
import com.dwarfcraft.sim.artifact.ArtifactRecord;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.id.WorkId;
import com.dwarfcraft.sim.work.ContentLedger;
import com.dwarfcraft.sim.work.CopyLedger;
import com.dwarfcraft.sim.work.SiteLibrary;
import com.dwarfcraft.sim.work.Volumes;
import com.dwarfcraft.sim.work.WorkCarrier;
import com.dwarfcraft.sim.work.WorkLength;
import com.dwarfcraft.sim.work.WrittenContent;

import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * §2.4's distribution table, as the two calls a realisation makes.
 *
 * <p>The table splits books by whether anything can be asked where they are:
 *
 * <table>
 *   <tr><th>Object</th><th>How it reaches the world</th><th>Persisted</th></tr>
 *   <tr><td>Proxied originals</td><td>{@link #originals}, positioned at realisation</td>
 *       <td>existence, in the global ledger; placement derived</td></tr>
 *   <tr><td>Ordinary copies</td><td>{@link #copy}, through a site-seeded loot table</td>
 *       <td>nothing — re-derives from seed</td></tr>
 * </table>
 *
 * <p><b>Neither route writes anything.</b> Both are folds over records that already exist, which is
 * what lets an unopened chest leave its region clean (§S6.3): realisation reads, points a container
 * at a table, and stores no shelf, no manifest and no item. A region dropped and re-derived asks the
 * same questions of the same resident ledgers and gets the same answers, because the ledgers are
 * global and the draw is seeded from the container's own position (§S5.1).
 *
 * <p><b>Nothing here builds an item.</b> These hand back {@link WorkCarrier}s — which works, which
 * pages — and the projection into a vanilla book is
 * {@link com.dwarfcraft.sim.work.BookProjection}'s, at the moment something needs an object to hold.
 * That keeps the carrier the authority and the item a view of it (§2.1), and it is why this class
 * compiles without a world.
 *
 * <p>Cheap to build: it wraps already-loaded ledgers. Server thread only.
 */
public final class SiteBooks {
	private final SiteLibrary shelf;
	private final ContentLedger content;
	private final ArtifactLedger artifacts;
	private final WorkLength lengths;

	public SiteBooks(ContentLedger content, CopyLedger copies, ArtifactLedger artifacts,
			WorkLength lengths) {
		this.content = Objects.requireNonNull(content, "content");
		this.artifacts = Objects.requireNonNull(artifacts, "artifacts");
		this.lengths = Objects.requireNonNull(lengths, "lengths");
		// The shelf reads the same slots this class does, through the ledger's own seam: what a chest
		// may hold and what lies in the room are one question (§2.4), and a shelf built here without
		// the slots would be a second answer to it.
		this.shelf = new SiteLibrary(content, Objects.requireNonNull(copies, "copies"),
				this.artifacts.originals());
	}

	/**
	 * The originals a realisation of {@code site} has to place, in a stable order (§2.4).
	 *
	 * <p>Pre-placed at composition and positioned here: the pass that wrote the work minted the
	 * proxy, and the ledger has said the object exists ever since. Where in the ruin each one goes is
	 * the realisation's to decide from its own seed — this says which, not where, because a position
	 * decided here would be one the ledger then had to keep.
	 *
	 * <p><b>Which books those are is the ledger's slot, not the works' birthplaces.</b> A manuscript
	 * its author carried off is somewhere else and is not laid out here, and asking where books
	 * <em>are</em> is the only way to get that right (§2.4).
	 *
	 * <p>Empty for almost every place, and that is the design rather than a gap. Only worldgen
	 * composition mints proxies, so a site whose literature is ordinary has no originals to lay out
	 * and its whole shelf arrives through {@link #copy}.
	 */
	public List<WorkCarrier> originals(SiteId site) {
		List<WorkCarrier> carriers = new ArrayList<>();

		for (ArtifactRecord original : artifacts.originalsAt(site)) {
			// Texts only. A named thing shelved here is not a book and has no carrier to lay out.
			original.item().carried().ifPresent(carriers::add);
		}

		return List.copyOf(carriers);
	}

	/**
	 * One ordinary copy for a container at {@code site}, drawn with {@code random}, or nothing if
	 * this place has no book to give (§2.4).
	 *
	 * <p><b>Weighted by what the place actually holds.</b> A work three of whose copies are on this
	 * shelf is three times as likely to be the one in the chest as a work with one, so the copying a
	 * civilization did over three centuries is what a ruin's contents read like — no rarity flag, no
	 * curated table, the same events the fame count folds (§2.1).
	 *
	 * <p><b>The original is not in the draw.</b> A work whose original is shelved here has one of its
	 * copies accounted for by {@link #originals}, and letting a chest roll it too would put the same
	 * locatable object in two places — which is exactly the ambiguity a proxy exists to prevent. A
	 * site holding <em>only</em> the original gives a chest nothing, and that is right: the book is
	 * already in the room. A work written here whose original has since left is not deducted, because
	 * there is no original in the room for a chest to collide with.
	 *
	 * <p><b>Which volume is part of the draw.</b> A long work is several numbered volumes, and a
	 * chest holds one of them rather than the set — volume two of three in a ruin, with nobody alive
	 * who knows where the others went, falls out of drawing uniformly here rather than out of a rule
	 * about incomplete sets.
	 */
	public Optional<WorkCarrier> copy(SiteId site, RandomSource random) {
		Objects.requireNonNull(site, "site");
		Objects.requireNonNull(random, "random");

		return draw(available(site), random).flatMap(work -> volume(work, random));
	}

	/**
	 * What a chest here may hold: the shelf, less the copy each original <em>lying here</em> accounts
	 * for — the same slot {@link #originals} reads, so the two cannot disagree about which book is
	 * already in the room.
	 *
	 * <p>An original that arrived from elsewhere is on this shelf too — the shelf is folded over the
	 * same slots — and deducts itself for the same reason the home-grown one does: it is in the room,
	 * so a chest here must not roll it as well.
	 *
	 * <p>{@code computeIfPresent} rather than a plain decrement, because the one case where an
	 * original lies here and the shelf does not count it is a work an operator removed (§2.7): the
	 * proxy stays, the record is gone, and there is nothing to deduct from.
	 *
	 * <p>Zero-count works are dropped rather than kept at zero, so the draw never has to know that
	 * some of its candidates cannot be chosen.
	 */
	private Map<WorkId, Integer> available(SiteId site) {
		Map<WorkId, Integer> shelved = new LinkedHashMap<>(shelf.holdings(site));

		for (ArtifactRecord original : artifacts.originalsAt(site)) {
			original.proxies().ifPresent(work -> shelved.computeIfPresent(work,
					(shelved_, held) -> held > 1 ? held - 1 : null));
		}

		return shelved;
	}

	/**
	 * One work out of a weighted shelf. A single pass over the counts rather than a table built and
	 * thrown away, because this runs while a player is opening a chest.
	 */
	private static Optional<WorkId> draw(Map<WorkId, Integer> shelf, RandomSource random) {
		int total = 0;

		for (int held : shelf.values()) {
			total += held;
		}

		if (total < 1) {
			return Optional.empty();
		}

		int cursor = random.nextInt(total);

		for (Map.Entry<WorkId, Integer> entry : shelf.entrySet()) {
			cursor -= entry.getValue();

			if (cursor < 0) {
				return Optional.of(entry.getKey());
			}
		}

		throw new IllegalStateException("a weighted draw over " + total + " books fell off the end "
				+ "of a shelf of " + shelf.size() + " works; the counts changed under the draw");
	}

	/**
	 * One volume of {@code work}, or nothing if the ledger cannot say how long it is.
	 *
	 * <p>An unresolvable work is a shelf entry pointing at a record the world does not hold, which
	 * the ledgers refuse to create and no committed pass can produce. It answers with silence here
	 * rather than with a book of guessed length, for the same reason every other resolve does
	 * (§S2.3) — a chest short one book is a smaller lie than a book claiming pages nobody wrote.
	 */
	private Optional<WorkCarrier> volume(WorkId work, RandomSource random) {
		Optional<WrittenContent> record = content.resolve(work);

		if (record.isEmpty()) {
			return Optional.empty();
		}

		List<WorkCarrier> volumes = Volumes.bind(work, lengths.pages(work));
		return Optional.of(volumes.get(random.nextInt(volumes.size())));
	}
}
