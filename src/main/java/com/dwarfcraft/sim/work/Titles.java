package com.dwarfcraft.sim.work;

import com.dwarfcraft.sim.text.TextSets;
import com.dwarfcraft.sim.title.TitleSubject;
import com.dwarfcraft.sim.title.TitleTuple;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * What a work is called. Separate from the library that records it, for the same reason
 * {@link com.dwarfcraft.sim.quota.ActorDrafts} is separate from the mint: naming is the title
 * pipeline's business (§2.2), and the per-site step's business is only that somebody wrote
 * something.
 *
 * <p>A title is the choices that made it, never the text they made (§2.2) — the set, the line, the
 * binding and the seed — rendered at the point of display. So a work written by a dwarven scribe in
 * year 40 still renders correctly in a language the player has since learned, and a pack that
 * rewrites the lines retitles it in every existing save.
 */
@FunctionalInterface
public interface Titles {
	/**
	 * A title for a work of {@code form} written in {@code year} about {@code about}, or empty if
	 * nothing titled it.
	 *
	 * <p>Absent is legal and load-bearing: a form that draws from no text set gets no title at all
	 * (§2.2), and letter — the one shipped form declaring none — ships that way. A caller that turns
	 * the absence into a placeholder has deleted that design.
	 *
	 * <p><b>{@code form} is what decides which set the line is drawn from</b> — the flag match of
	 * §2.2, which this build resolves through the form's own {@link ContentForm#titleSet()}. It is
	 * passed rather than looked up here for the reason {@code about} is: the composer has already
	 * drawn it ({@link Forms}), and a second resolution could disagree with the one the work is
	 * recorded under.
	 *
	 * <p><b>{@code about} is why this takes an argument it does not yet use.</b> §2.2 generates a
	 * title from the chosen reference — <em>the Attack</em>, and then about half the time the name of
	 * somebody who was in it — so subject choice has to have happened before this is called. Passing
	 * the references makes that ordering a signature rather than a rule: there is no way to ask for a
	 * title without having already asked {@link References} what the work is about. It is empty for a
	 * work about nothing, which is the same work that has no real title to generate.
	 */
	Optional<TitleTuple> title(Identifier form, List<ContentReference> about, int year,
			RandomSource random);

	/**
	 * §2.2's pipeline, wired: the form's declared set, a uniform line out of it, and the chosen
	 * reference bound into its {@code [NAME]} slot.
	 *
	 * @see GeneratedTitles
	 */
	static Titles generated(ContentForms forms, TextSets sets, Subjects subjects) {
		return new GeneratedTitles(forms, sets, subjects);
	}

	/**
	 * Titles nothing.
	 *
	 * <p><b>Not a stub, and specifically not a placeholder.</b> §2.2 makes untitled a first-class
	 * outcome — a form that draws from no text set gets no title at all, and letter ships that
	 * way — so a scope wired with this produces works that are legitimately anonymous in
	 * the same sense a letter is, rather than works carrying a fake title or an empty string.
	 *
	 * <p>What answers this now is a scope that was handed no title tables at all — a pass over a
	 * world whose packs ship no forms, or a test that is not about titling. A scope that has them
	 * wires {@link #generated} instead, and the two differ in what they were given rather than in
	 * what they are willing to do.
	 */
	static Titles untitled() {
		return (form, about, year, random) -> Optional.empty();
	}

	/**
	 * What a reference points at, as something that can be titled after (§2.2).
	 *
	 * <p>A seam for the reason {@link Forms.Records} and {@link References.Affiliation} are seams:
	 * turning a {@link ReferenceTarget} into a {@link TitleSubject} means resolving an id, the ledger
	 * that resolves it is a different one in each scope, and none of them is reachable from the
	 * library that composes. What crosses this line is a subject and never a record — the generator
	 * must not learn what kind of thing it was handed, which is the whole of §2.2's A3.
	 */
	@FunctionalInterface
	interface Subjects {
		/**
		 * {@code target} as a title subject, or empty for something this scope cannot name.
		 *
		 * <p>Empty is ordinary rather than a failure: a topic — a value, an ethic, a knowledge flag —
		 * has no name in any ledger, and an entity may resolve to nothing at all. Either way the
		 * composer falls back to §2.2's {@code [NOUN]} token and the work is still titled.
		 */
		Optional<TitleSubject> subject(ReferenceTarget target);

		/**
		 * Nothing is titleable, so every title takes §2.2's self-referential fallback.
		 *
		 * <p><b>What both shipped clocks answer, and an absence rather than a stub.</b> No scope in
		 * this build produces a reference to resolve: the generation clock's narrative engine reads
		 * {@link com.dwarfcraft.sim.event.EventLog#none()} and the live clock has no caller at all, so
		 * a resolver here would be one that is never asked. The pipeline above it is unaffected —
		 * §2.2's fallback is a designed outcome and not a degraded one, and it is what makes a missing
		 * subject a random noun for free.
		 */
		static Subjects none() {
			return target -> {
				Objects.requireNonNull(target, "target");
				return Optional.empty();
			};
		}
	}
}
