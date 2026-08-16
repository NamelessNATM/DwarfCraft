package com.dwarfcraft.sim.name;

import com.dwarfcraft.sim.lexicon.Lexicon;
import com.dwarfcraft.sim.lexicon.LexiconEntry;

import java.util.Objects;
import java.util.Optional;

/**
 * Renders a name as English: the grammatical form the slot asks for, plus the glue words (§S10.2).
 * It is the same tuple the native renderer reads — this class holds no name data, only the tables
 * needed to say one.
 *
 * <p>Every lookup widens rather than fails (§S10.4), in this order:
 *
 * <ul>
 *   <li>the form the part of speech asks for, else the concept's noun, else any form it has —
 *       {@link LexiconEntry} guarantees at least one, so this cannot bottom out;
 *   <li>a concept the lexicon does not have at all falls back to its id's path. That is a broken
 *       datapack, and rendering "moonstone" for {@code example:moonstone} tells the player which
 *       concept went missing, where throwing would take out the screen that would have shown them.
 * </ul>
 */
public final class EnglishRenderer extends TupleRenderer {
	private final Lexicon lexicon;

	public EnglishRenderer(Grammar grammar, Lexicon lexicon) {
		super(grammar);
		this.lexicon = Objects.requireNonNull(lexicon, "lexicon");
	}

	@Override
	protected String word(Name name, Name.Part part, PartOfSpeech pos) {
		return lexicon.get(part.concept())
				.map(entry -> entry.formOrWiden(pos.form()))
				.orElseGet(() -> part.concept().getPath());
	}

	@Override
	protected Optional<String> glue(Name name, Name.Part part, PartOfSpeech pos) {
		return pos.glue();
	}

	/**
	 * A space, except where the slot before this one hyphenates onto it (§S10.9).
	 *
	 * <p>English does not fuse a group the way a cipher does — <i>the Lost Black Gate-Door</i> is four
	 * words — so a group's members are spaced like any other slots and the only thing group membership
	 * buys here is the article's latch and the reach of {@code attach}. The hyphen is asked of the
	 * <em>previous</em> slot, because it is that slot's syntax: {@code the_x} is the hyphenated prefix
	 * and the head noun it lands on is an ordinary noun that any number of other slots also precede.
	 */
	@Override
	protected String separator(PartOfSpeech previous, PartOfSpeech current, boolean sameGroup) {
		return sameGroup ? previous.attach().orElse(" ") : " ";
	}
}
