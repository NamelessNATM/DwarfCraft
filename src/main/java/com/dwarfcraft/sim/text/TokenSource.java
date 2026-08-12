package com.dwarfcraft.sim.text;

import net.minecraft.util.RandomSource;

import java.util.Optional;

/**
 * What the {@code [TOKEN]} slots in a line stand for. One of these plus a line is everything
 * {@link TokenSubstituter} needs; the substituter itself knows no token names at all, which is what
 * lets a system add a vocabulary of its own without touching this package (§2.2).
 *
 * <p>Resolution is per occurrence, not per token: two {@code [NOUN]} slots in one line ask twice and
 * are entitled to two different nouns. Implementations must therefore draw from {@code random} and
 * from nothing else, so the same seed rebuilds the same line.
 *
 * <p>A returned value may itself contain tokens. That is not an accident to be defended against —
 * the self-referential fallback of §2.2 is exactly this, and substitution loops for it.
 */
@FunctionalInterface
public interface TokenSource {
	/**
	 * The text for {@code token}, or empty if this vocabulary does not define it.
	 *
	 * @param token the token name without its brackets — {@code NAME}, not {@code [NAME]}
	 * @return never blank; a token that resolves to nothing is a hole in the line, so a vocabulary
	 *         with no word for something must widen rather than return an empty string
	 */
	Optional<String> resolve(String token, RandomSource random);
}
