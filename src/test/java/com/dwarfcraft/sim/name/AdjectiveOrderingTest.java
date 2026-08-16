package com.dwarfcraft.sim.name;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.lexicon.Lexicon;
import com.dwarfcraft.sim.lexicon.LexiconEntry;
import com.dwarfcraft.sim.lexicon.PaletteSet;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * <b>§S10.11 and §S10.16(1), (5).</b> The higher ordering value takes the outer adjective slot,
 * and the swap that puts it there moves the two parts and changes nothing else.
 *
 * <p><b>Forced, not sampled.</b> §S10.12 puts a firing at roughly one name in seven hundred and a
 * founding at well under one visible firing per world — so composing worlds and looking cannot
 * distinguish a working rule from one that never runs, and that is what decides how this closes. The
 * gates are handed in through the package-private entry so every name here carries both adjectives,
 * and the pool is two words wide so both draw orders arrive in a few hundred names rather than in a
 * few hundred thousand.
 *
 * <p><b>Two lexicons, identical but for the values.</b> {@link #ORDERED} orders its two adjectives
 * apart; {@link #TIED} gives them the same value, which §S10.11 resolves by leaving draw order alone.
 * Two streams on the same seed therefore draw the same words in the same order, and the tied name is
 * the pre-swap reading of the ordered one — which is what makes the second test a comparison rather
 * than a restatement of what the composer just did.
 *
 * <p>Both draws are independent, so a name can draw the same word twice. Those are dropped where a
 * test is about the order of two <em>different</em> words, and counted where it is about how often
 * that case arrives at all.
 */
class AdjectiveOrderingTest {
	private static final Identifier DWARVISH = id("dwarvish");

	private static final Identifier LOST = id("lost");
	private static final Identifier BLACK = id("black");

	/** §S10.11's own example pair: abstract sits farthest out, colour closest to the noun. */
	private static final Lexicon ORDERED = lexicon(7, 1);

	/** The same two words with nothing to separate them, which §S10.11 resolves as draw order. */
	private static final Lexicon TIED = lexicon(2, 2);

	/** Both adjectives, no prefix: the two adjacent parts the swap acts on, and nothing between. */
	private static final Optional<FullForm> BOTH_ADJECTIVES =
			Optional.of(new FullForm(0, true, true, false, 0));

	private static final int SEED = 23;
	private static final int NAMES = 400;

	/**
	 * <b>§S10.16(1).</b> The outer slot holds the higher value, over every name that draws both words.
	 *
	 * <p>Mutation-checked by hand: with the swap reverted this fails. The tied lexicon is drawn
	 * alongside to show why it has to — the draws themselves produce both orders, so "the abstract
	 * word is always outermost" is not something the draw could have delivered on its own.
	 */
	@Test
	void theHigherValueTakesTheOuterSlot() {
		List<List<Identifier>> ordered = adjectivePairs(ORDERED);
		int both = 0;

		for (List<Identifier> pair : ordered) {
			if (pair.get(0).equals(pair.get(1))) {
				continue;
			}

			both++;
			assertEquals(List.of(LOST, BLACK), pair,
					"the lower value sat outside the higher one; §S10.11 puts the abstract word farther "
							+ "from the noun than the colour");
		}

		assertTrue(both > NAMES / 8,
				"only " + both + " of " + NAMES + " names drew two different adjectives, so the "
						+ "assertion above ran on almost nothing");

		assertEquals(Set.of(List.of(LOST, BLACK), List.of(BLACK, LOST)),
				new HashSet<>(adjectivePairs(TIED).stream()
						.filter(pair -> !pair.get(0).equals(pair.get(1))).toList()),
				"the draws themselves only ever produced one order, so the assertion above would hold "
						+ "with no swap at all and proves nothing about the swap");
	}

	/**
	 * <b>§S10.16(5).</b> The reorder is a reorder: same two concepts, same part count, same slots.
	 *
	 * <p>§S10.6 struck the guard originally asked for here — that the swap move the record rather than
	 * a bare word id — because a part is already a record and that defect cannot be written. What can
	 * still be written is a reorder that drops a part or duplicates one, and that is what this holds
	 * the ordered name against: the same draws, read without the ordering rule.
	 */
	@Test
	void theReorderChangesNothingButOrder() {
		RandomSource orderedStream = RandomSource.create(SEED);
		RandomSource drawnStream = RandomSource.create(SEED);

		for (int i = 0; i < NAMES; i++) {
			List<Name.Part> ordered = compose(ORDERED, orderedStream).parts();
			List<Name.Part> drawn = compose(TIED, drawnStream).parts();

			assertEquals(drawn.size(), ordered.size(),
					"name " + i + " composed a different number of parts than it drew");

			assertEquals(drawn.stream().map(Name.Part::partOfSpeech).toList(),
					ordered.stream().map(Name.Part::partOfSpeech).toList(),
					"name " + i + " moved a part out of the slot sequence rather than moving the two "
							+ "adjectives past each other");

			assertEquals(multiset(drawn), multiset(ordered),
					"name " + i + " dropped or duplicated a part: the ordered name is not the drawn "
							+ "one rearranged");

			assertEquals(drawn.subList(2, drawn.size()), ordered.subList(2, ordered.size()),
					"name " + i + " disturbed the parts after the two adjectives");
		}
	}

	/**
	 * A word drawn into an adjective slot need not be adjective-capable — §S10.4 drops the usage
	 * filter rather than leave the table empty — and such a word carries no ordering value (§S10.11).
	 * An absent value is not a claim of zero, so both slots are guarded before either value is read
	 * and the pair keeps draw order.
	 */
	@Test
	void anAdjectiveWithNoOrderingValueLeavesDrawOrder() {
		Lexicon unordered = Lexicon.of(Map.of(
				LOST, new LexiconEntry(Map.of(id("noun"), "lost"), Set.of(id("adjective")), Set.of(),
						Optional.empty()),
				BLACK, adjective("black", 1),
				id("door"), noun("door")));

		Set<List<Identifier>> orders = new HashSet<>(adjectivePairs(unordered));

		assertTrue(orders.contains(List.of(BLACK, LOST)),
				"the word with no value never stayed in the inner slot, so its absent value was read "
						+ "as a number below the colour's 1 rather than as no ordering at all");

		assertTrue(orders.contains(List.of(LOST, BLACK)),
				"the word with no value never stayed in the outer slot either, so the pair is being "
						+ "reordered on a value one of them does not have");
	}

	/** The two adjective concepts, in slot order, for {@link #NAMES} names off one seeded stream. */
	private static List<List<Identifier>> adjectivePairs(Lexicon lexicon) {
		RandomSource random = RandomSource.create(SEED);
		List<List<Identifier>> pairs = new ArrayList<>(NAMES);

		for (int i = 0; i < NAMES; i++) {
			List<Name.Part> parts = compose(lexicon, random).parts();

			assertEquals(List.of(id("adjective"), id("adjective"), id("name_noun"), id("of_x")),
					parts.stream().map(Name.Part::partOfSpeech).toList(),
					"name " + i + " did not compose the two adjacent adjective slots this is about");

			pairs.add(parts.subList(0, 2).stream().map(Name.Part::concept).toList());
		}

		return pairs;
	}

	/** The parts as a multiset: a duplicated part is a defect here, and a set would hide it. */
	private static List<String> multiset(List<Name.Part> parts) {
		return parts.stream().map(Name.Part::toString).sorted().toList();
	}

	private static Name compose(Lexicon lexicon, RandomSource random) {
		return NameComposer.compose(lexicon, PaletteSet.UNRESTRICTED, DWARVISH, NameTypes.REGION,
				NameShape.FULL_FORM_ONLY, BOTH_ADJECTIVES, random);
	}

	/** Two adjectives, plus a noun for the slots this is not about. */
	private static Lexicon lexicon(int lostDistance, int blackDistance) {
		return Lexicon.of(Map.of(
				LOST, adjective("lost", lostDistance),
				BLACK, adjective("black", blackDistance),
				id("door"), noun("door")));
	}

	private static LexiconEntry adjective(String word, int distance) {
		return new LexiconEntry(Map.of(id("noun"), word, id("adjective"), word),
				Set.of(id("adjective")), Set.of(), Optional.of(distance));
	}

	private static LexiconEntry noun(String word) {
		return new LexiconEntry(Map.of(id("noun"), word),
				Set.of(id("name_noun"), id("of_x")), Set.of(), Optional.empty());
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}
}
