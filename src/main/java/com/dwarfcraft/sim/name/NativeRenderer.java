package com.dwarfcraft.sim.name;

import com.dwarfcraft.sim.language.Language;
import com.dwarfcraft.sim.language.Languages;
import com.dwarfcraft.sim.lexicon.Lexicon;

import java.util.Objects;

/**
 * Renders a name in the language the name itself names: each concept substituted through that
 * language's cipher (§S10.2). Word forms and glue words are ignored — a cipher has one word per
 * concept, and the compound structure the tuple carries is all the grammar it needs.
 *
 * <p>Fallbacks widen to English (§S10.4). A name in a language no pack defines, or one whose cipher
 * has no word for a concept, renders that slot in English rather than dropping it: a half-translated
 * name is legible, and a missing slot silently changes what the name means. Both cases are datapack
 * gaps, and a coverage check is the place they are caught, not the render call.
 */
public final class NativeRenderer extends TupleRenderer {
	private final Languages languages;
	private final EnglishRenderer english;

	public NativeRenderer(Grammar grammar, Languages languages, Lexicon lexicon) {
		super(grammar);
		this.languages = Objects.requireNonNull(languages, "languages");
		this.english = new EnglishRenderer(grammar, lexicon);
	}

	@Override
	protected String word(Name name, Name.Part part, PartOfSpeech pos) {
		return languages.get(name.language())
				.flatMap(language -> language.word(part.concept()))
				.orElseGet(() -> english.word(name, part, pos));
	}

	/** Whether {@code name} renders wholly in its own language, with no English slot. */
	public boolean translatesFully(Name name) {
		Language language = languages.get(name.language()).orElse(null);

		if (language == null) {
			return false;
		}

		return name.parts().stream().allMatch(part -> language.covers(part.concept()));
	}
}
