package com.dwarfcraft.sim.language.gen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.harness.TestPacks;
import com.dwarfcraft.sim.language.Language;
import com.dwarfcraft.sim.language.Languages;
import com.dwarfcraft.sim.language.ShippedLanguages;
import com.dwarfcraft.sim.lexicon.Lexicon;
import com.dwarfcraft.sim.lexicon.ShippedLexicon;
import com.google.gson.JsonElement;

import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.CloseableResourceManager;
import net.minecraft.util.RandomSource;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The done-criterion for §S11.1/§S11.2: what the generator emits is a datapack, and the only way it
 * becomes a language is the loader that reads hand-authored packs. Nothing here constructs a
 * {@link Language} out of the generator — there is no method that would let it.
 */
class LanguageMintTest {
	private static final Identifier DIVINE = id("dwarfcraft:divine");

	private static final Lexicon LEXICON = ShippedLexicon.load();
	private static final LanguageGenerators GENERATORS = shippedGenerators();

	private static final long SEED = 0x5EEDL;

	/** The whole point: mint files, then read them back through the ordinary loader. */
	@Test
	void mintedLanguagesLoadThroughTheOrdinaryLoader(@TempDir Path world) {
		Path packRoot = world.resolve(LanguageMint.PACK_DIRECTORY);

		assertEquals(List.of(DIVINE),
				LanguageMint.mint(packRoot, SEED, GENERATORS, LEXICON.concepts()));
		assertTrue(Files.isRegularFile(packRoot.resolve("pack.mcmeta")),
				"a generated pack the game cannot recognise is not a datapack");

		Languages languages = loaded(world);
		Language divine = languages.get(DIVINE).orElseThrow();

		assertTrue(divine.generated(), "the emitted resource must carry the generated token (§S11.4)");

		for (Identifier concept : LEXICON.concepts()) {
			assertTrue(divine.covers(concept), concept + " has no word in the minted language");
		}
	}

	/** §S11.4's single branch: a minted tongue is never handed out as a random language. */
	@Test
	void generatedLanguagesAreExcludedFromRandomPicks(@TempDir Path world) {
		LanguageMint.mint(world.resolve(LanguageMint.PACK_DIRECTORY), SEED, GENERATORS,
				LEXICON.concepts());

		Languages languages = loaded(world);

		assertTrue(languages.ids().contains(DIVINE), "the minted language must still be loaded");
		assertFalse(languages.authored().contains(DIVINE));
		// The shipped tongues, whichever they are: the exclusion is the minted one and only it, and
		// a hardcoded roster would fail the day a people gets a language rather than the day the
		// branch does.
		assertEquals(languages.ids().stream().filter(id -> !id.equals(DIVINE)).toList(),
				languages.authored());

		// Every draw, not one: an exclusion that holds on average is not an exclusion.
		RandomSource random = RandomSource.create(SEED);

		for (int i = 0; i < 200; i++) {
			assertNotEquals(DIVINE, languages.randomPick(random).orElseThrow());
		}
	}

	/** One language per key, not per caller (§S11.2) — and two keys are two different tongues. */
	@Test
	void oneLanguagePerGeneratorKey(@TempDir Path world) throws IOException {
		LanguageGenerators twoKeys = withSecondKey();
		Path packRoot = world.resolve(LanguageMint.PACK_DIRECTORY);

		List<Identifier> minted = LanguageMint.mint(packRoot, SEED, twoKeys, LEXICON.concepts());

		// Identifier orders by path before namespace, hence demonic first. The order is not
		// arbitrary: minting walks the keys in it, so two JVMs mint a world identically.
		assertEquals(List.of(id("example:demonic"), DIVINE), minted);

		Languages languages = loaded(world);
		Language divine = languages.get(DIVINE).orElseThrow();
		Language demonic = languages.get(id("example:demonic")).orElseThrow();

		assertNotEquals(divine.cipher(), demonic.cipher(),
				"two keys sharing a phonology must still be two tongues");

		try (var files = Files.walk(packRoot)) {
			assertEquals(2, files.filter(f -> f.getFileName().toString().endsWith(".json")).count(),
					"one language file per key, no more");
		}
	}

