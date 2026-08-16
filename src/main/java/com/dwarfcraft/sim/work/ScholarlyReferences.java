package com.dwarfcraft.sim.work;

import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.knowledge.KnowledgeCategory;
import com.dwarfcraft.sim.knowledge.KnowledgeFlag;
import com.dwarfcraft.sim.knowledge.KnowledgeFlags;
import com.dwarfcraft.sim.knowledge.KnowledgeGrant;
import com.dwarfcraft.sim.knowledge.KnowledgePool;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * §2.4's scholarly engine: a discipline the author has a flag set in, and one fact out of it.
 *
 * <p>A discipline drawn from the branches the author holds anything under, then a flag drawn
 * uniformly from the bits they have set in it, and the reference points at <b>the flag itself</b>
 * carrying that flag as its payload. That last part is the whole reason this engine exists: §2.5's
 * grant mechanism is reachable only through a reference whose target is a fact, and until something
 * built one, a book could not be the carrier of a specific piece of knowledge — only of a form that
 * implied one.
 *
 * <h2>The form is read backwards</h2>
 *
 * <p>§2.4 derives the form from the discipline. This build draws the form first ({@link Forms}), so
 * the coupling is honoured in the other direction and means the same thing: the drawn form is asked
 * which branches admit it ({@link FormCandidates#branchesAdmitting}), and the discipline is drawn
 * from those. A star chart is therefore about astronomy, because astronomy is what a star chart could
 * have come from.
 *
 * <p>A form no branch admits — the unconditional seed, the facet row, the performed types — implies
 * no discipline, and those are drawn from who an author is rather than from what they know. There the
 * whole pool is eligible: an essay is a work a scholar may write about anything they know, which is
 * the same statement as its being admitted unconditionally.
 *
 * <h2>Empty is an answer, not a failure</h2>
 *
 * <p>An author with no knowledge record, an author who knows nothing, and an author holding only bits
 * this tree no longer declares all produce no reference. So does an author who knows plenty but
 * nothing under the branch their form came from — which is the case that makes this engine composable
 * with the narrative one rather than a branch inside it (§2.4, {@link References}). None of the four
 * is a refusal: the composition proceeds and what comes out is an untitled work about nothing, the
 * same as a scope with no event log produces.
 *
 * <h2>Two draws, in one order</h2>
 *
 * <p>Discipline first, then flag, both uniform and both off the composition's own stream — so a
 * scholar who knows one fact about surgery and thirty about geometry is as likely to write about the
 * surgery as about any single geometric one. That is DF's shape: it picks a field and then a fact
 * within it, and a flat draw over every bit held would be a different rule, not a simplification of
 * this one.
 *
 * <p>Both draws are taken from ordered lists — {@link KnowledgePool#categories()} sorts by id and
 * {@link KnowledgeFlags#granted} answers in bit order — so the same author in the same state writes
 * about the same fact on the same seed in any process (§S7.7). Flags whose bits the tree no longer
 * declares are dropped before the draw rather than skipped after it, so a pack removing a flag makes
 * a world's scholars write about the flags that are left rather than occasionally about nothing.
 */
public final class ScholarlyReferences implements References {
	private final Forms.Records records;
	private final KnowledgeFlags tree;

	ScholarlyReferences(Forms.Records records, KnowledgeFlags tree) {
		this.records = Objects.requireNonNull(records, "records");
		this.tree = Objects.requireNonNull(tree, "tree");
	}

	@Override
	public List<ContentReference> about(FigureId author, Identifier form, RandomSource random) {
		Objects.requireNonNull(author, "author");
		Objects.requireNonNull(form, "form");
		Objects.requireNonNull(random, "random");

		// The same seam the form was drawn through, and the same absence: a world with no record for
		// this author has nothing to say about what they know (§2.4). It does not refuse here, because
		// refusing is the composer's and it already happened upstream if it was going to.
		Optional<KnowledgePool> knowledge = records.knowledge(author);

		if (knowledge.isEmpty()) {
			return List.of();
		}

		List<KnowledgeCategory> disciplines = disciplines(knowledge.get(), form);

		if (disciplines.isEmpty()) {
			return List.of();
		}

		KnowledgeCategory discipline = disciplines.get(random.nextInt(disciplines.size()));
		List<KnowledgeFlag> known = held(knowledge.get(), discipline);

		// Non-empty by construction: disciplines() admits a branch only once something in it resolves,
		// which is what keeps this draw uniform over facts rather than over facts and holes.
		KnowledgeFlag subject = known.get(random.nextInt(known.size()));

		// The payload is the flag alone, not everything the author knows of the branch: a work asserts
		// what it is about, and a treatise that taught its author's whole education would make one book
		// worth as much as a library (§2.5).
		return List.of(ContentReference.teaching(ReferenceTarget.of(subject), ReferenceRole.SUBJECT,
				subject.grant()));
	}

	/**
	 * The branches {@code author} could be writing about in {@code form}: what they hold anything
	 * declared under, narrowed to the branches that admit the form when the form implies any.
	 */
	private List<KnowledgeCategory> disciplines(KnowledgePool knowledge, Identifier form) {
		List<Identifier> branches = FormCandidates.branchesAdmitting(form);
		List<KnowledgeCategory> eligible = new ArrayList<>();

		for (KnowledgeCategory category : knowledge.categories()) {
			if (!branches.isEmpty() && branches.stream().noneMatch(
					branch -> FormCandidates.under(category, branch))) {
				continue;
			}

			if (!held(knowledge, category).isEmpty()) {
				eligible.add(category);
			}
		}

		return eligible;
	}

	/** What {@code knowledge} holds of {@code category} that this tree still declares, in bit order. */
	private List<KnowledgeFlag> held(KnowledgePool knowledge, KnowledgeCategory category) {
		return tree.granted(new KnowledgeGrant(category, knowledge.mask(category)));
	}

	@Override
	public String toString() {
		return "References[scholarly, " + tree.size() + " flags]";
	}
}
