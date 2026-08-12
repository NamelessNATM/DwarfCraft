package com.dwarfcraft.sim.text;

import net.minecraft.util.RandomSource;

import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Fills the {@code [TOKEN]} slots in one authored line (§2.2).
 *
 * <h2>It loops, and that is load-bearing</h2>
 * A substituted value may itself contain tokens, so a pass runs over the result of the previous
 * pass until one changes nothing. Single-pass substitution passes every casual test — the shipped
 * title lines all resolve in one pass — and silently breaks two things: the self-referential
 * fallback of §2.2, where a work with no titleable reference is given the literal text
 * {@code [NOUN]} as its subject and expects the next pass to turn it into a random noun, and the
 * authored phrase banks, whose lines are themselves written in tokens.
 *
 * <p>A value is not rescanned within the pass that produced it, only by the next one. That keeps
 * each pass a plain scan of a fixed string, and costs nothing: the passes are bounded and short.
 *
 * <h2>Unknown versus circular</h2>
 * A token the vocabulary does not define is left alone, brackets and all. The line still renders,
 * and the unfilled slot names the token that was missing — which is what a datapack author needs to
 * see, and what a title with a hole in it would not tell them.
 *
 * <p>A token that keeps producing tokens is different: it never converges, so it throws rather than
 * looping forever or truncating to whatever the cap happened to leave. That is a defect in the data
 * (a lexicon word that is literally {@code [NOUN]}, a phrase that contains itself) and dev builds
 * fail loudly on it.
 */
public final class TokenSubstituter {
	/**
	 * Uppercase and underscores only, so a stray {@code [1]} or {@code [see p. 4]} in authored prose
	 * is text rather than a slot.
	 */
	private static final Pattern TOKEN = Pattern.compile("\\[([A-Z][A-Z0-9_]*)]");

	/**
	 * Nesting depth allowed before a line is called circular. Authored nesting is one or two deep —
	 * a phrase holding an adjective — and the fallback is one. Anything past this is not deep
	 * authoring, it is a cycle.
	 */
	private static final int MAX_PASSES = 8;

	private TokenSubstituter() {
	}

	/**
	 * {@code line} with every token {@code tokens} defines replaced, repeatedly, until no
	 * substitution is left to make.
	 *
	 * @throws IllegalStateException if substitution does not converge within {@link #MAX_PASSES}
	 */
	public static String substitute(String line, TokenSource tokens, RandomSource random) {
		Objects.requireNonNull(line, "line");
		Objects.requireNonNull(tokens, "tokens");
		Objects.requireNonNull(random, "random");

		String text = line;

		for (int pass = 0; pass < MAX_PASSES; pass++) {
			String next = onePass(text, tokens, random);

			// Reference equality: onePass returns its argument when it replaced nothing, so this is
			// "no slot was filled", not "the result happened to read the same".
			if (next == text) {
				return text;
			}

			text = next;
		}

		throw new IllegalStateException("token substitution did not converge in " + MAX_PASSES
				+ " passes; a token expands to itself. Line: " + line + " — reached: " + text);
	}

	/**
	 * The token names {@code line} has slots for, in the order they appear, without resolving any
	 * of them.
	 *
	 * <p>For a caller that has to decide whether it can fill a line before it picks one — §2.3's
	 * narrator drops the lines that reach for a slot its knower may not speak. Sees exactly what
	 * {@link #substitute} would see, which is the point of it living here: a second regex somewhere
	 * else would drift from this one and the drift would show up as a line that was picked and then
	 * could not be filled.
	 */
	public static Set<String> tokensIn(String line) {
		Objects.requireNonNull(line, "line");

		Set<String> tokens = new LinkedHashSet<>();
		Matcher matcher = TOKEN.matcher(line);

		while (matcher.find()) {
			tokens.add(matcher.group(1));
		}

		return tokens;
	}

	/** One scan. Returns its argument unchanged, by identity, if no token resolved. */
	private static String onePass(String text, TokenSource tokens, RandomSource random) {
		Matcher matcher = TOKEN.matcher(text);
		StringBuilder out = null;

		while (matcher.find()) {
			Optional<String> value = tokens.resolve(matcher.group(1), random);

			if (value.isEmpty()) {
				// Unknown token: leave it in place. Not a replacement, so it cannot keep the loop
				// alive — a line of nothing but unknown tokens converges on the first pass.
				continue;
			}

			if (out == null) {
				out = new StringBuilder(text.length());
			}

			// Quoted: a word containing $ or \ is a word, not a group reference.
			matcher.appendReplacement(out, Matcher.quoteReplacement(require(matcher.group(1), value)));
		}

		if (out == null) {
			return text;
		}

		matcher.appendTail(out);
		return out.toString();
	}

	private static String require(String token, Optional<String> value) {
		String text = value.get();

		if (text.isBlank()) {
			// A blank fill is a hole in the line that no later pass can see. §2.2's rule is that a
			// vocabulary widens instead, so this is the vocabulary being broken, not the line.
			throw new IllegalStateException("token [" + token + "] resolved to blank text");
		}

		return text;
	}
}
