package com.dwarfcraft.sim.name;

import java.util.Objects;
import java.util.Optional;

/**
 * The one walk over a name tuple, shared by every renderer (§S10.5). Slot order, compounding,
 * spacing and capitalisation live here; a subclass supplies only the text of a slot and, if its
 * language has them, the glue words.
 *
 * <p>The walk is deliberately not overridable. Two renderers that assembled words differently would
 * be two grammars, and the same tuple would stop meaning the same thing in each — which is the
 * failure §S10.2 exists to prevent. A renderer that needs different structure needs a different
 * grammar resource, not a different loop.
 */
public abstract class TupleRenderer implements NameRenderer {
	private final Grammar grammar;

	protected TupleRenderer(Grammar grammar) {
		this.grammar = Objects.requireNonNull(grammar, "grammar");
	}

	@Override
	public final String render(Name name) {
		StringBuilder text = new StringBuilder();

		for (Name.Part part : name.parts()) {
			PartOfSpeech pos = grammar.of(part.partOfSpeech());
			String word = word(name, part, pos);

			if (word == null || word.isBlank()) {
				throw new IllegalStateException(getClass().getSimpleName() + " produced no text for "
						+ part.concept() + "; every fallback must widen, never empty (§S10.4)");
			}

			// A compound is one word in any language, so this branch is structural and every
			// renderer takes it — only the words either side of the join are language-specific.
			if (pos.joined() && !text.isEmpty()) {
				text.append(lowerFirst(word));
				continue;
			}

			boolean first = text.isEmpty();

			if (!first) {
				text.append(' ');
			}

			Optional<String> glue = glue(name, part, pos);

			if (glue.isPresent()) {
				text.append(first ? upperFirst(glue.get()) : glue.get()).append(' ');
			}

			text.append(upperFirst(word));
		}

		return text.toString();
	}

	/**
	 * The text of one slot in this renderer's language. Never blank — a renderer with nothing to say
	 * for a concept falls back to something wider rather than to the empty string.
	 *
	 * @param name the whole tuple, for renderers whose word choice depends on the language or name
	 *             type rather than on the slot alone
	 */
	protected abstract String word(Name name, Name.Part part, PartOfSpeech pos);

	/**
	 * The function word placed before this slot, if the renderer's language uses them. Empty by
	 * default: glue is an English artifact (§S10.2), and a cipher that emitted "of" would be
	 * rendering half a name in the wrong tongue.
	 */
	protected Optional<String> glue(Name name, Name.Part part, PartOfSpeech pos) {
		return Optional.empty();
	}

	private static String upperFirst(String word) {
		return Character.toUpperCase(word.charAt(0)) + word.substring(1);
	}

	private static String lowerFirst(String word) {
		return Character.toLowerCase(word.charAt(0)) + word.substring(1);
	}
}
