package com.dwarfcraft.sim.work;

import com.dwarfcraft.sim.event.Event;
import com.dwarfcraft.sim.event.EventLog;
import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.knowledge.KnowledgeFlags;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * What a work is about (§2.4). A seam beside {@link Forms}, {@link Titles} and {@link Judge}, and
 * the one that has to answer first.
 *
 * <h2>Subject precedes title</h2>
 *
 * <p>§2.2 generates a title <em>from</em> the chosen reference, so a work with no reference cannot
 * have a real title — which is why placeholder references and untitled books are the same defect
 * rather than two. That ordering is not a convention here: {@link Titles#title} takes what this
 * returns, so a title cannot be generated before a subject has been chosen without changing a
 * signature.
 *
 * <h2>Two engines, one seam</h2>
 *
 * <p>§2.4 describes two, both writing {@code refs[0]} with role {@link ReferenceRole#SUBJECT}: the
 * scholarly one ({@link #scholarly}), which points at a knowledge flag the author has set and so
 * makes a book the carrier of a specific fact (§2.5), and the narrative one ({@link #narrative}),
 * which draws from what the author's subject pool has taken off the event log. They are implementations of this rather than branches inside one,
 * because which one an author uses is a fact about the author and their form, and a branch would put
 * that decision in the same place as the two mechanisms it chooses between.
 *
 * <p><b>Nothing here chooses between them.</b> Each answers empty for a composition that is not its
 * own — the scholarly engine for a form no discipline implies, the narrative one for an author
 * nothing qualifies for — so a scope that wants both composes them at the wiring rather than by
 * asking either which it is.
 *
 * <p>Empty is legal and is the ordinary answer for an author nothing qualifies for. It is not a
 * failure and does not refuse the composition: what comes out is an untitled work about nothing,
 * which is exactly what the build produces today and what §2.2 says a letter is.
 */
@FunctionalInterface
public interface References {
	/**
	 * What {@code author} writes about this time — {@code refs[0]} carrying
	 * {@link ReferenceRole#SUBJECT} when anything qualifies, followed by whatever the subject dragged
	 * in with it.
	 *
	 * <p>Drawn per call and never memoised, like the form and the judgement beside it. {@code random}
	 * is the composition's own stream, so both engines are reproducible in the same sense the form and
	 * the judgement are: same author, same world, same seed, same subject. Neither is stable against a
	 * <em>changed</em> author — a scholar who has learned more, or read another century of history,
	 * writes about something else, which is what makes a second edition a different book (§2.4).
	 *
	 * @param form what is being written, already drawn ({@link Forms}). §2.4 derives the form from the
	 *     discipline, and this build draws the form first — so the coupling is honoured backwards, and
	 *     an engine that reads it asks which disciplines {@code form} could have come from
	 *     ({@link FormCandidates#branchesAdmitting}) rather than which forms a discipline admits. It
	 *     is what stops a star chart being about metaphysics. An engine that does not care about form
	 *     ignores it, which the narrative one does
	 */
	List<ContentReference> about(FigureId author, Identifier form, RandomSource random);

	/**
	 * Works about nothing.
	 *
	 * <p><b>Not a stub, and specifically not a placeholder</b> — the same distinction {@link
	 * Titles#untitled} draws. A work with no references is a legitimate object: it is what a scope
	 * with no event log and no knowledge records can honestly say its authors wrote, and it renders
	 * as an untitled work by an author whose subject nobody recorded rather than as a work carrying a
	 * fake one.
	 */
	static References none() {
		return (author, form, random) -> List.of();
	}

	/**
	 * §2.4's narrative engine: the event log filtered by affiliation into the author's subject pool,
	 * and one entry of that pool drawn uniformly.
	 *
	 * @param subjects where this scope keeps what its authors have to write about. A scope with a
	 *     store passes {@code subjectPoolData::advance}; one without passes {@link Subjects#unsaved()}
	 *     and re-reads the log from the top after every load
	 * @see NarrativeReferences
	 */
	static References narrative(EventLog events, Affiliation affiliation, Subjects subjects) {
		return new NarrativeReferences(events, affiliation, subjects);
	}

	/**
	 * §2.4's scholarly engine: a discipline the author has a flag set in, and a fact from it.
	 *
	 * @see ScholarlyReferences
	 */
	static References scholarly(Forms.Records records, KnowledgeFlags tree) {
		return new ScholarlyReferences(records, tree);
	}

	/**
	 * Where a scope keeps what its authors have to write about (§2.4).
	 *
	 * <p>A seam for the same reason {@link Affiliation} and {@link Forms.Records} are: the pools are
	 * world-resident {@link SubjectPoolData} in a running world and nothing at all on a worldgen
	 * worker, and the engine has no way to reach a {@code SavedData} from either.
	 *
	 * <p>Bringing the pool up to date is the same call as reading it, deliberately. An engine that
	 * read without advancing would compose from whatever the pool held when somebody else last
	 * refreshed it, and the author who has lived through a century of history since would keep writing
	 * about the same few things — which is the pool being stale rather than being small, and looks
	 * identical from outside.
	 */
	@FunctionalInterface
	interface Subjects {
		/**
		 * {@code author}'s pool, brought up to date with {@code log} first.
		 *
		 * @param related §2.4's affiliation gate, which is the engine's — a store knows what an author
		 *     has looked at and nothing about who they are
		 * @see SubjectPoolData#advance
		 */
		SubjectPool advance(FigureId author, EventLog log, Predicate<Event> related);

		/**
		 * Pools held in memory and nowhere else.
		 *
		 * <p>What a scope with no save answers. The cost of not persisting is not that the subjects are
		 * lost — they are re-derived from the log — but that the <em>cursor</em> is: the first
		 * composition after a load re-reads history from the top, which is the scan the pool exists to
		 * avoid, paid once per author per load instead of once per work.
		 */
		static Subjects unsaved() {
			Map<FigureId, SubjectPool> pools = new HashMap<>();

			return (author, log, related) -> pools.compute(Objects.requireNonNull(author, "author"),
					(id, pool) -> (pool == null ? SubjectPool.EMPTY : pool).advance(log, related));
		}
	}

	/**
	 * Who an author counts as, for the purpose of what they may write about (§2.4).
	 *
	 * <p><b>The gate is affiliation, not attendance.</b> An event qualifies through the author's
	 * civilization or their site as readily as through the author personally, which is what lets a
	 * scholar who never left home write about a war his people fought before he was born — from a
	 * knowledge pool holding only what he was told, which is §2.6's secondhand book falling out of the
	 * gate rather than being arranged.
	 *
	 * <p>A seam rather than a lookup for the same reason {@link Forms.Records} is one: the answer
	 * lives in a different ledger in each scope — a region worker knows its own people, a running
	 * world knows everyone — and neither is reachable from the library that composes.
	 */
	interface Affiliation {
		/**
		 * Where {@code author} is from, or empty for somebody with no home on record.
		 *
		 * <p>Their <em>own</em> site, not the site the work was composed at: where a work is written is
		 * drawn rather than reasoned about (§2.4) and says nothing about who its author is.
		 */
		Optional<SiteId> site(FigureId author);

		/**
		 * Whose {@code author} is, or empty for somebody belonging to no civilization.
		 *
		 * <p>Empty everywhere in this build: nothing links a figure to a {@link CivId} yet, so the
		 * civilization half of the gate is unreachable in a generated world while the site half is not.
		 * That is a missing link and not a missing rule — the gate below asks both, and the day
		 * membership is recorded it starts answering.
		 */
		Optional<CivId> civ(FigureId author);

		/** Nobody is from anywhere. What a scope with no figure records can honestly say. */
		static Affiliation unknown() {
			return new Affiliation() {
				@Override
				public Optional<SiteId> site(FigureId author) {
					Objects.requireNonNull(author, "author");
					return Optional.empty();
				}

				@Override
				public Optional<CivId> civ(FigureId author) {
					Objects.requireNonNull(author, "author");
					return Optional.empty();
				}
			};
		}
	}
}
