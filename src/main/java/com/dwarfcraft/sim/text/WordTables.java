package com.dwarfcraft.sim.text;

import net.minecraft.util.RandomSource;

import java.util.Optional;

/**
 * The language tables (§5.3) as this package needs them: a word, drawn under whatever culture filter
 * the caller is composing for.
 *
 * <p>An interface rather than the lexicon itself so nothing here depends on the lexicon, the
 * grammar or the renderers. A caller with no tables — a test, or a system substituting into a line
 * that has no {@code [ADJ]} in it — passes {@link #NONE}.
 */
public interface WordTables {
	/**
	 * No tables at all. {@code [ADJ]} and {@code [NOUN]} then resolve to nothing and survive
	 * substitution as literal text, which is visible in the result rather than silently blank.
	 */
	WordTables NONE = new WordTables() {
		@Override
		public Optional<String> adjective(RandomSource random) {
			return Optional.empty();
		}

		@Override
		public Optional<String> noun(RandomSource random) {
			return Optional.empty();
		}
	};

	/** An adjective, or empty if these tables hold none. Never blank. */
	Optional<String> adjective(RandomSource random);

	/** A noun, or empty if these tables hold none. Never blank. */
	Optional<String> noun(RandomSource random);
}
