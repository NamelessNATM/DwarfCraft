package com.dwarfcraft.sim.work;

import com.dwarfcraft.sim.knowledge.KnowledgeCategory;
import com.dwarfcraft.sim.knowledge.KnowledgePool;
import com.dwarfcraft.sim.personality.Facet;
import com.dwarfcraft.sim.personality.Personality;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * What one author could have written, assembled from that author (§2.4).
 *
 * <p><b>Per author, and per composition.</b> The list is built at the moment of writing and thrown
 * away with the draw. Caching it on a figure would be a list that goes stale the moment they learn
 * anything, and staleness here is invisible — every entry on an old list is still a legal form, so
 * a figure who read an astronomy text and kept writing essays looks exactly like a figure who was
 * never taught. Rebuilding costs a walk over a handful of branches and the facet row, against a
 * composition that happens one year in forty per scribe.
 *
 * <p><b>The individual must know it, not the civilization.</b> Nothing here consults a civ-level
 * flag, and §2.4 is explicit that DF's exists and is never read on this path. This corrects §2.1's
 * reading that a civilization has to invent a form before anyone can write one.
 *
 * <h2>The floor is two, never zero</h2>
 *
 * <p>{@link #GUIDE} and {@link #ESSAY} are seeded unconditionally, so an author who knows nothing
 * and is unremarkable on every axis still has something to write. DF's own floor is a two-element
 * list, which is why a uniform draw over all 26 shipped forms is not a simplification of this rule
 * but a different rule. The essay weighting is what makes most books essays by construction, and it
 * is why §2.2's instruction set carries the corpus.
 *
 * <p><b>Weights, not repeats.</b> Essay is one candidate at weight {@link #ESSAY_WEIGHT}, not ten
 * entries, so "the list an author draws from" stays a statement about which forms they could write
 * rather than about how the odds were encoded. {@link #draw} is what applies them.
 *
 * <p>Ordering is insertion order over a fixed walk — seed, then facets in {@link Facet} order, then
 * branches in a fixed order, then {@link #PERFORMED_TYPES} — so the same author in the same
 * state draws the same form from the same stream on any JVM (§S7.7).
 */
public final class FormCandidates {
	/** What every author can write regardless of who they are. Half of §2.4's unconditional seed. */
	public static final Identifier GUIDE = form("guide");

	/** The other half, and the reason most of a world's library is essays. */
	public static final Identifier ESSAY = form("essay");

	/**
	 * The three types §2.4's last row admits, drawn like any other form once the author has learned a
	 * specific performed form to write one in.
	 *
	 * <p><b>These are content forms, and the census read that said otherwise was wrong (C1d).</b> The
	 * shipped reading was that a work is written in a specific poetic form <em>or in none</em>, so the
	 * type is what a vector's entries have in common and is never itself drawn. The binary says the
	 * opposite, in two places that agree:
	 *
	 * <ul>
	 * <li>{@code df.d_basics.xml}'s {@code written_content_type} (DF's own {@code WritingFormType}) is
	 * one flat enum of 26 values in which {@code POEM}, {@code MUSICAL_COMPOSITION} and {@code
	 * CHOREOGRAPHY} sit beside {@code ESSAY}, {@code GUIDE} and {@code ATLAS}. It is the same 26 this
	 * pack ships a file for. There is no second type list for a poem to be written in instead.
	 * <li>{@code df.written_content.xml} carries <em>both</em> on one struct: {@code type} (DF's field
	 * {@code form}, that enum) and {@code poetic_form} (DF's field {@code form_id}, an int32
	 * {@code ref-target='poetic_form'} commented "or musical composition or dance"). A work in
	 * tumbling verse is {@code type = Poem} <em>and</em> a reference into a separate registry.
	 * </ul>
	 *
	 * <p>So the specific form never occupies the type field, the type is drawn exactly when the author
	 * has a non-empty vector, and §2.4's table row said this all along.
	 *
	 * <p><b>One type per kind, and the kind comes in with the entry (C1f).</b> A vector holding only
	 * dance forms admits {@code choreography} alone. That partition is not inferable from an id, so
	 * {@link PerformedForm} carries it and the producer states it; the alternative failed open, with
	 * a dancer admitted to {@code poem} and the wrong form composing rather than none.
	 *
	 * <p><b>What this still does not settle.</b> The specific form has nowhere to go:
	 * {@code WrittenContent} carries one {@code form} and DF carries two fields, so a composed poem
	 * cannot record which poetic form it is in. That is an open item, and not a reason to keep
	 * composing the three types out of a world that ships files for them.
	 *
	 * <p>Listed in {@link PerformedForm.Kind} declaration order, which is the order {@link #of}
	 * admits them in.
	 */
	public static final List<Identifier> PERFORMED_TYPES =
			Arrays.stream(PerformedForm.Kind.values()).map(PerformedForm.Kind::type).toList();

	/** What one ordinary candidate is worth in a draw. */
	public static final int WEIGHT = 1;

	/** What {@link #ESSAY} is worth: ten ordinary candidates, per §2.4's seed weighting. */
	public static final int ESSAY_WEIGHT = 10;

	/** Where a facet stops being a trait and starts admitting a form (§2.4). */
	public static final int FACET_THRESHOLD = 60;

	/**
	 * Which facet above {@link #FACET_THRESHOLD} admits which form.
	 *
	 * <p><b>Empty until censused, and empty on purpose.</b> §2.4 names the six forms this row admits
	 * — Manual, Chronicle, Letter, ShortStory, Novel, Play — and does not say which facet admits
	 * which, because that pairing is a lookup in DF's own chooser rather than a design decision
	 * anyone here gets to make. An invented pairing shipped here once, and the reason it had to go is
	 * that this row is <em>live</em>: {@link Forms#unlearned()} derives the real personality, and
	 * worldgen wires it, so every generated world was already handing out novels on a guess. Six
	 * forms nobody can compose is a gap somebody notices; six forms composed by the wrong axis is a
	 * world that looks finished and is not.
	 *
	 * <p>The census is C1b and its absence is held by {@code FormCandidatesTest} rather than by this
	 * comment. Filling it is a change to this map and to nothing else.
	 *
	 * <p>The same lookup is what decides where {@code autobiography},
	 * {@code comparative_biography}, {@code cultural_comparison} and {@code biographic_dictionary}
	 * belong: all four ship as forms and none appears in a row of §2.4's table, so nothing composes
	 * them today. They are absent here rather than guessed into the history row — the four sit inside
	 * DF's two title masks, so DF expects them to exist and the missing rows are the census
	 * transcript's gap. That is C1c, one read of the chooser with C1b rather than a second trip, and
	 * {@code FormCandidatesTest.everyShippedFormIsAdmittedBySomeAuthor} is what holds it.
	 */
	private static final Map<Facet, Identifier> BY_FACET = new LinkedHashMap<>();

	/**
	 * Which branch of the tree admits which forms, per §2.4's table. Read as "has any flag set
	 * anywhere under this branch" — knowing one thing about chronology is knowing history.
	 */
	private static final Map<Identifier, List<Identifier>> BY_BRANCH = new LinkedHashMap<>();

	static {
		// BY_FACET is deliberately unpopulated; see its javadoc and C1b.

		BY_BRANCH.put(branch("history"), List.of(form("biography"), form("genealogy"),
				form("encyclopedia"), form("cultural_history"), form("alternate_history"),
				form("treatise_on_technological_advancement")));
		BY_BRANCH.put(branch("astronomy"), List.of(form("star_chart"), form("star_catalogue")));
		BY_BRANCH.put(branch("geography"), List.of(form("atlas")));
		BY_BRANCH.put(branch("philosophy"), List.of(form("dialog"), form("dictionary")));
	}

	private final List<Candidate> candidates;
	private final int total;

	private FormCandidates(List<Candidate> candidates) {
		this.candidates = List.copyOf(candidates);

		int weight = 0;

		for (Candidate candidate : this.candidates) {
			weight += candidate.weight();
		}

		this.total = weight;
	}

	/**
	 * Everything {@code author} could write, given what they know, who they are, and which specific
	 * poetic, musical and dance forms they have learned.
	 *
	 * <p>{@code knownForms} is §2.4's known-forms vector, and it is read here as a <em>gate, per
	 * kind</em>: an author who has learned a poetic form is admitted to {@code poem}, one who has
	 * learned a dance to {@code choreography}, and neither to the other's (C1f). The entries
	 * themselves do not enter — they belong to a separate registry, and a work whose form was
	 * {@code tumbling_verse} would name a content form no pack ships and render as its own path.
	 * Nothing produces a vector yet, so it is empty in every call in this build and the three are
	 * consequently unreachable in a generated world; that is the vector missing, not the row.
	 *
	 * <p>An author who knows nothing is not refused here. Refusal is for an author with no knowledge
	 * <em>record</em>, which is a distinction this class cannot see and {@link Forms} makes.
	 */
	public static FormCandidates of(KnowledgePool knowledge, Personality personality,
			List<PerformedForm> knownForms) {
		Objects.requireNonNull(knowledge, "knowledge");
		Objects.requireNonNull(personality, "personality");
		Objects.requireNonNull(knownForms, "knownForms");

		Map<Identifier, Integer> admitted = new LinkedHashMap<>();

		// The seed, first and always. Everything after it is an extension of a list that is already
		// legal, which is what makes "the list is never empty" a property of the order rather than
		// a check somebody has to remember to write.
		admitted.put(GUIDE, WEIGHT);
		admitted.put(ESSAY, ESSAY_WEIGHT);

		BY_FACET.forEach((facet, form) -> {
			if (personality.value(facet) > FACET_THRESHOLD) {
				admitted.putIfAbsent(form, WEIGHT);
			}
		});

		BY_BRANCH.forEach((branch, forms) -> {
			if (knows(knowledge, branch)) {
				forms.forEach(form -> admitted.putIfAbsent(form, WEIGHT));
			}
		});

		Set<PerformedForm.Kind> learned = EnumSet.noneOf(PerformedForm.Kind.class);

		for (PerformedForm known : knownForms) {
			Objects.requireNonNull(known, "knownForms entry");
			learned.add(known.kind());
		}

		// Walked in kind order rather than vector order: what somebody can write is a property of
		// which registries they have learned from, not of which one they learned from first.
		for (PerformedForm.Kind kind : PerformedForm.Kind.values()) {
			if (learned.contains(kind)) {
				admitted.putIfAbsent(kind.type(), WEIGHT);
			}
		}

		List<Candidate> candidates = new ArrayList<>(admitted.size());
		admitted.forEach((form, weight) -> candidates.add(new Candidate(form, weight)));
		return new FormCandidates(candidates);
	}

	/**
	 * The candidates, in the order they were admitted. Two entries for an author who knows nothing
	 * and is unremarkable, and never fewer.
	 */
	public List<Candidate> candidates() {
		return candidates;
	}

	/** How many distinct forms this author could write. Never below two. */
	public int size() {
		return candidates.size();
	}

	/**
	 * One form, drawn by weight from {@code random} — the composition's own stream, so the same
	 * region regenerating the same year picks the same form.
	 */
	public Identifier draw(RandomSource random) {
		Objects.requireNonNull(random, "random");

		int roll = random.nextInt(total);

		for (Candidate candidate : candidates) {
			roll -= candidate.weight();

			if (roll < 0) {
				return candidate.form();
			}
		}

		throw new IllegalStateException("a draw of " + total + " over " + candidates.size()
				+ " candidates fell off the end; the weights and the total disagree");
	}

	/**
	 * Which branches of the tree admit {@code form}, in the table's own order, or empty for a form no
	 * branch admits.
	 *
	 * <p>The table read backwards, for the scholarly engine (§2.4): the form is drawn first here, and
	 * what it was derived from is the set of disciplines a work in it may be about. Empty is the
	 * ordinary answer and not an absence — the seed, the facet row and the performed types are
	 * admitted by who an author is rather than by what they know, so a work in one of them has no
	 * discipline implied and the engine that chose it says so.
	 */
	public static List<Identifier> branchesAdmitting(Identifier form) {
		Objects.requireNonNull(form, "form");

		return BY_BRANCH.entrySet().stream()
				.filter(row -> row.getValue().contains(form))
				.map(Map.Entry::getKey)
				.toList();
	}

	/**
	 * Whether {@code category} sits at or under {@code branch}.
	 *
	 * <p>Namespace-exact: a pack's own {@code history/} tree is its own branch, and treating it as
	 * this one would let a pack silently widen a row of §2.4's table by choosing a path. Public
	 * because the subject engine asks the same question of one category that {@link #knows} asks of a
	 * whole pool, and two spellings of this rule could disagree about which branch admits what.
	 */
	public static boolean under(KnowledgeCategory category, Identifier branch) {
		Identifier id = Objects.requireNonNull(category, "category").id();
		Objects.requireNonNull(branch, "branch");

		return id.getNamespace().equals(branch.getNamespace())
				&& (id.getPath().equals(branch.getPath())
						|| id.getPath().startsWith(branch.getPath() + "/"));
	}

	/** Whether {@code knowledge} holds anything anywhere under {@code branch}. */
	private static boolean knows(KnowledgePool knowledge, Identifier branch) {
		for (KnowledgeCategory category : knowledge.categories()) {
			if (under(category, branch)) {
				return true;
			}
		}

		return false;
	}

	private static Identifier form(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}

	private static Identifier branch(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}

	/**
	 * One form an author could write, and what it is worth against the others.
	 *
	 * <p>A weight rather than a repeat count so that a candidate list read for legibility — a
	 * command showing what somebody is capable of writing — says "essay, and it is ten times as
	 * likely" rather than listing essay ten times.
	 */
	public record Candidate(Identifier form, int weight) {
		public Candidate {
			Objects.requireNonNull(form, "form");

			if (weight < 1) {
				throw new IllegalArgumentException(form + " is a candidate at weight " + weight
						+ "; a form nobody can draw is a form that is not a candidate");
			}
		}
	}
}
