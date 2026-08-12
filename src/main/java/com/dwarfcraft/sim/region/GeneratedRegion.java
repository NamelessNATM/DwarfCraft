package com.dwarfcraft.sim.region;

import com.dwarfcraft.sim.artifact.Proxied;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.work.CopyEvent;
import com.dwarfcraft.sim.work.WrittenContent;

import java.util.List;
import java.util.Objects;
import java.util.OptionalInt;

/**
 * What a worker produced for one region: the frozen output of a {@link RegionScratch}, and the only
 * thing the commit stage ever sees (§S4.5).
 *
 * <p>Immutable, so publishing it from a worker to the commit thread needs no lock beyond the
 * handover itself, and so a worker that kept a reference to its own buffer cannot change what is
 * about to be installed.
 *
 * <p>{@link #simulatedTo} is how far this pass carried the region's history, and is empty when the
 * pass ran no years at all. It is what advances the persisted baseline (§S6.4) on install, so a
 * region re-entered later resumes from it rather than from zero.
 *
 * <p>Nothing here is a record in the ledger's sense yet. These are candidates; they become sites
 * and figures when {@link RegionCommitter} installs them, which is where the population debit
 * happens (§S3.4) and where the notability filter drops the rest (§S7.4).
 *
 * <p><b>{@link #works} is the exception, and is not filtered.</b> Sites and figures are regional and
 * are subject to §S7.4's notability cut; a work is global, permanent and never culled (§2.1), and it
 * is the record that lets a book in an inventory still say what it is after everyone who made it has
 * been dropped. Cutting works to match the people who wrote them would delete exactly the provenance
 * tombstones exist to preserve — an unremembered author is a byline, not a reason to forget the
 * book.
 *
 * <p><b>{@link #copies} is what the pass's copying amounts to</b> (§2.4). Copy events are the whole
 * of the copy count (§2.1), so a pass whose events stayed in its buffer would install three
 * centuries of literature that nobody had ever wanted twice — every work at one copy, no fame, no
 * rarity, and nothing to say the difference had been lost. They are not filtered either: an event
 * about a work outlives the site it happened at, like the work itself.
 *
 * <p><b>{@link #proxies} is what makes those works findable, and only these ever exist</b> (§2.4).
 * A locatable proxy is minted by the pass that composed the work and by nothing else, so this list
 * is the whole population of the belief layer's bounded set — a region that composed nothing carries
 * none, and no other route into the world produces one. They are not filtered either, for the same
 * reason the works are not: the object outlives everyone who handled it.
 */
public record GeneratedRegion(
		RegionPos pos,
		RegionId id,
		boolean civilized,
		OptionalInt simulatedTo,
		List<SiteDraft> sites,
		List<PendingFigure> figures,
		List<WrittenContent> works,
		List<CopyEvent> copies,
		List<Proxied> proxies) {
	public GeneratedRegion {
		Objects.requireNonNull(pos, "pos");
		Objects.requireNonNull(id, "id");
		Objects.requireNonNull(simulatedTo, "simulatedTo");
		sites = List.copyOf(sites);
		figures = List.copyOf(figures);
		works = List.copyOf(works);
		copies = List.copyOf(copies);
		proxies = List.copyOf(proxies);
	}

	/** A region that produced no literature. Most of them, and every one this build generates. */
	public GeneratedRegion(RegionPos pos, RegionId id, boolean civilized, OptionalInt simulatedTo,
			List<SiteDraft> sites, List<PendingFigure> figures) {
		this(pos, id, civilized, simulatedTo, sites, figures, List.of(), List.of(), List.of());
	}

	/**
	 * A person this region's history produced, and the site whose headcount pays for them.
	 *
	 * <p>The origin travels with the draft because minting and debiting are one operation (§S3.4):
	 * a draft that arrived at the commit stage without saying who it comes out of would be a figure
	 * the commit stage could install for free.
	 */
	public record PendingFigure(SiteId origin, FigureDraft draft) {
		public PendingFigure {
			Objects.requireNonNull(origin, "origin");
			Objects.requireNonNull(draft, "draft");
		}
	}
}
