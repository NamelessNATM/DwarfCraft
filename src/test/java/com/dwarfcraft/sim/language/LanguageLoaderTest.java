package com.dwarfcraft.sim.language;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.harness.TestPacks;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/**
 * A world-minted tongue (§S11.2) is a datapack file like any other. These cases drive real packs
 * through {@link LanguageLoader}; none of them parse JSON down a side path (§S11.1).
 */
class LanguageLoaderTest {
	@Test
	void shippedLanguageLoadsThroughTheLoader() {
		Languages languages = ShippedLanguages.load();
		Language dwarvish = languages.get(id("dwarfcraft:dwarvish")).orElseThrow();

		assertEquals(Optional.of("ang"), dwarvish.word(id("dwarfcraft:iron")));
		assertEquals(Optional.empty(), dwarvish.word(id("dwarfcraft:moonstone")));
	}

	/**
	 * The point of §S11.1: a generated language merges in through the same loader, with no origin
	 * flag on the entry and no second construction path.
	 */
	@Test
	void generatedLanguageLoadsThroughTheSameLoader(@TempDir Path generated) throws IOException {
		writeLanguage(generated, "example", "divine",
				"{\"cipher\": {\"dwarfcraft:fire\": \"asharu\"}}");

		Languages languages = ShippedLanguages.load(List.of(TestPacks.SHIPPED, generated));

		assertTrue(languages.get(id("example:divine")).isPresent(), "generated language not loaded");
		assertTrue(languages.get(id("dwarfcraft:dwarvish")).isPresent(), "shipped language displaced");
		assertEquals(List.copyOf(languages.ids()).stream().sorted().toList(), languages.ids(),
				"language ids must be sorted for a seeded pick to reproduce");
	}

	@Test
	void aLanguageWithAnEmptyCipherIsRejected() {
		assertTrue(Language.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("{\"cipher\": {}}"))
				.isError(), "a language that ciphers nothing is a broken file, not a tongue");
		assertThrows(IllegalArgumentException.class, () -> Language.authored(java.util.Map.of()));
	}

	@Test
	void readingBeforeTheFirstReloadThrows() {
		assertThrows(IllegalStateException.class, () -> new LanguageLoader().languages());
	}

	private static void writeLanguage(Path packRoot, String namespace, String language, String json)
			throws IOException {
		Path dir = packRoot.resolve("data").resolve(namespace).resolve("dwarfcraft").resolve("language");
		Files.createDirectories(dir);
		Files.writeString(dir.resolve(language + ".json"), json);
	}

	private static Identifier id(String id) {
		return Identifier.parse(id);
	}
}
