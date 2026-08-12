package com.dwarfcraft.sim.language.gen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;

import net.minecraft.util.RandomSource;

import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * A generator key is a datapack file, so a broken one must fail on the file rather than three steps
 * later inside worldgen with a half-built word.
 */
class PhonologyTest {
	@Test
	void aPatternOutsideCandVIsRejected() {
		assertTrue(parse(phonology("\"CVX\"")).isError(),
				"a stray pattern character has no phoneme pool to draw from");
	}

	@Test
	void aPatternWithNoVowelIsRejected() {
		assertTrue(parse(phonology("\"CC\"")).isError(), "a syllable with no nucleus is not a syllable");
	}

	@Test
	void aWellFormedKeyLoads() {
		assertTrue(parse(phonology("\"CV\", \"CVC\"")).isSuccess());
	}

	@Test
	void anEmptyPoolIsRejected() {
		assertTrue(Phonology.Pool.CODEC
				.parse(JsonOps.INSTANCE, JsonParser.parseString("""
						{"pool": [], "sample": {"min": 1, "max": 1}}"""))
				.isError());
	}

	/** An inverted range is a hard failure at load, not a value that reaches synthesis. */
	@Test
	void anInvertedSampleRangeIsRejected() {
		assertThrows(IllegalArgumentException.class, () -> new Phonology.SampleRange(4, 2));
		assertThrows(IllegalArgumentException.class, () -> Phonology.SampleRange.CODEC
				.parse(JsonOps.INSTANCE, JsonParser.parseString("{\"min\": 4, \"max\": 2}")));
	}

	/** Asking for more phonemes than the pool holds narrows the language; it never fails. */
	@Test
	void samplingIsClampedToThePool() {
		Phonology.Pool pool = new Phonology.Pool(List.of("k", "m", "n"),
				new Phonology.SampleRange(8, 12));

		assertEquals(3, pool.sample(RandomSource.create(7)).size());
	}

	/** The inventory is a subset, and a seeded sample is the same subset every time. */
	@Test
	void samplingIsASeededSubset() {
		Phonology.Pool pool = new Phonology.Pool(List.of("k", "m", "n", "r", "l", "s"),
				new Phonology.SampleRange(3, 3));

		List<String> once = pool.sample(RandomSource.create(11));
		List<String> again = pool.sample(RandomSource.create(11));

		assertEquals(once, again);
		assertEquals(3, once.size());
		assertEquals(once.size(), once.stream().distinct().count(), "a phoneme sampled twice");
		assertTrue(pool.options().containsAll(once));
	}

	private static DataResult<Phonology> parse(String json) {
		return Phonology.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json));
	}

	/** A minimal generator key, varying only the syllable patterns under test. */
	private static String phonology(String patterns) {
		return """
				{
				  "onsets": {"pool": ["k", "m"], "sample": {"min": 1, "max": 2}},
				  "nuclei": {"pool": ["a", "e"], "sample": {"min": 1, "max": 2}},
				  "codas": {"pool": ["n", "s"], "sample": {"min": 1, "max": 2}},
				  "patterns": {"pool": [%s], "sample": {"min": 1, "max": 1}},
				  "syllables": {"min": 2, "max": 2}
				}""".formatted(patterns);
	}
}
