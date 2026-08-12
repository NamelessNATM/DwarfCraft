package com.dwarfcraft.sim.worklist;

import com.dwarfcraft.sim.actor.ActorRoster;
import com.dwarfcraft.sim.ethics.Cultures;
import com.dwarfcraft.sim.figure.FigureBook;
import com.dwarfcraft.sim.figure.Relations;
import com.dwarfcraft.sim.history.Chronicle;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.quota.ActorMint;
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

	/** What the sites in scope have written and can copy (§S9.3). */
	default Library library() {
		return Library.none();
	}

	/** Who knows whom, and the actor step's write surface for it (§A4 stage 8). */
	default Relations relations() {
		return Relations.none();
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
		Objects.requireNonNull(book, "book");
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
