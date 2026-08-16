package com.dwarfcraft.sim.work;

import com.dwarfcraft.sim.text.TextSets;
import com.dwarfcraft.sim.title.Binding;
import com.dwarfcraft.sim.title.TitleGenerator;
import com.dwarfcraft.sim.title.TitleSubject;
import com.dwarfcraft.sim.title.TitleTuple;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * §2.2's pipeline as the book layer asks for it: form → declared set → line → the subject's binding.
 *
 * <p><b>This is the whole of what the book layer adds to {@link TitleGenerator}, and it is
 * deliberately two lookups.</b> The generator titles events and sites that have no content form at
 * all, so it cannot be the thing that resolves one; a work's set comes off the {@link ContentForm}
 * the composer already drew, and its subject comes off the reference the composer already chose.
 * Both are resolved here and neither is decided here — nothing below this class learns what kind of
 * thing it is naming, which is the property §2.2 exists to protect.
 *
 * <h2>Two absences, and only one of them is the same absence</h2>
 *
 * <ul>
 * <li><b>A form with no set is untitled</b>, and so is a form no pack ships. Both come back empty
 * and both are legal: letters ship untitled by design, and a work whose form a pack has
 * since dropped is a work nothing can retitle. Turning either into a placeholder deletes §2.2.
 * <li><b>A work with no titleable reference still gets a title</b> — §2.2's self-referential
 * fallback, the literal {@code [NOUN]} token, which substitution turns into a random noun at
 * display. A missing subject is not a missing title, and the two failing together is what would
 * make every untitled book look like a bug in the same place.
 * </ul>
 *
 * <p>Immutable and cheap; a scope builds one and holds it for the pass. Reading a set parses it on
 * first use ({@link TextSets}), which is thread-safe and is why a region worker may hold one.
 */
final class GeneratedTitles implements Titles {
	private final ContentForms forms;
	private final TextSets sets;
	private final Subjects subjects;

	GeneratedTitles(ContentForms forms, TextSets sets, Subjects subjects) {
		this.forms = Objects.requireNonNull(forms, "forms");
		this.sets = Objects.requireNonNull(sets, "sets");
		this.subjects = Objects.requireNonNull(subjects, "subjects");
	}

	@Override
	public Optional<TitleTuple> title(Identifier form, List<ContentReference> about, int year,
			RandomSource random) {
		Objects.requireNonNull(form, "form");
		Objects.requireNonNull(about, "about");
		Objects.requireNonNull(random, "random");

		Optional<Identifier> set = forms.form(form).flatMap(ContentForm::titleSet);

		// Before the subject is resolved and before anything is drawn: an untitled form spends no
		// randomness at all, so adding a set to letters would not re-roll every title composed after
		// one (§2.2, and the same rule the composer follows for a refused author).
		if (set.isEmpty()) {
			return Optional.empty();
		}

		return TitleGenerator.title(form, set.get(), subject(about), sets, random);
	}

	/**
	 * What the {@code [NAME]} slot is bound to: the first reference this scope can name, and §2.2's
	 * token if there is none.
	 *
	 * <p>By role and never by position, and the {@link ReferenceRole#SUBJECT} role only. A work is
	 * titled after what it asserts (§2.1); the characters beside it are who was present, and titling
	 * after one of those is §2.2's delegation, which belongs to the composite subject that harvested
	 * them and not to a walk over this list.
	 */
	private TitleSubject subject(List<ContentReference> about) {
		for (ContentReference reference : about) {
			if (reference.role() != ReferenceRole.SUBJECT) {
				continue;
			}

			Optional<TitleSubject> resolved = subjects.subject(reference.target());

			if (resolved.isPresent()) {
				return resolved.get();
			}
		}

		return (form, random) -> Binding.FALLBACK;
	}

	@Override
	public String toString() {
		return "Titles[generated over " + forms.size() + " forms]";
	}
}
