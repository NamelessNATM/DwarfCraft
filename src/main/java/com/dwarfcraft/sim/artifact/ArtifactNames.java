package com.dwarfcraft.sim.artifact;

import com.dwarfcraft.DwarfCraft;
import com.dwarfcraft.sim.text.TextSets;
import com.dwarfcraft.sim.title.Binding;
import com.dwarfcraft.sim.title.TitleGenerator;
import com.dwarfcraft.sim.title.TitleSubject;
import com.dwarfcraft.sim.title.TitleTuple;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import java.util.Objects;
import java.util.Optional;

/**
 * What a named object that is not a text is called (Artifacts §1.1): §2.2's pipeline, drawn from
 * the object register rather than from a book's.
 *
 * <p>This is the artifact layer's counterpart to the book layer's {@code GeneratedTitles}, and it
 * exists for the same reason that one does — the generator titles anything and therefore cannot be
 * the thing that decides which set a crown draws from. It decides that and nothing else. Nothing
 * below it learns that it was naming an object.
 *
 * <h2>A separate register, and only a separate register</h2>
 *
 * <p>A name is stored as the set it drew from plus a line of it ({@link TitleTuple}), so an object
 * needing to read differently from a book is a second <em>file</em> and not a second field: there
 * is one name on a record and there always was. The alternative — a name field beside the title —
 * would have doubled what every reader, every codec and every migration has to know, to express a
 * difference the tuple already expresses.
 *
 * <p>The register has to be separate, though, and that is the corpus half of the same question. The
 * shipped title sets are book registers down to the line — <em>A Treatise on Kragspire</em>,
 * <em>The Sun Sets on Kragspire</em> — and a crown drawing one is not a crown with an odd name, it
 * is a crown that reads as a book somebody wrote. So objects draw from {@code object_name}, whose
 * lines name a thing rather than assert something about one.
 *
 * <h2>The occasion picks the register, never the object</h2>
 *
 * <p>{@code occasion} is <b>what happened</b> — a pantheon forming, two figures fighting — and it
 * is what selects the register, per §1.1: naming is a consequence of an event and never a property
 * of the thing named. A lookup keyed on the item would be the sweep §1.1 forbids arriving through
 * the back door, and would make a crown and a sword named in the same act read as different kinds
 * of history.
 *
 * <p>Two lookups, in the {@link com.dwarfcraft.sim.title.NounTables} idiom: an occasion's own
 * register if a pack ships one, and the general register otherwise. So giving deity relics their
 * own voice later is adding {@code object_name/deity_generation.txt} and touching no Java, and a
 * datapack adding a trigger ships that trigger's register beside it under its own namespace.
 *
 * <p>Immutable and cheap; a caller builds one per reload and holds it.
 */
public record ArtifactNames(TextSets sets) {
	/** Per-occasion registers: {@code dwarfcraft/text/object_name/<occasion>.txt}. */
	public static final String REGISTER_CLASS = "object_name";

	/** The register every occasion falls back to, and the one this mod ships. */
	public static final Identifier GENERAL = DwarfCraft.id(REGISTER_CLASS);

	/**
	 * The subject of an object named by nothing the world can point at.
	 *
	 * <p>§2.2's self-referential fallback rather than a missing name: the {@code [NAME]} slot takes
	 * the literal {@code [NOUN]} token and substitution turns it into a random noun at display, so
	 * an object with nobody to be named after is still named. Every mint that <em>does</em> have a
	 * figure, a site or an event passes that instead — this is for the ones that genuinely do not.
	 */
	public static final TitleSubject NOTHING_NAMED = (form, random) -> Binding.FALLBACK;

	public ArtifactNames {
		Objects.requireNonNull(sets, "sets");
	}

	/**
	 * A name for an object named on {@code occasion}, about {@code subject}.
	 *
	 * <p><b>Not optional, unlike a book's title.</b> A form that draws from no text set ships
	 * untitled by design (§2.2) and letters do; there is no such design for objects, and a founding
	 * that mints an object nobody can refer to has produced a record no report and no rumour can
	 * say anything about. So the absence that is legal one layer up is a broken install here.
	 *
	 * @throws IllegalStateException if neither the occasion's register nor {@link #GENERAL} is
	 *     shipped — a pack has deleted the file this mod ships, which is worth failing at the mint
	 *     rather than discovering at the first reader
	 */
	public TitleTuple name(Identifier occasion, TitleSubject subject, RandomSource random) {
		Objects.requireNonNull(occasion, "occasion");
		Objects.requireNonNull(subject, "subject");
		Objects.requireNonNull(random, "random");

		// Resolved before anything is drawn, so an occasion gaining its own register does not
		// re-roll the names minted after it under the same seed (§2.2, and GeneratedTitles' rule
		// for an untitled form).
		Identifier own = setFor(occasion);
		Identifier register = sets.get(own).isPresent() ? own : GENERAL;

		Optional<TitleTuple> name = TitleGenerator.title(occasion, register, subject, sets, random);

		return name.orElseThrow(() -> new IllegalStateException("no object name register: neither "
				+ own + " nor " + GENERAL + " is shipped, so there is nothing to name an object "
				+ "minted on " + occasion + " out of (§1.1)"));
	}

	/** Where {@code occasion}'s own register lives, whether or not any pack ships that file. */
	public Identifier setFor(Identifier occasion) {
		Objects.requireNonNull(occasion, "occasion");

		return Identifier.fromNamespaceAndPath(occasion.getNamespace(),
				REGISTER_CLASS + "/" + occasion.getPath());
	}
}
