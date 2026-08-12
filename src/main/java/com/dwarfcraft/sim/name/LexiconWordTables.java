package com.dwarfcraft.sim.name;

import com.dwarfcraft.DwarfCraft;
import com.dwarfcraft.sim.lexicon.Lexicon;
import com.dwarfcraft.sim.lexicon.LexiconEntry;
import com.dwarfcraft.sim.lexicon.PaletteSet;
import com.dwarfcraft.sim.text.WordTables;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * The language tables behind {@code [ADJ]} and {@code [NOUN]}: a culture's palette over the lexicon,
 * said in English (§S10.2).
 *
 * <p>Same three things as composing a name — a lexicon, a palette per slot, a word form — because a
 * title's loose adjective and a name's slot are the same draw. A culture whose palettes name the
 * mountain groups gets mountain words in its titles for free, with no title-side table of its own.
 *
 * <p>Lives here rather than in {@code sim.text} because it needs the lexicon and the form-widening
 * ladder, and {@code sim.text} depends on nothing in the mod on purpose.
 */
public final class LexiconWordTables implements WordTables {
	/** The word-form ids, which double as the palette slot ids for these two draws. */
	public static final Identifier ADJECTIVE = DwarfCraft.id("adjective");
	public static final Identifier NOUN = DwarfCraft.id("noun");

	private final Lexicon lexicon;
	private final PaletteSet palettes;

	/** @param palettes the culture's filter; {@link PaletteSet#UNRESTRICTED} draws from everything */
	public LexiconWordTables(Lexicon lexicon, PaletteSet palettes) {
		this.lexicon = Objects.requireNonNull(lexicon, "lexicon");
		this.palettes = Objects.requireNonNull(palettes, "palettes");
	}

	@Override
	public Optional<String> adjective(RandomSource random) {
		return word(ADJECTIVE, random);
	}

	@Override
	public Optional<String> noun(RandomSource random) {
		return word(NOUN, random);
	}

	/**
	 * A concept the palette admits <em>and</em> that has the form asked for, said in that form.
	 *
	 * <p>The second filter is why an adjective slot does not fill with a noun: most concepts have no
	 * adjective, and {@link LexiconEntry#formOrWiden} would happily hand back "anvil" for one. It
	 * widens the way §S10.4 asks when the filter empties the table — a palette of concepts that are
	 * all nouns still yields a word rather than nothing.
	 */
	private Optional<String> word(Identifier form, RandomSource random) {
		List<Identifier> admitted = palettes.forSlot(form).candidates(lexicon);
		List<Identifier> exact = new ArrayList<>(admitted.size());

		for (Identifier concept : admitted) {
			if (lexicon.get(concept).flatMap(entry -> entry.form(form)).isPresent()) {
				exact.add(concept);
			}
		}

		List<Identifier> candidates = exact.isEmpty() ? admitted : exact;
		Identifier concept = candidates.get(random.nextInt(candidates.size()));

		return lexicon.get(concept).map(entry -> entry.formOrWiden(form));
	}
}
