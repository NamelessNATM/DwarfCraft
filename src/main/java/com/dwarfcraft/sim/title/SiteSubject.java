package com.dwarfcraft.sim.title;

import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.text.TextSets;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import java.util.Objects;
import java.util.Optional;

/**
 * A place as a title subject: usually a noun for what it is, occasionally what it is called (§2.2).
 *
 * <h2>Restraint with proper names</h2>
 * A site with no name always yields a generic noun. A site <em>with</em> a name still goes generic
 * roughly two-thirds of the time.
 *
 * <p>The obvious implementation uses the proper name whenever there is one, and produces a library
 * that is a wall of proper nouns. Deliberately not doing so gives titles that vary in register:
 * most books about Kragspire are titled about "the Fortress", and the ones that do name it read as
 * deliberate because they are rare.
 *
 * <p>The type and the name are passed in rather than a site record being resolved here, because
 * this class wants exactly two facts and neither of them should force a region load (§S2.1). The
 * caller already holds the site it is naming.
 */
public record SiteSubject(Identifier type, Optional<Name> name, NounTables nouns)
		implements TitleSubject {
	/** The noun table class for sites: {@code dwarfcraft/text/site_noun/<type>.txt}. */
	public static final String NOUN_CLASS = "site_noun";

	/** One in this many named sites is titled by name. Three, so two-thirds go generic. */
	private static final int NAMED_IN = 3;

	public SiteSubject {
		Objects.requireNonNull(type, "type");
		Objects.requireNonNull(name, "name");
		Objects.requireNonNull(nouns, "nouns");
	}

	public static SiteSubject of(Identifier type, Optional<Name> name, TextSets sets) {
		return new SiteSubject(type, name, NounTables.forClass(NOUN_CLASS, sets));
	}

	@Override
	public Binding titleSubject(Identifier form, RandomSource random) {
		Optional<Binding> generic = nouns.noun(type, random);

		if (name.isEmpty()) {
			// No roll at all when there is nothing to roll against, so adding a name to a site does
			// not shift every other site's titles under the same seed.
			return generic.orElse(Binding.FALLBACK);
		}

		Binding named = new Binding.OfName(name.get());

		// A named site whose type ships no nouns keeps its name rather than widening to a random
		// noun (§S10.4): the fallback exists for having nothing, not for having something better.
		return generic.isPresent() && random.nextInt(NAMED_IN) != 0 ? generic.get() : named;
	}
}