	/** Same world, same tongue. A world that re-rolled its own languages would be a bug, not flavour. */
	@Test
	void mintingIsDeterministic() {
		Phonology phonology = GENERATORS.get(DIVINE).orElseThrow();

		JsonElement once = LanguageMint.emit(DIVINE, phonology, SEED, LEXICON.concepts());
		JsonElement again = LanguageMint.emit(DIVINE, phonology, SEED, LEXICON.concepts());
		JsonElement otherWorld = LanguageMint.emit(DIVINE, phonology, SEED + 1, LEXICON.concepts());
		JsonElement otherKey = LanguageMint.emit(id("dwarfcraft:demonic"), phonology, SEED,
				LEXICON.concepts());

		assertEquals(once, again);
		assertNotEquals(once, otherWorld, "two worlds must not share a divine tongue");
		assertNotEquals(once, otherKey, "two keys must not share a tongue");
	}

	/**
	 * Minted once per world (§S11.2). The second start must not overwrite the file — a player who
	 * edited their world's divine tongue keeps the edit, and nothing re-rolls under history.
	 */
	@Test
	void anAlreadyMintedPackIsLeftAlone(@TempDir Path world) throws IOException {
		Path packRoot = world.resolve(LanguageMint.PACK_DIRECTORY);
		LanguageMint.mint(packRoot, SEED, GENERATORS, LEXICON.concepts());

		Path file = packRoot.resolve("data/dwarfcraft/dwarfcraft/language/divine.json");
		String edited = "{\"cipher\": {\"dwarfcraft:fire\": \"asharu\"}, \"generated\": true}";
		Files.writeString(file, edited);

		assertEquals(List.of(), LanguageMint.mint(packRoot, SEED + 7, GENERATORS, LEXICON.concepts()));
		assertEquals(edited, Files.readString(file));
	}

	/** Words are syllables, and no two concepts share one — a homophone translates back wrong. */
	@Test
	void mintedWordsAreDistinctAndWellFormed(@TempDir Path world) {
		LanguageMint.mint(world.resolve(LanguageMint.PACK_DIRECTORY), SEED, GENERATORS,
				LEXICON.concepts());

		Language divine = loaded(world).get(DIVINE).orElseThrow();
		Set<String> seen = new HashSet<>();

		divine.cipher().forEach((concept, word) -> {
			assertTrue(word.matches("[a-z]+"), concept + " minted a malformed word: " + word);
			assertTrue(word.length() >= 3, concept + " minted a word too short to be a word: " + word);
			assertTrue(seen.add(word), "two concepts share the word " + word);
		});
	}

	/**
	 * The structural half of "no private construction path": the generator's public surface cannot
	 * hand anyone a loaded language. If a shortcut is ever added, it fails here rather than quietly
	 * becoming the path everything uses.
	 */
	@Test
	void theGeneratorCannotHandOutALanguage() {
		for (Class<?> type : List.of(LanguageMint.class, WorldLanguages.class,
				LanguageGenerators.class, Phonology.class)) {
			for (var method : type.getMethods()) {
				Class<?> returned = method.getReturnType();

				assertFalse(returned == Language.class || returned == Languages.class,
						type.getSimpleName() + "#" + method.getName() + " returns a "
								+ returned.getSimpleName() + "; generated content must enter through "
								+ "the loader, not through a second construction path (§S11.1)");
			}
		}
	}

	/** The shipped packs plus whatever was minted into {@code world}, loaded as one datapack stack. */
	private static Languages loaded(Path world) {
		return ShippedLanguages.load(List.of(TestPacks.SHIPPED, world.resolve(LanguageMint.PACK_DIRECTORY)));
	}

	private static LanguageGenerators withSecondKey() {
		return LanguageGenerators.of(Map.of(
				DIVINE, GENERATORS.get(DIVINE).orElseThrow(),
				id("example:demonic"), GENERATORS.get(DIVINE).orElseThrow()));
	}

	private static LanguageGenerators shippedGenerators() {
		try (CloseableResourceManager resources = TestPacks.shipped()) {
			return new LanguageGeneratorLoader().reloadFrom(resources);
		}
	}

	private static Identifier id(String id) {
		return Identifier.parse(id);
	}
}
