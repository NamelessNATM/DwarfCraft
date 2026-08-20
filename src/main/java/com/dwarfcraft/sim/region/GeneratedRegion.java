package com.dwarfcraft.sim.region;

import com.dwarfcraft.sim.actor.ActorRoster;
import com.dwarfcraft.sim.artifact.Displacement;
import com.dwarfcraft.sim.artifact.Proxied;
import com.dwarfcraft.sim.birth.Conception;
import com.dwarfcraft.sim.birth.Pregnancy;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.figure.Relationship;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.marriage.PendingMarriage;
import com.dwarfcraft.sim.work.CopyEvent;
import com.dwarfcraft.sim.work.WrittenContent;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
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
 *
 * <p><b>{@link #displacements} is what the pass's deaths did to those proxies</b> (§2.4). A move is
 * a rewritten slot and a dated row, and both are installed rather than derived: the holder of a
 * carried work is a draft in the buffer that produced this, and after the notability cut most of
 * them are not people any more. Worked out at install, a displacement would resolve its holder to
 * nothing and leave the book on somebody the world has no record of — so it is worked out where the
 * dead are still visible and travels as a fact.
 *
 * <p><b>{@link #bonds} is who the pass made into something to each other</b> (§A4 stage 8, §5.2).
 * Not filtered, and deliberately not checked against the notability cut: a link is a fact about two
 * ids, it costs two uuids and an int, and dropping the ones whose other end was culled would delete
 * exactly the descent that makes a lineage legible. A link naming somebody the ledger has no record
 * of resolves to an absence, which is a well-formed answer everywhere else in this world (§S2.3).
 *
 * <p><b>{@link #conceptions} is who the sweep booked a child for, and nothing has honoured</b>
 * (§4.3). It travels for the reason the matches do and one hop further: a booking is drained by the
 * pass after the one that made it, so one left in the buffer would be a child whose due year
 * arrives after the only copy of the promise has been discarded.
 *
 * <p><b>{@link #pregnancies} is who conceived and has not given birth</b> (§4.3). It travels for the
 * reason the bookings do and one hop further, and it is the one of these lists that carries
 * something irrecoverable: the father's genes as they stood at the conception. A region evicted
 * between the two hops loses nothing, because the snapshot left with the row.
 *
 * <p><b>{@link #promotions} is who the pass made an actor of, and of what kind</b> (§A3). It travels
 * for the reason the bonds do and one they cannot state: a category is not recomputable from a
 * figure's other fields — that is the whole of §A3 — so a standing left in the buffer is not a fact
 * the world can work out again, it is a fact the world no longer has. Every civilized region
 * promotes actors at founding, so a pass whose roster stayed behind installs a population of people
 * nobody knows are its monsters.
 *
 * <p><b>{@link #betrothals} is who the pass promised to whom, and has not married yet</b> (§3.1).
 * It travels for the reason the bonds do and a sharper one: a match is honoured by a later pass, so
 * one that stayed in the buffer would come due after the only copy of it had been discarded — a
 * marriage that silently never happens, which is the failure mode §3.1's whole design is a bet
 * against.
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
		List<Proxied> proxies,
		List<Displacement> displacements,
		List<Relationship> bonds,
		List<PendingMarriage> betrothals,
		List<Conception> conceptions,
		List<Pregnancy> pregnancies,
		ActorRoster promotions) {
	public GeneratedRegion {
		Objects.requireNonNull(pos, "pos");
		Objects.requireNonNull(id, "id");
		Objects.requireNonNull(simulatedTo, "simulatedTo");
		sites = List.copyOf(sites);
		figures = List.copyOf(figures);
		works = List.copyOf(works);
		copies = List.copyOf(copies);
		proxies = List.copyOf(proxies);
		displacements = List.copyOf(displacements);
		bonds = List.copyOf(bonds);
		betrothals = List.copyOf(betrothals);
		conceptions = List.copyOf(conceptions);
		pregnancies = List.copyOf(pregnancies);
		Objects.requireNonNull(promotions, "promotions");
	}

	/** A region whose pass promoted nobody. What every caller wrote before the roster drained. */
	public GeneratedRegion(RegionPos pos, RegionId id, boolean civilized, OptionalInt simulatedTo,
			List<SiteDraft> sites, List<PendingFigure> figures, List<WrittenContent> works,
			List<CopyEvent> copies, List<Proxied> proxies, List<Displacement> displacements,
			List<Relationship> bonds, List<PendingMarriage> betrothals,
			List<Conception> conceptions, List<Pregnancy> pregnancies) {
		this(pos, id, civilized, simulatedTo, sites, figures, works, copies, proxies, displacements,
				bonds, betrothals, conceptions, pregnancies, ActorRoster.EMPTY);
	}

	/** A region that produced no literature. Most of them, and every one this build generates. */
	public GeneratedRegion(RegionPos pos, RegionId id, boolean civilized, OptionalInt simulatedTo,
			List<SiteDraft> sites, List<PendingFigure> figures) {
		this(pos, id, civilized, simulatedTo, sites, figures, List.of(), List.of(), List.of(),
				List.of(), List.of(), List.of(), List.of(), List.of());
	}

	/** A region whose pass conceived nobody. What every caller wrote before the drains existed. */
	public GeneratedRegion(RegionPos pos, RegionId id, boolean civilized, OptionalInt simulatedTo,
			List<SiteDraft> sites, List<PendingFigure> figures, List<WrittenContent> works,
			List<CopyEvent> copies, List<Proxied> proxies, List<Relationship> bonds,
			List<PendingMarriage> betrothals, List<Conception> conceptions) {
		this(pos, id, civilized, simulatedTo, sites, figures, works, copies, proxies, List.of(),
				bonds, betrothals, conceptions, List.of());
	}

	/** A region that made no matches. What every caller wrote before the proposal step existed. */
	public GeneratedRegion(RegionPos pos, RegionId id, boolean civilized, OptionalInt simulatedTo,
			List<SiteDraft> sites, List<PendingFigure> figures, List<WrittenContent> works,
			List<CopyEvent> copies, List<Proxied> proxies, List<Relationship> bonds) {
		this(pos, id, civilized, simulatedTo, sites, figures, works, copies, proxies, List.of(),
				bonds, List.of(), List.of(), List.of());
	}

	/**
	 * A person this region's history produced, and the site whose headcount pays for them.
	 *
	 * <p>The origin travels with the draft because minting and debiting are one operation (§S3.4):
	 * a draft that arrived at the commit stage without saying who it comes out of would be a figure
	 * the commit stage could install for free.
	 *
	 * <p><b>Unless there is nothing to pay (§A6.5).</b> An absent origin is a beast: it came out of
	 * the wilds, it leaves no settlement, and there is no headcount for it to be subtracted from.
	 * That is the one case, it is stated as an absence rather than as a flag, and the commit stage
	 * branches on it — so a civilized figure that lost its origin cannot be installed for free, it
	 * is installed as a monster and shows up as one.
	 */
	public record PendingFigure(Provenance from, Optional<SiteId> origin, FigureDraft draft) {
		public PendingFigure {
			Objects.requireNonNull(from, "from");
			Objects.requireNonNull(origin, "origin");
			Objects.requireNonNull(draft, "draft");

			if (from.equals(Provenance.WILDS) == origin.isPresent()) {
				throw new IllegalStateException("figure " + draft.id().display() + " arrived as "
						+ from + " with origin " + origin + "; a beast comes out of no settlement and "
						+ "everybody else names one");
			}
		}

		/**
		 * Somebody who leaves a settlement, and the settlement that pays for them (§S3.4).
		 *
		 * <p>The provenance is inferred rather than asked for, so every call site that predates the
		 * birth door still says what it always said: a named site is a settlement somebody came out
		 * of, and an absent one is the wilds. Only a birth has to say so, because only a birth names
		 * a site it does not pay.
		 */
		public PendingFigure(Optional<SiteId> origin, FigureDraft draft) {
			this(origin.isPresent() ? Provenance.SETTLEMENT : Provenance.WILDS, origin, draft);
		}

		public PendingFigure(SiteId origin, FigureDraft draft) {
			this(Optional.of(Objects.requireNonNull(origin, "origin")), draft);
		}

		/** A beast. Nothing pays for it, because it was never anybody's neighbour (§A6.5). */
		public static PendingFigure outOfTheWilds(FigureDraft draft) {
			return new PendingFigure(Optional.empty(), draft);
		}

		/**
		 * A child, and the settlement they were born at (§5, §7.1). Nothing pays for them either —
		 * the site is where they live, not a headcount they leave.
		 */
		public static PendingFigure born(SiteId home, FigureDraft draft) {
			return new PendingFigure(Provenance.BIRTH,
					Optional.of(Objects.requireNonNull(home, "home")), draft);
		}
	}

	/**
	 * Where a person the pass produced came from, and therefore which door the commit stage puts them
	 * through (§S3.2, §A6.4, §7.1).
	 *
	 * <p><b>Three, because there are three doors and no more.</b> The site an entry names is not
	 * enough on its own to tell them apart: a settler and a newborn both name one, and only the
	 * settler's is a headcount to debit. Leaving the difference to be inferred would make a birth
	 * either pay a village for a child it never held, or be recorded as a monster.
	 */
	public enum Provenance {
		/** Drawn out of a site's generated population, which the commit stage debits (§S3.4). */
		SETTLEMENT,

		/** Roused out of the wilds. No settlement, no headcount, no home (§A6.5). */
		WILDS,

		/** Born to two people. Lives somewhere, costs nobody (§7.1). */
		BIRTH
	}
}
