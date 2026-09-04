package com.dwarfcraft.sim.worklist;

import com.dwarfcraft.sim.actor.ActorRoster;
import com.dwarfcraft.sim.birth.Conceptions;
import com.dwarfcraft.sim.birth.Midwife;
import com.dwarfcraft.sim.birth.Pregnancies;
import com.dwarfcraft.sim.ethics.Cultures;
import com.dwarfcraft.sim.figure.FigureBook;
import com.dwarfcraft.sim.figure.Liveness;
import com.dwarfcraft.sim.figure.Relations;
import com.dwarfcraft.sim.history.Chronicle;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.GovernmentId;
import com.dwarfcraft.sim.marriage.Betrothals;
import com.dwarfcraft.sim.office.Succession;
import com.dwarfcraft.sim.population.CivPopulations;
import com.dwarfcraft.sim.population.Settlements;
import com.dwarfcraft.sim.quota.ActorMint;
import com.dwarfcraft.sim.race.Races;
import com.dwarfcraft.sim.work.Library;
import com.dwarfcraft.sim.id.SiteId;

import java.util.Collection;
import java.util.List;
import java.util.Objects;

/**
 * What one run of the annual machine can see (§A1): the world for global scope, one region's own
 * figures and sites for region scope.
 *
 * <p><b>Scope affects work-list construction only.</b> This interface is where it stops. A stage
 * that steps {@code civ_actor} is handed the built list and never this, so it cannot ask where the
 * list came from and cannot behave differently in a caught-up century than in a lived one.
 *
 * <p>Every accessor defaults to empty, and that is what keeps §A3's "adding a list touches nothing
 * that already runs" true through the next entity type: a source that does not exist yet is a
 * default, not an implementation every caller has to grow. A scope declares the sources it actually
 * has; a list whose source it does not have comes out empty, which is the correct answer for a
 * region with no sites in it.
 *
 * <p>The durable actor state comes through here rather than through a producer's own handle to it,
 * because global and region scope read different rosters and the registry is one registry for both.
 */
public interface WorkListScope {
	/** What this scope is, for logs and error messages: {@code "global"}, {@code "region:3,-2"}. */
	String name();

	/** The figures this scope covers. Not the world's figures — the ones in scope. */
	default Collection<FigureId> figures() {
		return List.of();
	}

	/** The sites this scope covers. */
	default Collection<SiteId> sites() {
		return List.of();
	}

	/**
	 * The site governments this scope covers (§S3.5): the second kind of entity that declares
	 * offices, and the one the per-government step is over.
	 *
	 * <p>Separate from {@link #sites()} rather than derived from it, because a government is an
	 * entity of its own and not a field on the site it governs — a site with no government is an
	 * ordinary state, and a scope that derived one id from the other would invent a polity for every
	 * hamlet.
	 *
	 * <p>Empty in every shipped world today: {@link com.dwarfcraft.sim.site.GovernmentMint} derives
	 * a government at founding and no store commits one, so the list is built and stepped over
	 * nothing. That is §A4.1's declared-empty slot rather than an unfinished machine — the step
	 * exists now so that a government store, when it arrives, changes no ordering above it.
	 */
	default Collection<GovernmentId> governments() {
		return List.of();
	}

	/**
	 * What those sites are, beyond their ids: today, how many people each was founded to hold
	 * (§4.1). The site sweep's quota is capacity minus the people already tracked there, and the
	 * {@code site} list holds bare ids.
	 *
	 * <p>A scope with none answers zero for every place, which floors the quota at zero — so a tier
	 * that does not know how large its settlements are books nobody, rather than booking everybody.
	 */
	default Settlements settlements() {
		return Settlements.none();
	}

	/**
	 * How many people live in the pools each civilization owns (§S3.6.1): the second term of the
	 * dissolution predicate.
	 *
	 * <p>A scope with none answers zero for every civilization, which is what every tier answers
	 * today — no pass founds a civ-owned site, so no civilization owns a pool to count (§S3.5). The
	 * term is asked through a seam rather than folded away, so that the pass reads as §S3.6.1 reads
	 * and the day a settlement has an owner the change is an implementation and not a new conjunct.
	 */
	default CivPopulations populations() {
		return CivPopulations.none();
	}

	/** Who is an actor of what kind, as of now, for the figures above (§A3). */
	default ActorRoster actors() {
		return ActorRoster.EMPTY;
	}

	/**
	 * The people themselves, for the universal pass (§A7): who is alive, when they were born, and
	 * the one write that pass makes. Empty for a scope that only builds lists.
	 */
	default FigureBook book() {
		return FigureBook.empty();
	}

	/**
	 * Who this scope can say has died (§S3.6.1), by id.
	 *
	 * <p>Defaults to the book's own answer, so a tier that steps people needs no wiring and a tier
	 * that steps none says it knows of no deaths. The world tier overrides it with the figure ledger:
	 * it holds no people to iterate but it holds every record, and the question the dissolution
	 * predicate asks is about a king it never steps.
	 */
	default Liveness liveness() {
		return figure -> book().isDead(figure);
	}

