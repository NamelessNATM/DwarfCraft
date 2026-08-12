package com.dwarfcraft.sim.work;

import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.id.WorkId;

import net.minecraft.util.RandomSource;

import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * What a site's scribes can do in a year (§S9.3, §A4 stage 6): write something, or copy something
 * they hold.
 *
 * <p><b>Copying is the fame mechanic.</b> Rarity and renown are read off how many copy events a
 * work has (§2.1) and off nothing else, so a work becomes famous by scribes wanting it year after
 * year rather than by a system setting a flag. That means the per-site step is where fame actually
 * comes from, and it is why this seam has a {@code copy} and no {@code setCopies}.
 *
 * <p>Like every other seam the stages use, the implementation owns the content: which work gets
 * written, what it is called, who wrote it. The stage owns only the decision that a year of a site's
 * scribes produced something.
 */
public interface Library {
	/**
	 * How many copies of a work a place wants to have of it (§2.4). Two, and the same two for every
	 * library and every scribe there is.
	 *
	 * <p><b>Per place, not per world.</b> A site wanting two of everything it knows about is what
	 * spreads a work: the count a work reaches globally is the sum over the places that came to hold
	 * it, so a work known in five towns ends up in ten copies without anything counting to ten.
	 * That is the whole of "literature survives civilizational collapse" (§2.4) — no rule mentions
	 * collapse, and by the time one comes the copies are already in several buildings in several
	 * places.
	 *
	 * <p>Two rather than one because one is what writing it implies, and a library that wanted only
	 * what already existed would never copy anything.
	 */
	int DESIRED_COPIES = 2;

	/** Which works {@code site} holds and could copy. Empty for a site with no books in it. */
	Collection<WorkId> held(SiteId site);

	/** How many of each work a place here wants. {@link #DESIRED_COPIES} unless a test varies it. */
	int desiredCopies();

	/**
	 * A work {@code site} is short of, drawn at random, or nothing if it wants nothing this year
	 * (§2.4).
	 *
	 * <p><b>The stage decides that a year of copying happened; this decides what got copied.</b> Same
	 * split as {@link #compose} — a per-site step has a place and a year and no opinion about
	 * literature, and putting the desired count anywhere but here would be a second place that knew
	 * the number.
	 *
	 * <p>What a site is short of includes works it does not hold at all, which is how a work reaches
	 * a second building: a library that has heard of something it has no copy of wants one. Nothing
	 * models the courier that brought it, for the same reason nothing models which site a given
	 * author was sitting in (§2.4) — the acquisition is the fact, and the journey is not simulated.
	 *
	 * <p>One draw, whatever the library holds, so a year of a site's copying costs the same in the
	 * three-hundredth year as in the first. A draw that landed on something the site already has
	 * enough of is a year nobody copied anything, not a re-roll.
	 */
	Optional<WorkId> wanted(SiteId site, RandomSource random);

	/**
	 * {@code author} composes something new at {@code site} in {@code year}, held there from then on
	 * (§2.4).
	 *
	 * <p><b>The author is named by the caller, not chosen here.</b> The per-author cap is the only
	 * control on how many works a world produces (§2.4) — these records have no prune path — so it
	 * has to be applied before a work exists, which means whoever is subject to it has to be settled
	 * before this call. A library that picked its own author could only ever be capped by discarding
	 * what it had already made.
	 *
	 * <p>{@code practice} is how many works this author has composed before, which is what the
	 * judgement rolls against (§2.6). It is the same tally the cap is read from rather than a second
	 * count of the same thing.
	 *
	 * <p>Returns the composed record rather than its id, because composition settles the content and
	 * the physical object together (§2.4) and the page count is what binds the one into the other —
	 * a caller wanting the volumes passes what it gets back to {@link Volumes#bind}. They are
	 * derived there and stored nowhere, for the same reason copy count is a query: two answers to
	 * how many volumes a work has would eventually disagree.
	 *
	 * @return the new work, or empty if this scope cannot name another one
	 */
	Optional<WrittenContent> compose(FigureId author, int practice, SiteId site, int year,
			RandomSource random);

