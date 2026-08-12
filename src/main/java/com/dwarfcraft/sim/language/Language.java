package com.dwarfcraft.sim.language;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.resources.Identifier;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * One language's cipher: the native word a concept is said as (§S10.2). Keys are concept ids into
 * the lexicon, so a language is a substitution table over meaning rather than a word list of its
 * own — the same tuple that renders as "Ironoath" in English renders as "Angkadeth" here, and
 * neither rendering is what is stored.
 *
 * <p>The language id is not a field: it is the resource path the file was loaded from, which is what
 * lets a world-generated tongue (§S11.2) arrive as an ordinary datapack file with no second code
 * path (§S11.1).
 *
 * <p>Coverage is not required to be total. A concept with no entry here widens to its English word
 * at render time (§S10.4) rather than rendering to nothing; that is a gap in the datapack, and
 * {@code LanguageCoverageTest} is where the shipped languages are held to full coverage.
 *
 * @param cipher    native word per concept id. Never empty — a language that ciphers nothing is a
 *                  file that does nothing, and loading it silently would hide the typo that caused
 *                  it.
 * @param generated whether a world minted this tongue rather than a person authoring it (§S11.4).
 *                  It is a token in the file, set by the generator when it emits the resource, and
 *                  it buys exactly one thing downstream: {@link Languages#randomPick} skips these.
 *                  Nothing else in the mod may branch on it — a generated language is otherwise
 *                  indistinguishable from a hand-written one, which is what makes §S11.1 hold.
 */
public record Language(Map<Identifier, String> cipher, boolean generated) {
	public static final Codec<Language> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.unboundedMap(Identifier.CODEC, Codec.STRING)
					.validate(Language::rejectEmpty)
					.fieldOf("cipher")
					.forGetter(Language::cipher),
			Codec.BOOL.optionalFieldOf("generated", false).forGetter(Language::generated))
			.apply(instance, Language::new));

	public Language {
		cipher = Map.copyOf(cipher);

		if (cipher.isEmpty()) {
			throw new IllegalArgumentException("a language with an empty cipher renders every name "
					+ "through the English fallback; it is a broken file, not a tongue");
		}

		cipher.forEach((concept, word) -> {
			Objects.requireNonNull(word, () -> "null word for concept " + concept);

			if (word.isBlank()) {
				throw new IllegalArgumentException("blank word for concept " + concept);
			}
		});
	}

	/** A hand-authored tongue. */
	public static Language authored(Map<Identifier, String> cipher) {
		return new Language(cipher, false);
	}

	/** A tongue a world minted (§S11.2). Only the generator calls this, and only to serialise it. */
	public static Language generated(Map<Identifier, String> cipher) {
		return new Language(cipher, true);
	}

	/** The native word for {@code concept}, or empty if this language has no word for it. */
	public Optional<String> word(Identifier concept) {
		return Optional.ofNullable(cipher.get(concept));
	}

	public boolean covers(Identifier concept) {
		return cipher.containsKey(concept);
	}

	private static DataResult<Map<Identifier, String>> rejectEmpty(Map<Identifier, String> cipher) {
		return cipher.isEmpty()
				? DataResult.error(() -> "language has an empty cipher")
				: DataResult.success(cipher);
	}
}