	/**
	 * The peoples this scope was generated against (§S3.1), for the one stage that needs what a
	 * race declares rather than only which race a figure is: the natural-death check reads the age
	 * range a death year is drawn across (§A7.2).
	 *
	 * <p>A snapshot and not a loader, for the reason {@link com.dwarfcraft.sim.region.RegionTables}
	 * is one — a pass may run on a worker, and a reload must not swap a table underneath it.
	 * Defaults to empty, which is the honest answer for a scope built from no datapack at all.
	 */
	default Races races() {
		return Races.EMPTY;
	}

	/** What the sites in scope have written and can copy (§S9.3). */
	default Library library() {
		return Library.none();
	}

	/** Who knows whom, and the actor step's write surface for it (§A4 stage 8). */
	default Relations relations() {
		return Relations.none();
	}

	/**
	 * Where a match waits between the pass that made it and the pass that honours it (§3.1). The
	 * proposal step's write surface.
	 *
	 * <p>A scope with none schedules nothing, which is the honest answer for a tier that cannot carry
	 * a match past the end of its own pass — and is what every scope answered before marriage existed.
	 */
	default Betrothals betrothals() {
		return Betrothals.none();
	}

	/**
	 * Where a booked conception waits between the pass that drew it and the pass that honours it
	 * (§4.3). The site sweep's write surface.
	 *
	 * <p>A scope with none books nothing, which is the honest answer for a tier that cannot carry a
	 * booking past the end of its own pass — the same absence {@link #betrothals()} declares.
	 */
	default Conceptions conceptions() {
		return Conceptions.none();
	}

	/**
	 * Where a conception waits between the pass that made it and the pass that delivers it (§4.3).
	 * The conception step's write surface, and the birth step's read.
	 *
	 * <p>A scope with none conceives nothing, which is the honest answer for a tier that cannot carry
	 * a pregnancy past the end of its own pass — the same absence {@link #conceptions()} declares one
	 * hop earlier.
	 */
	default Pregnancies pregnancies() {
		return Pregnancies.none();
	}

	/**
	 * How this scope delivers a child it owes (§5). A scope that cannot answers that nobody was born,
	 * which is the same shape {@link #actorMint()} uses for the tier that cannot recruit.
	 */
	default Midwife midwife() {
		return Midwife.none();
	}

	/** The cultural tier of the ethics chain, and how it drifts (§E3). */
	default Cultures cultures() {
		return Cultures.none();
	}

	/**
	 * World-scale state, read by year and written as spans (§A8). The same history at both scopes: a
	 * region catching up at year 40 holds the world's spans and asks them about year 40, which is
	 * what lets it resolve rulers, wars and civilizations as they stood then while global history
	 * sits at 300.
	 *
	 * <p>A handle rather than the value, for the same reason every other accessor here is one: a pass
	 * that resolves a succession has to be able to say so, and a value captured when the scope was
	 * built would show year 400 what year 1 was told.
	 */
	default Chronicle history() {
		return Chronicle.none();
	}

	/**
	 * The entities that declare offices, and what the succession pass needs to step one (§60.2).
	 *
	 * <p>A scope with none steps nobody's offices, which is what every scope answered before the
	 * seat layer existed — the same absence {@link #betrothals()} declares one system over.
	 */
	default Succession succession() {
		return Succession.none();
	}

	/**
	 * How this scope recruits an actor it is short of (§A6.3). A scope that cannot recruit answers
	 * that nobody was available, which is also what an exhausted region answers.
	 */
	default ActorMint actorMint() {
		return ActorMint.none();
	}

	/**
	 * A scope over a book of people: {@link #figures()} is everyone in it, and the universal pass
	 * has somebody to step. What a region's catch-up hands the machine.
	 */
	static WorkListScope of(String name, FigureBook book, Collection<SiteId> sites,
			ActorRoster actors) {
		return of(name, book, sites, actors, Races.EMPTY);
	}

	/** The same, over a known table of peoples — what the universal pass reads ranges from. */
	static WorkListScope of(String name, FigureBook book, Collection<SiteId> sites,
			ActorRoster actors, Races races) {
		Objects.requireNonNull(book, "book");
		Objects.requireNonNull(races, "races");
		WorkListScope lists = of(name, book.figures(), sites, actors);

		return new WorkListScope() {
			@Override
			public String name() {
				return lists.name();
			}

			@Override
			public Collection<FigureId> figures() {
				return lists.figures();
			}

			@Override
			public Collection<SiteId> sites() {
				return lists.sites();
			}

			@Override
			public ActorRoster actors() {
				return lists.actors();
			}

			@Override
			public FigureBook book() {
				return book;
			}

			@Override
			public Races races() {
				return races;
			}

			@Override
			public String toString() {
				return lists.toString();
			}
		};
	}

	/** A scope over exactly what it is handed, with nobody in it to step. */
	static WorkListScope of(String name, Collection<FigureId> figures, Collection<SiteId> sites,
			ActorRoster actors) {
		Objects.requireNonNull(name, "name");
		List<FigureId> scopedFigures = List.copyOf(figures);
		List<SiteId> scopedSites = List.copyOf(sites);
		Objects.requireNonNull(actors, "actors");

		return new WorkListScope() {
			@Override
			public String name() {
				return name;
			}

			@Override
			public Collection<FigureId> figures() {
				return scopedFigures;
			}

			@Override
			public Collection<SiteId> sites() {
				return scopedSites;
			}

			@Override
			public ActorRoster actors() {
				return actors;
			}

			@Override
			public String toString() {
				return "WorkListScope[" + name + "]";
			}
		};
	}
}