	/**
	 * One more copy of {@code work} is made at {@code site} in {@code year} (§2.4).
	 *
	 * <p>One, not a count: a year of one site's scribes is one book. A number here would let a
	 * single roll manufacture a library, and the copy count is the one number in the design that is
	 * supposed to mean something.
	 */
	void copy(WorkId work, SiteId site, int year);

	/** Every work this library knows of, as composed. For the commit stage and for legends. */
	List<WrittenContent> works();

	/**
	 * Every act of composition this library recorded, oldest first (§2.4).
	 *
	 * <p>Kept as events beside the works themselves because they answer a different question: the
	 * works say what exists, and these say who wrote what and when. It is the same reason copying
	 * emits an event rather than incrementing a field — a log can be asked things a snapshot cannot,
	 * and neither can drift from the other because only one of them is the record.
	 */
	List<CompositionEvent> compositions();

	/**
	 * How many copies of {@code work} exist: the one that writing it implies plus one per copy
	 * event. A query, never a stored count (§2.1). Zero for a work nobody here has heard of.
	 */
	int copies(WorkId work);

	/**
	 * How many copies of {@code work} are at {@code site} — the number {@link #desiredCopies} is the
	 * target for. The same fold as {@link #copies} over a narrower slice of the same log.
	 */
	int copies(WorkId work, SiteId site);

	/**
	 * Every act of copying this library recorded, oldest first (§2.4).
	 *
	 * <p>This is the log the count is a query over, and it is what the commit stage carries into the
	 * world's own log — a region's copying is regional only until it is installed, and a pass whose
	 * events died with its buffer would leave every work it copied sitting at one copy forever.
	 */
	List<CopyEvent> copyEvents();

	/** A scope with no books and no scribes: a region whose sites have no libraries yet. */
	static Library none() {
		return new Library() {
			@Override
			public Collection<WorkId> held(SiteId site) {
				return List.of();
			}

			@Override
			public int desiredCopies() {
				return DESIRED_COPIES;
			}

			@Override
			public Optional<WorkId> wanted(SiteId site, RandomSource random) {
				return Optional.empty();
			}

			@Override
			public Optional<WrittenContent> compose(FigureId author, int practice, SiteId site,
					int year, RandomSource random) {
				return Optional.empty();
			}

			@Override
			public List<CompositionEvent> compositions() {
				return List.of();
			}

			@Override
			public void copy(WorkId work, SiteId site, int year) {
				throw new IllegalStateException("work " + work.display() + " was copied at "
						+ site.display() + " in a scope that holds no books");
			}

			@Override
			public List<WrittenContent> works() {
				return List.of();
			}

			@Override
			public int copies(WorkId work) {
				return 0;
			}

			@Override
			public int copies(WorkId work, SiteId site) {
				return 0;
			}

			@Override
			public List<CopyEvent> copyEvents() {
				return List.of();
			}
		};
	}

	/**
	 * One act of composition, as it happened (§2.4): who wrote what, where, and in which year.
	 *
	 * <p>The event and the record it names are separate on purpose. The work is permanent and global
	 * and outlives everyone in it (§2.1); the event is the pairing of author to work that §2.1 says
	 * provenance comes from, and it is what a legends record reads to say a century produced
	 * writers rather than merely writing.
	 *
	 * <p>The author is not optional here even though {@link WrittenContent#author()} is. An
	 * anonymous work is one whose author was never <em>recorded</em>; a composition with nobody
	 * composing it is not a thing that happened.
	 */
	record CompositionEvent(WorkId work, FigureId author, SiteId site, int year) {
		public CompositionEvent {
			Objects.requireNonNull(work, "work");
			Objects.requireNonNull(author, "author");
			Objects.requireNonNull(site, "site");
		}
	}
}
