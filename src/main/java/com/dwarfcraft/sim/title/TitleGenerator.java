package com.dwarfcraft.sim.title;

import com.dwarfcraft.sim.text.TextSet;
import com.dwarfcraft.sim.text.TextSets;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import java.util.Objects;
import java.util.Optional;

/**
 * The pipeline of §2.2, whole: form → set → uniform random line → the subject's binding.
 *
 * <p>What is <em>not</em> here is the point of A3 — there is no switch on what is being titled, no
 * knowledge of what kinds of thing exist, and nothing that would change if a pack added a new one.
 * A {@link TitleSubject} is asked for a {@link Binding} and this class never learns which kind it
 * got. Substitution is not here either: it happens at display (§2.2), from what this returns.
 *
 * <p><b>A form matching no set gets no title at all</b> — {@link Optional#empty()}, not a blank
 * string and not a placeholder. Not every written thing is titled, and at least one form is meant to
 * yield nothing; a caller that turns absence into {@code ""} has deleted that design.
 */
public final class TitleGenerator {
	private TitleGenerator() {
	}

	/**
	 * A title for a work of {@code form} about {@code subject}, or empty if no pack ships a set for
	 * that form.
	 *
	 * <p>Three draws, in this order: the line, whatever the subject takes, and the seed the display
	 * pass will re-draw the line's remaining slots from. The order is part of the stream — changing
	 * it re-rolls every title generated after it under the same seed, though not any already
	 * stored.
	 */
	public static Optional<TitleTuple> title(Identifier form, TitleSubject subject, TextSets sets,
			RandomSource random) {
		return title(form, setFor(form), subject, sets, random);
	}

	/**
	 * The same, for a caller whose form declares which set it draws from rather than being named
	 * after it. A form is a registry entry with a title set on it (§2.1), and that entry is the flag
	 * match {@link #setFor} stands in for — but resolving it is the book layer's business, not this
	 * package's, which titles events and sites that have no form at all.
	 *
	 * <p>{@code form} is still passed through to the subject: what a thing is titled <em>after</em>
	 * may depend on the form even when the set is already settled (§2.2).
	 */
	public static Optional<TitleTuple> title(Identifier form, Identifier set, TitleSubject subject,
			TextSets sets, RandomSource random) {
		Objects.requireNonNull(form, "form");
		Objects.requireNonNull(set, "set");
		Objects.requireNonNull(subject, "subject");
		Objects.requireNonNull(sets, "sets");
		Objects.requireNonNull(random, "random");

		Optional<TextSet> lines = sets.get(set);

		if (lines.isEmpty()) {
			return Optional.empty();
		}

		// Uniform, per §2.2: no weighting and no recency bias, so a library's registers are the
		// authors' business and shift when they edit the file rather than when we tune a table.
		// Stored by key rather than by the index it was drawn at, so a later insert into the set
		// does not re-point this title at its neighbour (TextSet#keyOf).
		int line = lines.get().keyAt(random.nextInt(lines.get().size()));

		return Optional.of(new TitleTuple(lines.get().name(), line,
				subject.titleSubject(form, random), random.nextLong()));
	}

	/**
	 * Which set a form draws its lines from. The form's own id, until forms carry flags to match on
	 * — a form is currently nothing but an id, so there is nothing else here to match. When they do,
	 * the match belongs in this one method and nothing above it changes: the pipeline already treats
	 * "which set" as a lookup that may fail.
	 */
	public static Identifier setFor(Identifier form) {
		return form;
	}
}
