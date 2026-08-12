package com.dwarfcraft.sim.title;

import com.dwarfcraft.sim.name.NameRenderer;
import com.dwarfcraft.sim.text.StandardTokens;
import com.dwarfcraft.sim.text.TextSet;
import com.dwarfcraft.sim.text.TextSets;
import com.dwarfcraft.sim.text.TokenSubstituter;
import com.dwarfcraft.sim.text.WordTables;

import net.minecraft.util.RandomSource;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * A {@link TitleTuple} as text, for one observer (§2.2). The other half of storing a title as
 * choices: the string exists here and is never written back.
 *
 * <p>Held per observer, not per work — the same tuple through a renderer holding a different
 * {@link NameRenderer} is the same title read in another tongue, which is the whole reason the
 * string is made at display.
 *
 * <h2>Casing is applied here</h2>
 * Words from the lexicon arrive as the lexicon spells them, lowercase, and an authored line supplies
 * its own capitals — so a finished line reads <em>the Fortress, Young and fiery</em> until something
 * cases it. That something is this class, alongside the name renderer's own capitalisation rules
 * (§S10.5), and deliberately not {@link TokenSubstituter}: a substituter that cased its output would
 * be assuming everything it fills is a title, and it fills sentence banks and prose too (§2.3).
 *
 * <p>The rules are English, like the article stripping in {@link StandardTokens}. Both belong in the
 * language tables the day a second written language exists; neither is worth a table before then,
 * and keeping them in the two renderers rather than scattered is what makes that move one change.
 */
public record TitleRenderer(NameRenderer names, WordTables words, TextSets sets) {
	/**
	 * The line for a tuple whose <em>set</em> is gone — the whole file, not just its line. The
	 * subject alone, which is a shipped title line in its own right.
	 *
	 * <p>The last resort, not the ordinary repair: a title reduced to a bare subject has lost the
	 * register the phrasing existed to give it, so it is what happens only when there is no set left
	 * to re-roll in. §S10.4 says widen rather than throw, and the subject survives a deleted file
	 * because it is stored on the tuple rather than in one.
	 */
	private static final String SUBJECT_ONLY = "[NAME]";

	/**
	 * Words a title leaves lowercase mid-line. Never forced down — an authored capital is the
	 * author's decision — so this only stops <em>The Sun Sets On Kragspire</em>.
	 */
	private static final Set<String> MINOR_WORDS = Set.of(
			"a", "an", "the", "and", "or", "nor", "but", "as", "if", "of", "on", "in", "at", "by",
			"to", "for", "from", "into", "over", "under", "with", "upon", "than", "that");

	public TitleRenderer {
		Objects.requireNonNull(names, "names");
		Objects.requireNonNull(words, "words");
		Objects.requireNonNull(sets, "sets");
	}

	/** Never blank: every path here widens rather than empties (§S10.4). */
	public String render(TitleTuple title) {
		Objects.requireNonNull(title, "title");

		// Seeded from the tuple, so a title reads the same every time it is looked at. A fresh
		// stream here would re-roll the line's adjectives on every render.
		RandomSource random = RandomSource.create(title.seed());
		String subject = title.subject().subject(names, sets);
		String filled = TokenSubstituter.substitute(line(title, random),
				new StandardTokens(subject, words, sets), random);

		return cased(filled);
	}

	/**
	 * The authored line this title chose, or another line of the same set if a pack has since
	 * rewritten or deleted it.
	 *
	 * <p><b>Re-rolled, not dropped.</b> The set is the register — an instruction manual's phrasings
	 * are not an art book's — and a title that fell back to its bare subject would keep the subject
	 * and lose exactly the thing the phrasing was for. The re-roll draws from the tuple's own seed,
	 * so it is as reproducible as the original pick was and the book keeps one title rather than a
	 * new one per reader.
	 *
	 * <p>Two edits are therefore distinguishable to a stored title, which is right: a line reworded
	 * is a line the author retired, and a line inserted is not about this title at all
	 * ({@link com.dwarfcraft.sim.text.TextSet#keyOf}).
	 */
	private String line(TitleTuple title, RandomSource random) {
		Optional<TextSet> set = sets.get(title.set());

		if (set.isEmpty()) {
			return SUBJECT_ONLY;
		}

		return set.get().byKey(title.lineKey()).orElseGet(() -> set.get().pick(random));
	}

	/**
	 * Title case: every word's first letter, except a minor word that is neither first nor last.
	 *
	 * <p>Splits on single spaces and rejoins the same way, so a subject that already contains spaces
	 * — a two-part name, a noun phrase — is cased word by word like any other and nothing is
	 * inserted between them ({@link TextSet} lines concatenate nothing, and neither does this).
	 */
	private static String cased(String line) {
		List<String> parts = List.of(line.split(" ", -1));
		StringBuilder out = new StringBuilder(line.length());

		for (int i = 0; i < parts.size(); i++) {
			String word = parts.get(i);

			if (i > 0) {
				out.append(' ');
			}

			out.append(i == 0 || i == parts.size() - 1 || !isMinor(word) ? upperFirstLetter(word) : word);
		}

		return out.toString();
	}

	/** Punctuation does not make a word major: {@code and,} is still {@code and}. */
	private static boolean isMinor(String word) {
		StringBuilder letters = new StringBuilder(word.length());

		for (int i = 0; i < word.length(); i++) {
			if (Character.isLetter(word.charAt(i))) {
				letters.append(word.charAt(i));
			}
		}

		return MINOR_WORDS.contains(letters.toString().toLowerCase(Locale.ROOT));
	}

	/** The first <em>letter</em>, not the first character: {@code '[NAME]!'} opens on a quote. */
	private static String upperFirstLetter(String word) {
		for (int i = 0; i < word.length(); i++) {
			char at = word.charAt(i);

			if (Character.isLetter(at)) {
				return word.substring(0, i) + Character.toUpperCase(at) + word.substring(i + 1);
			}
		}

		return word;
	}
}
