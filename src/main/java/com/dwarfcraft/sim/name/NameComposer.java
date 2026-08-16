package com.dwarfcraft.sim.name;

import com.dwarfcraft.DwarfCraft;
import com.dwarfcraft.sim.lexicon.Lexicon;
import com.dwarfcraft.sim.lexicon.LexiconEntry;
import com.dwarfcraft.sim.lexicon.PaletteSet;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Builds a name out of concepts (§S10.3): the composing half of the naming system, whose rendering
 * half is {@link NativeRenderer} and {@link EnglishRenderer}.
 *
 * <p><b>No slot ever holds a string.</b> What comes out is the tuple — a language, a name type and
 * concept ids tagged with parts of speech — and the text of it is a rendering decision made where
 * it is displayed. That is §S10.1's whole point and the reason this returns a {@link Name} rather
 * than a formatted one.
 *
 * <p><b>Which slots a name gets is a draw, not a caller's choice.</b> {@link NameShape} selects the
 * shape from the name type's row (§S10.7) and {@link FullForm} the gates inside the descriptive
 * form (§S10.14) — so the seven slots of {@link #SLOTS} are filled by rate rather than by whoever
 * asked for the name. A person still gets the compound pair, because that is what §S10.7's class-A
 * row gives them.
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
	/**
	 * Every slot a name can carry, in the order they occupy when present (§S10.6). Also their
	 * part-of-speech tags (§S10.2) and their palette keys, which is why a slot is one id and not
	 * three.
	 *
	 * <p><b>An ordered list, not a tuple.</b> A shape takes a sublist of this; an omitted slot is
	 * absent from the parts rather than held as an empty one, so old two-part names are still
	 * exactly what this composes for a person and render identically (§S10.6).
	 *
	 * <p><b>The adjective slot appears twice</b>, and that is the whole of what distinguishes the
	 * outer adjective from the inner one: both draw the same pool, and R6 found that pool's parts
	 * vector can only hold {@code ADJ}, so "outer" and "inner" are first-and-second-in-order rather
	 * than two named roles. §S10.11's swap is therefore a reordering of two adjacent parts.
	 *
	 * <p><b>{@code name_noun} is a word pool, not a role.</b> It is DF's pool 2, drawn into the head
	 * noun here and into a given name when one lands (§S10.15) — so the eligibility on each concept
	 * answers "can this word be the noun a name is built around", which is a question a second slot
	 * will ask the same way rather than needing its own flag.
	 */
	static final List<Identifier> SLOTS = List.of(
			DwarfCraft.id("front_compound"),
			DwarfCraft.id("rear_compound"),
			DwarfCraft.id("adjective"),
			DwarfCraft.id("adjective"),
			DwarfCraft.id("the_x"),
			DwarfCraft.id("name_noun"),
			DwarfCraft.id("of_x"));

	private static final Identifier FRONT_COMPOUND = SLOTS.get(0);
	private static final Identifier REAR_COMPOUND = SLOTS.get(1);
	private static final Identifier ADJECTIVE = SLOTS.get(2);
	private static final Identifier THE_X = SLOTS.get(4);
	private static final Identifier NAME_NOUN = SLOTS.get(5);
	private static final Identifier OF_X = SLOTS.get(6);

	private NameComposer() {
	}

	/**
	 * A person's name in {@code language}, drawn from the whole lexicon.
	 *
	 * <p>What a people with no culture behind it gets. Cultures carry the palettes that narrow this
	 * (§S10.3); until one is in scope, drawing from everything is the documented meaning of "no
	 * palette" rather than a stand-in for one.
	 */
	public static Name person(Lexicon lexicon, Identifier language, NameGrammar grammar,
			RandomSource random) {
		return person(lexicon, PaletteSet.UNRESTRICTED, language, grammar, random);
	}

	/**
	 * A person's name in {@code language}, filtered by {@code palettes} (§S10.3).
	 *
	 * <p><b>The shape comes from {@code grammar}, not from here.</b> This knows only which row to
	 * read — §S10.7 puts a figure in {@link NameTypes#PERSON} — and the row decides the slots. A pack
	 * that retunes the person row retunes what people are called, which is the whole reason the row is
	 * content; a shape hardcoded at this call would have made that row read-only for figures and for
	 * nothing else.
	 */
	public static Name person(Lexicon lexicon, PaletteSet palettes, Identifier language,
			NameGrammar grammar, RandomSource random) {
		return compose(lexicon, palettes, language, NameTypes.PERSON, grammar, random);
	}

	/**
	 * A name of {@code nameType}, with its shape and its slots drawn from {@code random} (§S10.7,
	 * §S10.14).
	 *
	 * @throws IllegalArgumentException if no pack declares {@code nameType}. {@link NameGrammar} does
	 *         not widen an unknown row, and neither does this.
	 */
	public static Name compose(Lexicon lexicon, PaletteSet palettes, Identifier language,
			Identifier nameType, NameGrammar grammar, RandomSource random) {
		Objects.requireNonNull(grammar, "grammar");
		Objects.requireNonNull(random, "random");

		NameShape shape = NameShape.select(grammar.of(nameType), random);

		return compose(lexicon, palettes, language, nameType, shape, gates(shape, random), random);
	}

	/**
	 * A beast's name, drawn from the whole lexicon: a compound, and then {@link Epithets}'s dice on
	 * top of it (§S10.10).
	 *
	 * <p><b>This does not read the grammar table, and that is the design rather than an omission.</b>
	 * The epithet layer is the second of §S10.10's two grammars: the compound is drawn first and
	 * unconditionally, and the layer then keeps it, garnishes it, or wipes it. A
	 * {@code dwarfcraft:beast} row would give the same question two answers — the row's shape draw
	 * and the layer's — and the weaker of the two would be the one nobody noticed had drifted.
	 *
	 * <p>Beasts come out of the wilds (§A6.5) and are the only live consumer of the layer (§S10.10).
	 */
	public static Name beast(Lexicon lexicon, Identifier language, RandomSource random) {
		return beast(lexicon, PaletteSet.UNRESTRICTED, language, random);
	}

	/** A beast's name, filtered by {@code palettes} (§S10.3). */
	public static Name beast(Lexicon lexicon, PaletteSet palettes, Identifier language,
			RandomSource random) {
		Objects.requireNonNull(random, "random");

		Name compound = compose(lexicon, palettes, language, NameTypes.BEAST,
				NameShape.COMPOUND_ONLY, Optional.empty(), random);
		NameShape epithet = Epithets.draw(random);

		return layer(lexicon, palettes, compound, epithet, gates(epithet, random), random);
	}

	/**
	 * A name with the shape and the gates already decided.
	 *
	 * <p>Package-private, and this is the seam §S10.12 argues the entry closes on: the inner adjective
	 * and the prefix land far too rarely to be reached by composing names and looking, so a test
	 * hands {@code gates} the case it wants rather than generating worlds until one appears.
	 *
	 * <p><b>Only the slots the pool rule names take a table.</b> The head noun, the adjectives and
	 * the of-phrase resolve their palette as one of §S10.8's two tables; the compound pair and the
	 * prefix resolve it the way every slot did before, as the three-stage narrowing. Entry 5d decides
	 * which table those draw from and nothing else of it is in scope here — picking one to look
	 * consistent would be authoring that answer rather than leaving it open.
	 */
	static Name compose(Lexicon lexicon, PaletteSet palettes, Identifier language,
			Identifier nameType, NameShape shape, Optional<FullForm> gates, RandomSource random) {
		Objects.requireNonNull(lexicon, "lexicon");
		Objects.requireNonNull(palettes, "palettes");
		Objects.requireNonNull(language, "language");
		Objects.requireNonNull(nameType, "nameType");
		Objects.requireNonNull(shape, "shape");
		Objects.requireNonNull(random, "random");
		requireGatesFor(shape, gates);

		List<Name.Part> parts = new ArrayList<>(SLOTS.size());

		if (shape.compound()) {
			parts.add(part(lexicon, palettes, FRONT_COMPOUND, random));
			parts.add(part(lexicon, palettes, REAR_COMPOUND, random));
		}

		gates.ifPresent(full -> descriptive(lexicon, palettes, parts, full, random));

		return new Name(language, nameType, parts);
	}

	/**
	 * §S10.10's layering, applied to a name that is already a bare compound: slots 2–6 drawn on top of
	 * slots 0/1, which {@code epithet} then either keeps or wipes.
	 *
	 * <p><b>Slots 0/1 are never re-drawn here, structurally.</b> This appends to the parts it was
	 * handed and has no path to {@code FRONT_COMPOUND} or {@code REAR_COMPOUND} at all — the layered
	 * arm carries the same two concepts the compound arrived with, and the epithet-only arm carries
	 * neither. That is §S10.10's "layers on top of an existing compound", and re-drawing them would be a
	 * different beast with the same name type rather than the same beast with an epithet.
	 *
	 * <p><b>The epithet-only arm is intended output (§S10.10)</b>, not a degenerate case to guard: DF's
	 * reset block wipes the personal name outright and the result is <i>the Blessed Sword of
	 * Legends</i> with nothing in front of it. Adopted unchanged, because a beast whose name is only
	 * an epithet reads as a beast rather than as a person.
	 *
	 * <p>Package-private, and the seam is the same one {@link #compose} exposes: the arm and the
	 * gates are handed in so a test can force the epithet-only case and the rare slots inside it
	 * rather than composing beasts until one appears (§S10.12).
	 *
	 * @throws IllegalArgumentException if {@code compound} carries anything but the compound pair.
	 *         Layering onto a name that already has a descriptive form would emit a second article
	 *         and a second head noun, and the shape it produces is not one §S10.7's algebra has.
	 */
	static Name layer(Lexicon lexicon, PaletteSet palettes, Name compound, NameShape epithet,
			Optional<FullForm> gates, RandomSource random) {
		Objects.requireNonNull(lexicon, "lexicon");
		Objects.requireNonNull(palettes, "palettes");
		Objects.requireNonNull(compound, "compound");
		Objects.requireNonNull(epithet, "epithet");
		Objects.requireNonNull(random, "random");
		requireGatesFor(epithet, gates);
		requireBareCompound(compound);

		if (!epithet.fullForm()) {
			return compound;
		}

		List<Name.Part> parts = new ArrayList<>(SLOTS.size());

		if (epithet.compound()) {
			parts.addAll(compound.parts());
		}

		descriptive(lexicon, palettes, parts, gates.orElseThrow(), random);
		return new Name(compound.language(), compound.nameType(), parts);
	}

	/** Slots 2–6, appended to whatever {@code parts} already holds. */
	private static void descriptive(Lexicon lexicon, PaletteSet palettes, List<Name.Part> parts,
			FullForm full, RandomSource random) {
		if (full.adjective()) {
			parts.add(part(lexicon, palettes, ADJECTIVE, full.adjectiveTable(), random));
		}

		if (full.secondAdjective()) {
			parts.add(part(lexicon, palettes, ADJECTIVE, FullForm.SECOND_ADJECTIVE_TABLE, random));
			order(lexicon, parts, parts.size() - 2);
		}

		if (full.prefix()) {
			parts.add(part(lexicon, palettes, THE_X, random));
		}

		parts.add(part(lexicon, palettes, NAME_NOUN, full.nounTable(), random));
		parts.add(part(lexicon, palettes, OF_X, full.ofTable(), random));
	}

	/** The gates a shape needs, drawn only where the descriptive form is one of its slots. */
	private static Optional<FullForm> gates(NameShape shape, RandomSource random) {
		return shape.fullForm() ? Optional.of(FullForm.draw(random)) : Optional.empty();
	}

	private static void requireGatesFor(NameShape shape, Optional<FullForm> gates) {
		Objects.requireNonNull(gates, "gates");

		if (shape.fullForm() != gates.isPresent()) {
			throw new IllegalArgumentException(shape + " and gates " + (gates.isPresent()
					? "that would go undrawn" : "that the descriptive form needs and did not get"));
		}
	}

	private static void requireBareCompound(Name compound) {
		for (Name.Part part : compound.parts()) {
			if (!part.partOfSpeech().equals(FRONT_COMPOUND)
					&& !part.partOfSpeech().equals(REAR_COMPOUND)) {
				throw new IllegalArgumentException(part.partOfSpeech() + " is already on the name the "
						+ "epithet layer was handed; §S10.10 layers slots 2-6 onto a bare compound, and a "
						+ "name that has been through it once is not one (§S10.10)");
			}
		}
	}

	/**
	 * §S10.11's ordering, applied to the two adjacent adjective parts at {@code outer} and
	 * {@code outer + 1}: the higher ordering value ends up farther from the noun.
	 *
	 * <p><b>A reorder of two parts, not an assignment across two fields.</b> Both adjectives carry
	 * the same slot id and the same part of speech (§S10.6), so "outer" and "inner" are only
	 * first-and-second in list order — which is why this is a swap and why {@link Collections#swap}
	 * is the whole of it. The defect available here is a reorder that drops or duplicates a part;
	 * §S10.6's original guard, that the swap move the record rather than a bare word id, has nothing to
	 * catch because a part is already a record.
	 *
	 * <p><b>Both values are read only after both are known to be there.</b> Nothing structural
	 * guarantees an adjective slot got an adjective-capable concept: §S10.4's widening drops the
	 * usage filter rather than empty the table, so a pack can put a word with no adjective form — and
	 * therefore no ordering value (§S10.11) — in this slot. An absent value is not an ordering claim of
	 * zero, so it leaves draw order rather than sorting the word to one end. Absent <em>slots</em>
	 * need no guard: an omitted part is absent from the list, which is what DF's {@code -1} stands in
	 * for on its fixed-arity array (§S10.6).
	 *
	 * <p>The comparison is signed. Values are 1 to 7 and {@code LexiconEntry} range-checks them at
	 * load, so there is no wrap-around reading to preserve. On a tie there is no swap and the order
	 * is the draw's: our draws are seeded and scoped, so that is already deterministic.
	 */
	private static void order(Lexicon lexicon, List<Name.Part> parts, int outer) {
		Optional<Integer> outerDistance = adjectiveDistance(lexicon, parts.get(outer));
		Optional<Integer> innerDistance = adjectiveDistance(lexicon, parts.get(outer + 1));

		if (outerDistance.isEmpty() || innerDistance.isEmpty()) {
			return;
		}

		if (innerDistance.get() > outerDistance.get()) {
			Collections.swap(parts, outer, outer + 1);
		}
	}

	/** How far from the noun {@code part}'s concept sits, or empty if it does not order (§S10.11). */
	private static Optional<Integer> adjectiveDistance(Lexicon lexicon, Name.Part part) {
		return lexicon.get(part.concept()).flatMap(LexiconEntry::adjectiveDistance);
	}

	/** One part for a slot the pool rule says nothing about: the palette resolved as one table. */
	private static Name.Part part(Lexicon lexicon, PaletteSet palettes, Identifier slot,
			RandomSource random) {
		return new Name.Part(
				draw(lexicon, palettes.forSlot(slot).candidates(lexicon), slot, random), slot);
	}

	/** One part for a slot the pool rule places on {@code table} (§S10.8). */
	private static Name.Part part(Lexicon lexicon, PaletteSet palettes, Identifier slot, int table,
			RandomSource random) {
		return new Name.Part(
				draw(lexicon, palettes.forSlot(slot).candidates(lexicon, table), slot, random), slot);
	}

	/**
	 * One concept for {@code slot} out of {@code admitted}: the ones declaring themselves usable
	 * there.
	 *
	 * <p>The usage filter is dropped rather than allowed to empty the table. A concept's usage flags
	 * say where a name composer <em>should</em> put it, and a lexicon whose concepts all decline a
	 * slot is a pack that did not think about that slot — not a reason for the people it names to go
	 * nameless (§S10.4). The adjective slot is the one place that widening would produce garbage
	 * rather than a plainer name, and {@code LexiconLoader} refuses such a pack at load (§S10.13)
	 * instead of this dropping the fallback for one slot.
	 */
	private static Identifier draw(Lexicon lexicon, List<Identifier> admitted, Identifier slot,
			RandomSource random) {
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
