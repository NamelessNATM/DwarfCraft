package com.dwarfcraft.sim.text;

import com.dwarfcraft.DwarfCraft;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

/**
 * The token vocabulary of §2.2: a subject, the language tables, and three authored sets.
 *
 * <table>
 *   <caption>Tokens</caption>
 *   <tr><td>{@code [NAME]}</td><td>the subject, verbatim</td></tr>
 *   <tr><td>{@code [NO_ART_NAME]}</td><td>the subject with a leading article stripped</td></tr>
 *   <tr><td>{@code [ANY_PRONOUN]}</td><td>uniform over the {@code dwarfcraft:pronoun} set</td></tr>
 *   <tr><td>{@code [ANY_AGE]}</td><td>uniform over the {@code dwarfcraft:age_term} set</td></tr>
 *   <tr><td>{@code [ADJ]}, {@code [NOUN]}</td><td>the language tables</td></tr>
 *   <tr><td>{@code [PHRASE]}</td><td>uniform over the {@code dwarfcraft:phrase} set</td></tr>
 * </table>
 *
 * <p>Pronouns, age terms and phrases are authored text sets rather than lists in Java, so a language
 * pack that needs a different pronoun inventory ships one file (§1.8). Phrases are themselves
 * written in tokens — {@code The [ADJ] [NOUN]} — which is the ordinary case that
 * {@link TokenSubstituter} loops for.
 *
 * <p>Case is not adjusted. A word arrives from the tables as the lexicon spells it, lowercase, and
 * the authored line supplies its own capitals. Title-casing a finished line is display work and
 * belongs with the renderer that produces the displayed string, not here.
 *
 * <p>A subject of the literal text {@code [NOUN]} is not a special case in this class and must not
 * become one: it resolves into the line as text, and the next pass turns it into a random noun. That
 * is the whole of §2.2's fallback for a work with nothing to be titled after.
 */
public record StandardTokens(String subject, WordTables words, TextSets sets) implements TokenSource {
	public static final Identifier PRONOUNS = DwarfCraft.id("pronoun");
	public static final Identifier AGE_TERMS = DwarfCraft.id("age_term");
	public static final Identifier PHRASES = DwarfCraft.id("phrase");

	public StandardTokens {
		Objects.requireNonNull(subject, "subject");
		Objects.requireNonNull(words, "words");
		Objects.requireNonNull(sets, "sets");

		if (subject.isBlank()) {
			throw new IllegalArgumentException("blank title subject; a caller with nothing to name "
					+ "passes the literal token [NOUN] and gets a random one (§2.2)");
		}
	}

	@Override
	public Optional<String> resolve(String token, RandomSource random) {
		Objects.requireNonNull(random, "random");

		return switch (token) {
			case "NAME" -> Optional.of(subject);
			case "NO_ART_NAME" -> Optional.of(withoutArticle(subject));
			case "ANY_PRONOUN" -> pick(PRONOUNS, random);
			case "ANY_AGE" -> pick(AGE_TERMS, random);
			case "PHRASE" -> pick(PHRASES, random);
			case "ADJ" -> words.adjective(random);
			case "NOUN" -> words.noun(random);
			default -> Optional.empty();
		};
	}

	private Optional<String> pick(Identifier set, RandomSource random) {
		// A missing set is empty, not a throw (§2.2): the slot survives as literal text naming the
		// set a pack failed to ship, which is more use than a crash or a hole.
		return sets.get(set).map(lines -> lines.pick(random));
	}

	/**
	 * {@code The Sun Sets on Kragspire} is a title; {@code Better The Fortress} is not. Only English
	 * articles, and only a leading one — this is the token's whole job, and a general article-aware
	 * grammar belongs to the renderer if it is ever wanted.
	 */
	private static String withoutArticle(String subject) {
		for (String article : new String[] {"the ", "an ", "a "}) {
			if (subject.length() > article.length()
					&& subject.substring(0, article.length()).toLowerCase(Locale.ROOT).equals(article)) {
				return subject.substring(article.length());
			}
		}

		return subject;
	}
}
