package com.dwarfcraft.sim.name;

import net.minecraft.resources.Identifier;

import java.util.Objects;
import java.util.Optional;

/**
 * The one walk over a name tuple, shared by every renderer (§S10.5). Slot order, compounding,
 * grouping, spacing and capitalisation live here; a subclass supplies only the text of a slot,
 * whatever separates two slots in its language, and, if its language has them, the glue words.
 *
 * <p><b>Slots are walked in groups, not one at a time (§S10.9).</b> A glue group is a phrase: its
 * article is emitted once, before whichever of its slots landed first, however many of them landed.
 * Emitting glue per slot — which is what this did until two adjectives could both be filled — puts
 * an article in front of each of them, and there is nowhere in a per-slot walk for a latch spanning
 * four slots to live.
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
		PartOfSpeech previous = null;
		Identifier openGroup = null;
		boolean groupGlued = false;

		for (Name.Part part : name.parts()) {
			PartOfSpeech pos = grammar.of(part.partOfSpeech());
			String word = word(name, part, pos);

			if (word == null || word.isBlank()) {
				throw new IllegalStateException(getClass().getSimpleName() + " produced no text for "
						+ part.concept() + "; every fallback must widen, never empty (§S10.4)");
			}

			boolean first = text.isEmpty();

			// Same group as the slot before means the glue is already out and the separator is the
			// group's own; a different group — or none, which is a group of one — starts both over.
			boolean sameGroup = !first && pos.group().isPresent()
					&& pos.group().get().equals(openGroup);

			if (!sameGroup) {
				groupGlued = false;
			}

			openGroup = pos.group().orElse(null);

			// A compound is one word in any language, so this branch is structural and every
			// renderer takes it — only the words either side of the join are language-specific.
			if (pos.joined() && !first) {
				text.append(lowerFirst(word));
				previous = pos;
				continue;
			}

			String separator = first ? "" : separator(previous, pos, sameGroup);
			text.append(separator);

			Optional<String> glue = glue(name, part, pos);

			// §S10.9's latch: one article for the whole group, before whichever of its slots landed
			// first. A group whose first filled slot declares no glue gets none — the glue belongs to
			// the group, and reaching past the first slot for one would invent an article the pack
			// did not put where the phrase starts.
			if (glue.isPresent() && !groupGlued) {
				text.append(first ? upperFirst(glue.get()) : glue.get()).append(' ');
				groupGlued = true;
			}

			// Fused by an empty separator is the same word continuing, and a word does not restart
			// its capitalisation mid-way: that is what makes a cipher's group one token.
			text.append(separator.isEmpty() && !first ? lowerFirst(word) : upperFirst(word));

			previous = pos;
		}

		return text.toString();
	}

	/**
	 * What goes between the previous slot and this one. Never called for the first slot, and never
	 * for a {@code joined} one — that fusion is structural and the walk takes it before asking.
	 *
	 * <p>The default is the cipher's (§S10.9): a group is one agglutinated token, so slots inside one
	 * are fused and groups are separated by a space. The article, the {@code of} and the hyphen are
	 * English-side syntax, which is why a renderer that says nothing about separators renders the
	 * native shape rather than an English shape missing its function words.
	 */
	protected String separator(PartOfSpeech previous, PartOfSpeech current, boolean sameGroup) {
		return sameGroup ? "" : " ";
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
