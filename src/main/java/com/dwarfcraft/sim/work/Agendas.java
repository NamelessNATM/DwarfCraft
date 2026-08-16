package com.dwarfcraft.sim.work;

import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.value.ValueProfile;
import com.dwarfcraft.sim.value.Values;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * What a work argues for (§2.4). A fourth seam beside {@link Forms}, {@link References} and
 * {@link Titles}, and the only one that reads the author as a person.
 *
 * <p>For 11 of the 26 forms an even coin adds a second reference: the author's own strongest value,
 * tagged {@link ReferenceRole#VALUE_AGENDA}. It is why two authors writing on one subject produce
 * works that argue differently — everything else about a composition comes from what the author
 * knows, and this comes from what they care about.
 *
 * <h2>Why it is not part of {@link References}</h2>
 *
 * <p>{@link References} answers what a work is <em>about</em>, and both its engines write
 * {@code refs[0]} with {@link ReferenceRole#SUBJECT}. An agenda is not a subject and does not
 * compete with one: a work can argue duty while being about a siege, and folding this into an engine
 * would make an author's convictions something the two engines could disagree about. It also asks a
 * different question of the same input — a subject engine reads a knowledge pool for what is in it,
 * and this reads one only to ask whether its holder is a scholar at all (§2.4).
 *
 * <p><b>The title never sees it.</b> §2.2 generates a title from the chosen reference, and the
 * chosen reference is the subject. A work with no subject but an agenda would otherwise acquire a
 * real title from what it argues, which contradicts §2.4's own rule that a work with no reference
 * cannot have a real title. So the composer titles from {@link References#about} and appends this
 * afterwards.
 */
@FunctionalInterface
public interface Agendas {
	/**
	 * The value {@code author} argues for this time, or empty when nothing does.
	 *
	 * <p>Empty is the ordinary answer and covers five distinct states, none of them a failure: a
	 * form outside §2.4's 11, an author who has studied nothing, a coin that came up the other way,
	 * an author no profile is known for, and an author who holds no values of their own.
	 *
	 * <p>Drawn per call and never memoised, like the form, the subject and the judgement beside it.
	 * {@code random} is the composition's own stream, so the same author writing the same work in
	 * the same year argues the same value on every regeneration (§S7.7).
	 *
	 * @param form what is being written, already drawn ({@link Forms}). Whether a work in it may
	 *     argue at all is the form's own to say ({@link ContentForm#carriesValuesAgenda()}), which
	 *     is what keeps §2.4's row in data rather than in a set beside this file
	 */
	Optional<ContentReference> agenda(FigureId author, Identifier form, RandomSource random);

	/**
	 * {@code about} with this composition's agenda on the end, or {@code about} unchanged.
	 *
	 * <p>Here rather than written out at each composer so that the two clocks cannot drift on the one
	 * thing that matters about the order: <b>the agenda is appended, never prepended</b>. {@code
	 * refs[0]} is the subject (§2.4), and a work whose first reference was the value it argues would
	 * be read as a work about that value by everything downstream — the title pipeline, page one's
	 * topics, and §2.6's misattribution subject alike.
	 */
	default List<ContentReference> arguing(List<ContentReference> about, FigureId author,
			Identifier form, RandomSource random) {
		Objects.requireNonNull(about, "about");

		Optional<ContentReference> agenda = agenda(author, form, random);

		if (agenda.isEmpty()) {
			return about;
		}

		List<ContentReference> refs = new ArrayList<>(about.size() + 1);
		refs.addAll(about);
		refs.add(agenda.get());
		return List.copyOf(refs);
	}

	/**
	 * Works that argue nothing.
	 *
	 * <p><b>Not a stub</b> — the same distinction {@link References#none()} and {@link
	 * Titles#untitled()} draw. A work with no agenda is a legitimate object and by far the common
	 * one: 15 of the 26 shipped forms never carry one, and a scope
	 * with no value registry to draw from has nothing to say about what its authors believe in.
	 */
	static Agendas none() {
		return (author, form, random) -> {
			Objects.requireNonNull(author, "author");
			Objects.requireNonNull(form, "form");
			return Optional.empty();
		};
	}

	/**
	 * §2.4's rule: the form's row, a scholar to argue at all, an even coin, and the author's
	 * strongest value best-of-three.
	 *
	 * <p>{@code records} is {@link Forms}' own supplier rather than a second seam, because it answers
	 * the same question for the same author and a scope holding two would be a scope that could
	 * disagree with itself about what somebody has studied.
	 *
	 * @see ValueAgenda
	 */
	static Agendas of(ContentForms forms, Values values, Profiles profiles, Forms.Records records) {
		return new ValueAgenda(forms, values, profiles, records);
	}

	/**
	 * What an author cares about, in their own right.
	 *
	 * <p>A seam rather than a call to {@link com.dwarfcraft.sim.value.PersonalValues} for the reason
	 * {@link Forms.Records} is one: the derivation needs the figure's race and the world seed (§E5.1),
	 * and which ledger holds a race differs per scope — a region worker knows the people it minted, a
	 * running world knows everyone. Neither is reachable from the library that composes.
	 *
	 * <p><b>The personal tier, not the resolved chain (§E6).</b> A strength a figure inherits from
	 * their culture is one everyone around them holds, and a work arguing it would say nothing about
	 * its author — two scribes of one town would argue identically and the mechanism would be a
	 * cultural readout with extra steps. What is drawn here is where this person departs from the
	 * people around them, which is exactly what {@link com.dwarfcraft.sim.value.PersonalValues}
	 * derives.
	 */
	@FunctionalInterface
	interface Profiles {
		/**
		 * What {@code author} holds of their own, or empty for a figure this scope has no profile
		 * for.
		 *
		 * <p>Empty and {@link ValueProfile#empty} are one outcome here, unlike {@link
		 * Forms.Records#knowledge}, where the distinction is a refusal. Nothing refuses on values: an
		 * author nobody knows the convictions of writes the same unarguing work as an author who has
		 * none.
		 */
		Optional<ValueProfile> profile(FigureId author);

		/** Nobody holds anything. What a scope with no value registry can honestly say. */
		static Profiles unknown() {
			return author -> {
				Objects.requireNonNull(author, "author");
				return Optional.empty();
			};
		}
	}
}
