package com.dwarfcraft.sim.work;

import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.knowledge.KnowledgePool;
import com.dwarfcraft.sim.personality.Personalities;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * What form somebody writes in (§2.4). A seam beside {@link Titles} and {@link Judge}, for the same
 * reason those are seams: a per-site step owns the decision that somebody wrote something, and what
 * was written is the implementation's.
 *
 * <p><b>Absent means the author is refused, and it is the only refusal.</b> §2.4's composer declines
 * outright for an author with no knowledge record at all — not an author who knows nothing, an
 * author the world has no record for. The store keeps the two apart
 * ({@link com.dwarfcraft.sim.knowledge.KnowledgePoolData#record}), but only that one question does:
 * asking what a figure knows answers {@link KnowledgePool#EMPTY} for someone the world has never
 * heard of, so a supplier that reads the pool rather than the record hands this seam a scholar-shaped
 * answer for a stranger. That is what {@link Records} is for and is its whole reason to return an
 * {@link Optional}.
 *
 * <p>Personality is not supplied by anyone: it is a pure function of the author's own id (§S8.2),
 * so every implementation derives it rather than being handed it, and no seam can disagree about
 * what somebody is like.
 */
@FunctionalInterface
public interface Forms {
	/**
	 * The form {@code author} writes this time, or empty if they have no knowledge record and
	 * therefore compose nothing.
	 *
	 * <p>Drawn per call, never memoised. {@code random} is the composition's own stream, so the
	 * choice is reproducible in the same sense the title and the judgement are.
	 */
	Optional<Identifier> form(FigureId author, RandomSource random);

	/**
	 * Everyone has a record and everyone's is empty: authors draw from §2.4's two-element seed,
	 * extended by their own facets and by nothing else.
	 *
	 * <p><b>What a region worker answers, and an absence rather than a stub.</b> Pools are global
	 * and resident ({@link com.dwarfcraft.sim.knowledge.KnowledgePoolData}) because knowledge
	 * outlives the region its holder lived in, and a worker holds no world — the same shape as the
	 * text sets and the ethics registries, which have not made the trip either. What makes this the
	 * right answer meanwhile rather than a refusal is that a region's people are people the region
	 * minted: they exist, so they have records, and their records are empty because nothing has
	 * taught them anything yet. Refusing them would read as "these figures are unknown to the
	 * world", which is false, and would stop a shipped system rather than narrow it.
	 *
	 * <p>Personality is derived and needs nothing carried, so the facet row applies here as fully as
	 * it applies anywhere — which is why it is this path, and not a future one, that made an
	 * uncensused facet pairing untenable (C1b). Until that census lands the row admits nothing, so an
	 * author here draws from the seed alone. When knowledge reaches the worker the knowledge-gated
	 * rows switch on and nothing here changes meaning.
	 */
	static Forms unlearned() {
		return (author, random) -> Optional.of(FormCandidates
				.of(KnowledgePool.EMPTY, Personalities.derive(author), List.of())
				.draw(random));
	}

	/** The shipped chooser, reading real records: §2.4's rule with nothing standing in. */
	static Forms of(Records records) {
		Objects.requireNonNull(records, "records");

		return (author, random) -> records.knowledge(author)
				.map(knowledge -> FormCandidates
						.of(knowledge, Personalities.derive(author), records.knownForms(author))
						.draw(random));
	}

	/** Where an author's knowledge comes from. One implementation per scope that has any. */
	interface Records {
		/**
		 * What {@code author} knows, or empty if the world holds no record for them at all — the one
		 * case §2.4 refuses on. An author who has learned nothing has a record and it is
		 * {@link KnowledgePool#EMPTY}; do not conflate the two, because the first composes nothing
		 * and the second writes essays.
		 */
		Optional<KnowledgePool> knowledge(FigureId author);

		/**
		 * The specific poetic, musical and dance forms {@code author} has learned (§2.4).
		 *
		 * <p>Empty by default, and empty everywhere in this build: nothing generates named
		 * performed forms yet, so the row admits nothing and {@code poem},
		 * {@code musical_composition} and {@code choreography} are consequently uncomposable. The
		 * entries are those forms themselves, from their own registry — never the three type ids,
		 * which are what the vector <em>admits</em> rather than what it holds
		 * ({@link FormCandidates#PERFORMED_TYPES}).
		 *
		 * <p><b>Each entry states its kind (C1f).</b> Which of the three a learned form admits is not
		 * readable off its id, so whoever produces the vector says it here; a bare id would admit all
		 * three and put a dancer's work down as a poem.
		 */
		default List<PerformedForm> knownForms(FigureId author) {
			Objects.requireNonNull(author, "author");
			return List.of();
		}
	}
}
