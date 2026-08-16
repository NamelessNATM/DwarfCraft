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
	 * <p><b>The live clock's number, and nothing on this interface reads it (D8b).</b> §2.4 gives the
	 * two clocks different budgets: play diffs what a place wants against what is physically present
	 * and issues an order, and that diff is the only thing a desired count is an input to. Generation
	 * scales its attempts off what the destination already holds ({@link #copyBudget}) and consults no
	 * desired count at all — a generation pass that refused a draw here would be the live census's
	 * rule running on the clock that does not have it, which is what it used to be.
	 *
	 * <p>It is declared here rather than beside a census that does not exist yet because this is where
	 * the seam that will ask for it lives, and one number in one place is the whole of §2.4's claim
	 * about it. {@code CopyIsNotAMintTest} holds both halves: declared once, and read by nothing on
	 * the generation path.
	 *
	 * <p>Two rather than one because one is what writing it implies, and a library that wanted only
	 * what already existed would never copy anything.
	 */
	int DESIRED_COPIES = 2;

	/**
	 * The most attempts a place's scribes get in one pass, however large its collection (§2.4).
	 *
	 * <p>Without it the feedback below has no fixed point: a collection that grows because it is
	 * large would keep growing faster, and the three-hundredth year of a catch-up would cost
	 * arbitrarily more than the first. Twenty is where a great library stops accelerating and starts
	 * merely being great.
	 */
	int COPY_BUDGET_CAP = 20;

	/** How much of a collection buys one more attempt a pass. */
	int HOLDINGS_PER_ATTEMPT = 3;

	/** Which works {@code site} holds and could copy. Empty for a site with no books in it. */
	Collection<WorkId> held(SiteId site);

	/**
	 * How many copies {@code site}'s scribes may attempt in one pass (§2.4).
	 *
	 * <p><b>A function of what the destination already holds, and of nothing else.</b> That is the
	 * whole of it: a place with more books gets more attempts, each attempt that lands adds to what
	 * it holds, and so <b>a great library becomes great from one line with no special case</b> while
	 * a new one starts slow. Collections diverge because the rule feeds back on itself, not because
	 * anything ranks places or marks one of them important.
	 *
	 * <p><b>The destination, not the source.</b> Reading the source's collection instead — how much
	 * the place being copied *from* has — is the same arithmetic and the opposite behaviour: it would
	 * make a rich library's works spread everywhere while its own shelves grew at everyone else's
	 * rate, and the flat spread that produces looks close enough to this to survive a casual reading.
	 * There is no source here at all, which is the cheapest way to keep them apart.
	 *
	 * <p>Over {@link #held}, the set of work ids §2.4 says a library is, rather than over
	 * {@link #volumes} — the size of a collection is how much of the world's literature is in it and
	 * not how many books are on the shelf, so a place with four copies of one work is a small
	 * library. It is also the cheap one: a probe rather than a fold over three centuries of events,
	 * asked once per site per pass.
	 *
	 * <p>This is the whole of the generation clock's budget, and {@link #DESIRED_COPIES} is not part
	 * of it: §2.4 says nothing on this path consults a desired count, so how many draws a place gets
	 * is the only bound on how much a year of its scribes produces.
	 *
	 * <p><b>Over the set even though a copy of a work already held does not grow it.</b> Since D8b
	 * dropped the refusal, most attempts land on something the place has — the budget therefore reads
	 * the region's own output rather than the shelf, and a place's attempts stop climbing once it
	 * knows everything written near it. That is DF's budget, which is also over the deduped set; what
	 * makes it diverge there is acquiring titles held elsewhere, and that is a site network we do not
	 * have rather than a different arithmetic here.
	 */
	default int copyBudget(SiteId site) {
		return Math.min(COPY_BUDGET_CAP, held(site).size() / HOLDINGS_PER_ATTEMPT + 1);
	}

	/**
	 * A work for {@code site}'s scribes to copy, drawn at random, or nothing if this scope has no
	 * literature yet (§2.4).
	 *
	 * <p><b>The stage decides that a year of copying happened; this decides what got copied.</b> Same
	 * split as {@link #compose} — a per-site step has a place and a year and no opinion about
	 * literature.
	 *
	 * <p><b>The draw is never refused (D8b).</b> §2.4's generation budget consults no desired count,
	 * so there is no per-work target to be short of and a place that already holds something copies it
	 * again. A refusal here was the live clock's census rule — diff what is wanted against what is
	 * present — running on the clock that does not have one, and its cost was that every place
	 * saturated at everything its region had ever written and then stopped.
	 *
	 * <p>The draw is over everything the scope has written, not over what the place holds, which is
	 * how a work reaches a second building: a library can draw something it has no copy of. Nothing
	 * models the courier that brought it, for the same reason nothing models which site a given author
	 * was sitting in (§2.4) — the acquisition is the fact, and the journey is not simulated.
	 *
	 * <p>One draw, whatever the library holds, so a year of a site's copying costs the same in the
	 * three-hundredth year as in the first.
	 */
	Optional<WorkId> wanted(SiteId site, RandomSource random);

	/**
	 * {@code author} composes something new at {@code site} in {@code year}, held there from then on
	 * (§2.4).
	 *
	 * <p><b>The author is named by the caller, not chosen here.</b> What bounds how many works a
	 * world produces is who is eligible to write one (§2.4) — these records have no prune path — so
	 * the bound has to be applied before a work exists, which means whoever is subject to it has to
	 * be settled before this call. A library that picked its own author could only ever be bounded by
	 * discarding what it had already made.
	 *
	 * <p>{@code practice} is how many works this author has composed before, which is what the
	 * judgement rolls against (§2.6). It is a quality input and not a gate: nothing here or above
	 * refuses an author for having written enough.
	 *
	 * <p>Returns the composed record rather than its id, because composition settles the content and
	 * the physical object together (§2.4) and the page count is what binds the one into the other —
	 * a caller wanting the volumes passes what it gets back to {@link Volumes#bind}. They are
	 * derived there and stored nowhere, for the same reason copy count is a query: two answers to
	 * how many volumes a work has would eventually disagree.
	 *
	 * @return the new work, or empty if this scope cannot name another one, or if the author has no
	 *         knowledge record and §2.4's composer therefore refuses them outright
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
	 * How many copies of {@code work} are at {@code site} — the number the live clock's census will
	 * diff against {@link #DESIRED_COPIES}. The same fold as {@link #copies} over a narrower slice of
	 * the same log.
	 */
	int copies(WorkId work, SiteId site);

	/**
	 * How many books {@code site} holds, counting every copy of every work — the region-scoped
	 * {@link SiteShelf}, and the same fold {@link SiteLibrary#volumes} takes over the world's ledgers
	 * once this pass is committed.
	 *
	 * <p>Derived from the two questions above rather than declared beside them, so an implementation
	 * that answers what a place holds cannot answer a different number for how much of it there is.
	 */
	default int volumes(SiteId site) {
		int total = 0;

		for (WorkId work : held(site)) {
			total += copies(work, site);
		}

		return total;
	}

	/**
	 * How many books {@code site} held by the end of {@code asOfYear} — the {@link SiteShelf} the
	 * worldgen mint asks, and the same fold {@link #volumes(SiteId)} takes, stopped at a year.
	 *
	 * <p>Over the logs rather than over the holdings map, because the map is a running total and a
	 * running total has no past: it says what a place holds now, and the mint's question is what a
	 * place had when somebody there finished writing something. The two logs already carry the year,
	 * which is why nothing has to be stored to answer this.
	 *
	 * <p><b>The year the work was composed is included, and that is what makes the count meaningful
	 * rather than trivially zero.</b> Composing puts the first copy on the shelf (§2.1), so a place
	 * whose whole literature is the manuscript just finished answers one — which is the mint's "more
	 * than this one book" test, and the state of every quiet site's first work.
	 */
	default int volumes(SiteId site, int asOfYear) {
		Objects.requireNonNull(site, "site");

		int total = 0;

		for (CompositionEvent event : compositions()) {
			if (event.site().equals(site) && event.year() <= asOfYear) {
				total++;
			}
		}

		for (CopyEvent event : copyEvents()) {
			if (event.site().equals(site) && event.year() <= asOfYear) {
				total++;
			}
		}

		return total;
	}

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
