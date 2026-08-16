package com.dwarfcraft.sim.work;

import com.dwarfcraft.sim.event.Event;
import com.dwarfcraft.sim.event.EventLog;
import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.EventId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SimId;
import com.dwarfcraft.sim.id.SiteId;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * §2.4's narrative engine: what happened, that had anything to do with the author.
 *
 * <p>Three relatedness tests — the author's own id, an entity id, a site id — feeding the author's
 * {@link SubjectPool}, one entry drawn out of it uniformly, and that event's other objects harvested
 * into further references. DF's shape, kept whole.
 *
 * <h2>The gate is affiliation, not attendance</h2>
 *
 * <p>An event qualifies through the author's civilization or site as readily as through the author
 * personally, and <b>no test here mentions a year</b>. That absence is the design: a dwarf writes
 * about the war his people fought two centuries before he was born, and does it from a knowledge
 * pool holding only what he was told, which is §2.6's secondhand book arriving as ordinary output of
 * the ordinary path. A birth-year check here would delete it, and would read like a correctness fix
 * while doing it.
 *
 * <p>What the gate refuses is the event nobody connected to the author was ever part of. A dwarf of
 * one civilization does not write about a siege on the far side of the world, however large the
 * siege was — importance decides what a full pool keeps and never rescues anything from the gate.
 *
 * <h2>Belief is not consulted</h2>
 *
 * <p>This reads the record, not what the author believes about it. §2.6's fallibility layer decides
 * whether what a book <em>says</em> is true and this decides only what it may be <em>about</em>; the
 * two are orthogonal, and gating on belief would select from an empty set today and leave every book
 * untitled. That is why this class sits in the book layer and reads {@link
 * com.dwarfcraft.sim.event}, while the sentence renderer may not — the split
 * {@code NarratorReadsNoRecordTest} enforces.
 *
 * <h2>Importance governs retention, not the pick</h2>
 *
 * <p>The subject is a <b>uniform draw over what the pool holds</b>, and the pool is where importance
 * acts: a full pool gives up a slot only to an event that outscores what is sitting in it
 * ({@link SubjectPool}). Scoring the <em>pick</em> by importance instead would have every scholar of
 * a generation writing about the same war, because one event outranks everything for all of them.
 * Drawing uniformly means a figure writes about something they happen to know, which is the point of
 * the pool being per author.
 *
 * <p>The draw is reproducible in the sense the form and the judgement beside it are: it comes off
 * the composition's own stream, so the same author in the same world on the same seed writes about
 * the same event. It is not stable across a <em>changed</em> pool, and must not be — an author who
 * has read another century of history has more to write about, and that is the feature.
 *
 * <p><b>An empty pool draws nothing</b> (C3c). The check is answerable before the draw, which is
 * what the rule asks: no stage spends randomness on a path it can already tell produces nothing. A
 * miss that only shows up after the draw — {@link #ATTEMPTS} — is a different case and is below.
 */
public final class NarrativeReferences implements References {
	/**
	 * How many times a draw that resolved to nothing is taken again before the engine gives up.
	 *
	 * <p>A pool entry fails to resolve when the log no longer holds the event it was filled from: the
	 * pool is persisted and the log is not, so a rebuilt log leaves stale ids behind. Retrying is
	 * worth it because the ordinary pool is almost all live entries; bounding it is what keeps this
	 * from degenerating into a pass over the pool — an author whose every id is stale would otherwise
	 * pay {@link SubjectPool#CAPACITY} lookups per work to answer nothing, which is the scan again
	 * wearing a different hat.
	 */
	private static final int ATTEMPTS = 8;

	private final EventLog events;
	private final Affiliation affiliation;
	private final Subjects subjects;

	NarrativeReferences(EventLog events, Affiliation affiliation, Subjects subjects) {
		this.events = Objects.requireNonNull(events, "events");
		this.affiliation = Objects.requireNonNull(affiliation, "affiliation");
		this.subjects = Objects.requireNonNull(subjects, "subjects");
	}

	/**
	 * {@code form} is not read. What happened to the author's people is the same set of events
	 * whatever they chose to write it up as, and the discipline coupling the seam carries it for
	 * (§2.4) is the scholarly engine's — a form derived from a branch of the knowledge tree says
	 * nothing about which war a chronicle is about.
	 */
	@Override
	public List<ContentReference> about(FigureId author, Identifier form, RandomSource random) {
		Objects.requireNonNull(author, "author");
		Objects.requireNonNull(form, "form");
		Objects.requireNonNull(random, "random");

		Optional<SiteId> site = affiliation.site(author);
		Optional<CivId> civ = affiliation.civ(author);

		// The gate is asked here and answered into the pool: this engine knows who the author is and
		// the store knows what they have already looked at, so the tests travel to the cursor rather
		// than the log travelling back through them (§2.4).
		SubjectPool pool = subjects.advance(author, events,
				event -> related(event, author, site, civ));

		if (pool.isEmpty()) {
			return List.of();
		}

		Optional<Event> drawn = draw(pool, random);

		if (drawn.isEmpty()) {
			return List.of();
		}

		Event subject = drawn.get();
		List<ContentReference> refs = new ArrayList<>(1 + subject.related().size());

		// refs[0], and the only reference here that claims anything: a work asserts its subject.
		refs.add(new ContentReference(ReferenceTarget.of(subject.id()), ReferenceRole.SUBJECT));

		for (SimId object : subject.related()) {
			// Everyone and everywhere the subject touched, in one role, because the ten roles are the
			// vocabulary the reference machinery speaks and none of them means "a place that was
			// involved" (§2.1). CHARACTER is the one that means present-without-being-claimed, and it
			// does not grant — which is the property that matters for a harvested list, since being
			// named in a ballad about a battle teaches nobody anything (§2.5). An eleventh role for
			// participants would be a role nothing reads.
			refs.add(new ContentReference(ReferenceTarget.of(object), ReferenceRole.CHARACTER));
		}

		return List.copyOf(refs);
	}

	/**
	 * One entry of {@code pool}, drawn uniformly and resolved against the log, retried up to
	 * {@link #ATTEMPTS} times and then given up on.
	 *
	 * <p>Retried rather than filtered: building the live subset first would resolve every entry to
	 * pick one of them, and the pool exists so that composing costs one lookup. Redrawing over the
	 * whole pool rather than over what is left of it also keeps the draw uniform over <em>membership</em>
	 * — the same entry may come up twice, which costs a lookup and never skews who wins.
	 */
	private Optional<Event> draw(SubjectPool pool, RandomSource random) {
		List<EventId> subjects = pool.subjects();

		for (int attempt = 0; attempt < ATTEMPTS; attempt++) {
			Optional<Event> event = events.event(subjects.get(random.nextInt(subjects.size())));

			if (event.isPresent()) {
				return event;
			}
		}

		return Optional.empty();
	}

	/**
	 * §2.4's three tests, asked of one flat list (§S6.2): was the author in it, was their
	 * civilization, was their site.
	 */
	private static boolean related(Event event, FigureId author, Optional<SiteId> site,
			Optional<CivId> civ) {
		return event.touched(author)
				|| civ.map(event::touched).orElse(false)
				|| site.map(event::touched).orElse(false);
	}

	@Override
	public String toString() {
		return "References[narrative, " + events.events().size() + " events]";
	}
}
