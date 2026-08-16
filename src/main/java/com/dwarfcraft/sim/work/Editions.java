package com.dwarfcraft.sim.work;

import com.dwarfcraft.sim.id.FigureId;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * One author's works, grouped by what they are about and ordered by when they were written (§2.4).
 *
 * <p><b>An edition is not a feature.</b> There is no revision link, no supersedes field and no
 * edition marker anywhere in §2 — an edition is <em>the same author, the same subject, a later
 * year</em>, and all three of those are already on the record. A field would store what the data
 * already says, and the day the two disagreed there would be no way to tell which was right.
 * {@code EditionsAreAQueryTest} fails the build if one arrives.
 *
 * <p>Nothing dedupes at composition either (§2.4, D9): a small pool makes the same author drawing
 * the same subject twice the common case rather than the edge, and that repeat <em>is</em> the
 * mechanism. What makes the second work different is the author's pool having moved — a scholar who
 * learned more, or heard a worse rumour, writes different sentences from the same machinery (§2.3).
 * The diff is the information.
 *
 * <p><b>Absent is not a shared key.</b> A work carrying no {@link ReferenceRole#SUBJECT} is in no
 * chain at all. Grouping the subjectless together would read as an author revising one nameless
 * thing for a century, which is the one answer this query must never give — a letter, an anonymous
 * ballad and a chronicle of nothing in particular have nothing to do with each other.
 *
 * <p><b>A fold, not an index.</b> The corpus is handed in — a region's own output while it is being
 * generated, the whole content ledger in a running world — because a bibliography is asked by hand,
 * for a screen, and an index maintained per composition would cost every author in the world to
 * answer a question about one. Cheap to build and never held: callers make one per use.
 */
public record Editions(FigureId author, List<Chain> chains) {
	/**
	 * Every work this author wrote about one subject, oldest first.
	 *
	 * <p>A chain of one is the ordinary case and is still a chain: what a caller wants is the whole
	 * of an author's output filed by what it is about, and a single work about a subject is exactly
	 * the state a second one would be an edition of.
	 */
	public record Chain(ReferenceTarget subject, List<WrittenContent> works) {
		public Chain {
			Objects.requireNonNull(subject, "subject");
			works = List.copyOf(Objects.requireNonNull(works, "works"));

			if (works.isEmpty()) {
				throw new IllegalArgumentException("a chain about " + subject + " holds no work; a "
						+ "subject nobody wrote about is not a group, it is an absence");
			}
		}

		/** The first of them. What every later work about this subject is a re-writing of. */
		public WrittenContent first() {
			return works.getFirst();
		}

		/** The last word the author had on it, as of the corpus this was folded from. */
		public WrittenContent latest() {
			return works.getLast();
		}

		/** Whether the author came back to this subject at all. One work is not yet an edition. */
		public boolean isRevisited() {
			return works.size() > 1;
		}

		@Override
		public String toString() {
			return subject + " x" + works.size();
		}
	}

	public Editions {
		Objects.requireNonNull(author, "author");
		chains = List.copyOf(Objects.requireNonNull(chains, "chains"));
	}

	/**
	 * What {@code author} wrote in {@code corpus}, filed by subject.
	 *
	 * <p>A work with two subjects is in both chains: it is about both, and a query that picked one
	 * would be inventing a primary subject the record does not have. Anonymous works and works by
	 * anybody else are skipped — this asks about one figure, and an author who wrote nothing, or
	 * whom nothing in the corpus names, answers with no chains rather than with a failure.
	 *
	 * <p>Ordered twice over, and both orders are stability rather than taste. Chains sort by the
	 * subject's kind and then its id, works within a chain by composition year and then by work id:
	 * a corpus read back off disk arrives in a different order than the session that composed it,
	 * and a bibliography that reshuffled across a restart would look like the ledger had changed.
	 */
	public static Editions of(FigureId author, Collection<WrittenContent> corpus) {
		Objects.requireNonNull(author, "author");
		Objects.requireNonNull(corpus, "corpus");

		Map<ReferenceTarget, List<WrittenContent>> bySubject = new LinkedHashMap<>();

		for (WrittenContent work : corpus) {
			if (!author.equals(work.author().orElse(null))) {
				continue;
			}

			for (ContentReference reference : work.refs(ReferenceRole.SUBJECT)) {
				bySubject.computeIfAbsent(reference.target(), subject -> new ArrayList<>()).add(work);
			}
		}

		List<Chain> chains = new ArrayList<>(bySubject.size());

		bySubject.forEach((subject, works) -> {
			// The same work twice under one subject is one work: a record dedupes whole references
			// (§2.1), so two subject references to one target carrying different knowledge payloads
			// are two references and would otherwise put one work in this chain twice.
			List<WrittenContent> ordered = works.stream().distinct()
					.sorted(Comparator.comparingInt(WrittenContent::composedYear)
							.thenComparing(work -> work.id().uuid()))
					.toList();

			chains.add(new Chain(subject, ordered));
		});

		chains.sort(Comparator.<Chain, ReferenceTarget.Kind>comparing(chain -> chain.subject().kind())
				.thenComparing(chain -> chain.subject().toString()));

		return new Editions(author, List.copyOf(chains));
	}

	/** What the author wrote about {@code subject}, oldest first, or nothing if they never did. */
	public Optional<Chain> on(ReferenceTarget subject) {
		Objects.requireNonNull(subject, "subject");

		return chains.stream().filter(chain -> chain.subject().equals(subject)).findFirst();
	}

	/** Only the subjects the author came back to: the chains that are editions of something. */
	public List<Chain> revisited() {
		return chains.stream().filter(Chain::isRevisited).toList();
	}

	/**
	 * Whether the author wrote nothing this can group.
	 *
	 * <p><b>True is the ordinary answer in this build, and it is not a failure.</b> A subject comes
	 * off the author's pool over the event log (§2.4), nothing produces events yet, and so every work
	 * a founding writes carries no subject at all. This says so instead of guessing.
	 */
	public boolean isEmpty() {
		return chains.isEmpty();
	}

	@Override
	public String toString() {
		return "Editions[" + author.display() + ", " + chains.size() + " subjects]";
	}
}
