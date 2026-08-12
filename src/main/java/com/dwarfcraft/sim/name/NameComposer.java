package com.dwarfcraft.sim.name;

import com.dwarfcraft.DwarfCraft;
import com.dwarfcraft.sim.lexicon.Lexicon;
import com.dwarfcraft.sim.lexicon.Palette;
import com.dwarfcraft.sim.lexicon.PaletteSet;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Builds a name out of concepts (§S10.3): the composing half of the naming system, whose rendering
 * half is {@link NativeRenderer} and {@link EnglishRenderer}.
 *
 * <p><b>No slot ever holds a string.</b> What comes out is the tuple — a language, a name type and
 * concept ids tagged with parts of speech — and the text of it is a rendering decision made where
 * it is displayed. That is §S10.1's whole point and the reason this returns a {@link Name} rather
 * than a formatted one.
 *
 * <p><b>Two slots, and that is a person's name.</b> A front compound and a rear compound, which
 * render joined: {@code iron} + {@code oath} is Ironoath. Longer forms — an epithet, an "of the X"
 * — are not modelled yet, and adding one is a slot in the list here rather than a change to
 * anything that stores or renders a name.
 *
 * <p><b>The candidate table cannot be empty (§S10.4).</b> A slot draws from the concepts its
 * culture's palette admits <em>and</em> that declare themselves usable in that slot; if that
 * intersection is empty the usage filter is dropped, and if the palette admits nothing the lexicon
 * itself is the table. {@link Lexicon} refuses to be empty, so the bottom of that widening always
 * has something in it — which is what makes this total for every pack rather than only for
 * well-formed ones.
 *
 * <p>Pure, and drawn entirely from the stream it is handed: composing a name takes a fixed number of
 * draws from {@code random} and reads nothing else, so a region generated on a worker composes the
 * same names the same seed would compose anywhere.
 */
public final class NameComposer {
	/** What a person's name is a name of. Frozen: it is stored on every figure record. */
	public static final Identifier PERSON = DwarfCraft.id("person");

	/** The slots a person's name is made of, in order. Also their part-of-speech tags (§S10.2). */
	private static final List<Identifier> PERSON_SLOTS =
			List.of(DwarfCraft.id("front_compound"), DwarfCraft.id("rear_compound"));

	private NameComposer() {
	}

	/**
	 * A person's name in {@code language}, drawn from the whole lexicon.
	 *
	 * <p>What a people with no culture behind it gets. Cultures carry the palettes that narrow this
	 * (§S10.3); until one is in scope, drawing from everything is the documented meaning of "no
	 * palette" rather than a stand-in for one.
	 */
	public static Name person(Lexicon lexicon, Identifier language, RandomSource random) {
		return person(lexicon, PaletteSet.UNRESTRICTED, language, random);
	}

	/** A person's name in {@code language}, filtered by {@code palettes} (§S10.3). */
	public static Name person(Lexicon lexicon, PaletteSet palettes, Identifier language,
			RandomSource random) {
		Objects.requireNonNull(lexicon, "lexicon");
		Objects.requireNonNull(palettes, "palettes");
		Objects.requireNonNull(language, "language");
		Objects.requireNonNull(random, "random");

		List<Name.Part> parts = new ArrayList<>(PERSON_SLOTS.size());

		for (Identifier slot : PERSON_SLOTS) {
			parts.add(new Name.Part(draw(lexicon, palettes.forSlot(slot), slot, random), slot));
		}

		return new Name(language, PERSON, parts);
	}

	/**
	 * One concept for {@code slot}: admitted by the palette, and declaring itself usable there.
	 *
	 * <p>The usage filter is dropped rather than allowed to empty the table. A concept's usage flags
	 * say where a name composer <em>should</em> put it, and a lexicon whose concepts all decline a
	 * slot is a pack that did not think about that slot — not a reason for the people it names to go
	 * nameless (§S10.4).
	 */
	private static Identifier draw(Lexicon lexicon, Palette palette, Identifier slot,
			RandomSource random) {
		List<Identifier> admitted = palette.candidates(lexicon);
		List<Identifier> usable = new ArrayList<>(admitted.size());

		for (Identifier concept : admitted) {
			if (lexicon.get(concept).filter(entry -> entry.hasUsage(slot)).isPresent()) {
				usable.add(concept);
			}
		}

		List<Identifier> candidates = usable.isEmpty() ? admitted : usable;
		return candidates.get(random.nextInt(candidates.size()));
	}
}
