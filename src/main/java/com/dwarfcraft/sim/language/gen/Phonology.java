package com.dwarfcraft.sim.language.gen;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * What one generator key can sound like: the phoneme pools a minted language draws its inventory
 * from, and how many syllables its words run to.
 *
 * <p>The file is the key (§S11.2): {@code data/<ns>/dwarfcraft/language_generator/divine.json}
 * defines the one divine tongue a world mints, not a divine tongue per pantheon. Sharing is the
 * point — a hundred unrelated ciphers is a hundred registers nobody can learn (§S11.3).
 *
 * <p>Every pool is sampled rather than used whole. A language takes a handful of onsets out of a
 * broad pool, so two languages off the same key sound related but distinct — that is the phoneme
 * inventory, and it is what makes a cipher feel like a tongue instead of a scramble.
 *
 * @param onsets    consonants that can open a syllable
 * @param nuclei    vowels
 * @param codas     consonants that can close a syllable
 * @param patterns  syllable shapes, written over {@code C} and {@code V} ({@code CV},
 *                  {@code CVC}). A {@code C} before this syllable's vowel draws an onset, one
 *                  after it draws a coda.
 * @param syllables how many syllables a word runs to
 */
public record Phonology(Pool onsets, Pool nuclei, Pool codas, Pool patterns, SampleRange syllables) {
	public static final Codec<Phonology> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Pool.CODEC.fieldOf("onsets").forGetter(Phonology::onsets),
			Pool.CODEC.fieldOf("nuclei").forGetter(Phonology::nuclei),
			Pool.CODEC.fieldOf("codas").forGetter(Phonology::codas),
			Pool.CODEC.validate(Phonology::validatePatterns).fieldOf("patterns").forGetter(Phonology::patterns),
			SampleRange.CODEC.fieldOf("syllables").forGetter(Phonology::syllables))
			.apply(instance, Phonology::new));

	public Phonology {
		Objects.requireNonNull(onsets, "onsets");
		Objects.requireNonNull(nuclei, "nuclei");
		Objects.requireNonNull(codas, "codas");
		Objects.requireNonNull(patterns, "patterns");
		Objects.requireNonNull(syllables, "syllables");
	}

	/**
	 * A pool of options and how many of them one language keeps.
	 *
	 * @param options  everything this key could use. Never empty: a pool with nothing in it cannot
	 *                 fill the slot the syllable pattern asks for, and there is no wider fallback to
	 *                 widen to (§S10.4) — it is a broken generator file.
	 * @param sample   how many options a single language keeps. Clamped to the pool size at sample
	 *                 time, so asking for more than exists narrows the language rather than failing.
	 */
	public record Pool(List<String> options, SampleRange sample) {
		public static final Codec<Pool> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				Codec.STRING.listOf().validate(Pool::rejectEmpty).fieldOf("pool").forGetter(Pool::options),
				SampleRange.CODEC.fieldOf("sample").forGetter(Pool::sample))
				.apply(instance, Pool::new));

		public Pool {
			options = List.copyOf(options);
			Objects.requireNonNull(sample, "sample");

			if (options.isEmpty()) {
				throw new IllegalArgumentException("an empty pool cannot fill the slot its syllable "
						+ "pattern asks for");
			}

			for (String option : options) {
				if (option.isBlank()) {
					throw new IllegalArgumentException("blank option in a phoneme pool");
				}
			}
		}

		/**
		 * The options one language keeps, in draw order. Order is part of the language: later picks
		 * index into this list, so shuffling it would re-roll the tongue.
		 */
		public List<String> sample(RandomSource random) {
			List<String> remaining = new ArrayList<>(options);
			int keep = Math.min(sample.roll(random), remaining.size());
			List<String> kept = new ArrayList<>(keep);

			for (int i = 0; i < keep; i++) {
				kept.add(remaining.remove(random.nextInt(remaining.size())));
			}

			return List.copyOf(kept);
		}

		private static DataResult<List<String>> rejectEmpty(List<String> options) {
			return options.isEmpty()
					? DataResult.error(() -> "empty phoneme pool")
					: DataResult.success(options);
		}
	}

	/**
	 * An inclusive {@code min}..{@code max}, both at least one.
	 *
	 * <p>An inverted range throws out of the constructor, which means it throws out of a decode
	 * rather than coming back as a {@link DataResult} error. That is deliberate: the reload listener
	 * turns it into a logged, skipped file, and the alternative — a lenient record plus a codec-level
	 * check — would leave a range nobody validated reachable from Java.
	 */
	public record SampleRange(int min, int max) {
		public static final Codec<SampleRange> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				Codec.intRange(1, 64).fieldOf("min").forGetter(SampleRange::min),
				Codec.intRange(1, 64).fieldOf("max").forGetter(SampleRange::max))
				.apply(instance, SampleRange::new));

		public SampleRange {
			if (min < 1 || max < min) {
				throw new IllegalArgumentException("invalid sample range " + min + ".." + max);
			}
		}

		public int roll(RandomSource random) {
			return random.nextIntBetweenInclusive(min, max);
		}
	}

	/**
	 * Patterns are validated at load, not at synthesis. A word built from a pattern with a stray
	 * character would be a runtime failure inside worldgen with a broken datapack three steps back
	 * in the story; this fails on the file that caused it.
	 */
	private static DataResult<Pool> validatePatterns(Pool patterns) {
		for (String pattern : patterns.options()) {
			if (pattern.chars().anyMatch(c -> c != 'C' && c != 'V')) {
				return DataResult.error(() -> "syllable pattern '" + pattern + "' must be written "
						+ "over C and V only");
			}

			if (pattern.indexOf('V') < 0) {
				return DataResult.error(() -> "syllable pattern '" + pattern + "' has no vowel");
			}
		}

		return DataResult.success(patterns);
	}
}
