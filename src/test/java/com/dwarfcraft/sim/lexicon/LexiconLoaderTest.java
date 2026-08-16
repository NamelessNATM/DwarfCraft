package com.dwarfcraft.sim.lexicon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.serialization.JsonOps;

import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.CloseableResourceManager;
import net.minecraft.server.packs.resources.MultiPackResourceManager;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/**
 * The lexicon's acceptance test: the shipped concepts must load through the same loader a generated
 * language pack will use (§S11.1). Every case here drives a real {@link MultiPackResourceManager}
 * through {@link LexiconLoader}; none of them parse JSON down a side path.
 */
class LexiconLoaderTest {
	private static final Path SHIPPED = ShippedLexicon.ROOT;

	@Test
	void shippedLexiconLoadsThroughTheLoader() {
		try (CloseableResourceManager resources = manager(List.of(SHIPPED))) {
			Lexicon lexicon = new LexiconLoader().reloadFrom(resources);

			assertTrue(lexicon.size() >= 20,
					"the shipped lexicon is the fallback palette; " + lexicon.size() + " concepts "
							+ "is too thin to compose from");

			LexiconEntry fire = lexicon.get(id("dwarfcraft:fire")).orElseThrow();
			assertEquals(Optional.of("fire"), fire.form(id("dwarfcraft:noun")));
			assertEquals(Optional.of("fiery"), fire.form(id("dwarfcraft:adjective")));
			assertTrue(fire.hasUsage(id("dwarfcraft:front_compound")));
			assertTrue(fire.inSymbolGroup(id("dwarfcraft:fire")));

			assertTrue(lexicon.symbolGroup(id("dwarfcraft:war")).contains(id("dwarfcraft:axe")));
			assertTrue(lexicon.withUsage(id("dwarfcraft:of_x")).contains(id("dwarfcraft:mountain")));
		}
	}

	/** Every shipped concept must be reachable by both indices, or a palette can never pick it. */
	@Test
	void everyShippedConceptIsIndexed() {
		try (CloseableResourceManager resources = manager(List.of(SHIPPED))) {
			Lexicon lexicon = new LexiconLoader().reloadFrom(resources);

			for (Identifier concept : lexicon.concepts()) {
				LexiconEntry entry = lexicon.get(concept).orElseThrow();
				assertFalse(entry.symbolGroups().isEmpty(), concept + " is in no symbol group");
				assertFalse(entry.usage().isEmpty(), concept + " has no usage flag");
				assertTrue(entry.forms().containsKey(id("dwarfcraft:noun")),
						concept + " has no noun form; the English renderer has nothing to fall back on");
			}
		}
	}

	/**
	 * The point of the whole exercise: a pack that did not ship with the mod — the shape a world
	 * generator emits — merges in with no second code path and no origin flag on the entries.
	 */
	@Test
	void generatedPackLoadsThroughTheSameLoader(@TempDir Path generated) throws IOException {
		writeConcept(generated, "example", "khazad", """
				{
				  "forms": {"dwarfcraft:noun": "khazad", "dwarfcraft:adjective": "khazadic"},
				  "adj_dist": 2,
				  "usage": ["dwarfcraft:front_compound"],
				  "symbol_groups": ["dwarfcraft:oath"]
				}""");

		try (CloseableResourceManager resources = manager(List.of(SHIPPED, generated))) {
			Lexicon lexicon = new LexiconLoader().reloadFrom(resources);

			assertTrue(lexicon.get(id("example:khazad")).isPresent(), "generated concept not loaded");
			assertTrue(lexicon.get(id("dwarfcraft:fire")).isPresent(), "shipped concept was displaced");
			assertTrue(lexicon.symbolGroup(id("dwarfcraft:oath")).contains(id("example:khazad")),
					"a generated concept must land in the shared symbol groups (§S11.4: origin "
							+ "changes exactly one thing, and this is not it)");
		}
	}

	/** A later pack overriding an earlier one is ordinary datapack behaviour, not a merge. */
	@Test
	void laterPackOverridesShippedConcept(@TempDir Path override) throws IOException {
		writeConcept(override, "dwarfcraft", "fire", """
				{"forms": {"dwarfcraft:noun": "flame"}, "symbol_groups": ["dwarfcraft:fire"]}""");

		try (CloseableResourceManager resources = manager(List.of(SHIPPED, override))) {
			Lexicon lexicon = new LexiconLoader().reloadFrom(resources);
			LexiconEntry fire = lexicon.get(id("dwarfcraft:fire")).orElseThrow();

			assertEquals(Optional.of("flame"), fire.form(id("dwarfcraft:noun")));
			assertEquals(Optional.empty(), fire.form(id("dwarfcraft:adjective")));
		}
	}

	@Test
	void candidateTablesAreSorted() {
		try (CloseableResourceManager resources = manager(List.of(SHIPPED))) {
			Lexicon lexicon = new LexiconLoader().reloadFrom(resources);

			assertSorted(lexicon.concepts());
			assertSorted(lexicon.symbolGroups());
			assertSorted(lexicon.usageFlags());

			for (Identifier group : lexicon.symbolGroups()) {
				assertSorted(lexicon.symbolGroup(group));
			}
		}
	}

	@Test
	void readingBeforeTheFirstReloadThrows() {
		assertThrows(IllegalStateException.class, () -> new LexiconLoader().lexicon());
	}

	@Test
	void aConceptWithNoFormsIsRejected() {
		var result = LexiconEntry.CODEC.parse(JsonOps.INSTANCE,
				com.google.gson.JsonParser.parseString("{\"forms\": {}}"));

		assertTrue(result.isError(), "an entry with no forms renders to nothing and must not load");
	}

	@Test
	void anEmptyLexiconIsRejected() {
		assertThrows(IllegalArgumentException.class, () -> Lexicon.of(java.util.Map.of()));
	}

	/**
	 * <b>§S10.13 — an empty adjective pool fails at load.</b> DF's picker falls back to a random word
	 * and a random part of speech, logs, and carries on, so the failure surfaces as slightly-wrong
	 * output rather than as a failure. The divergence is about where the condition can arise: DF
	 * ships one canonical raws set in which it looks unreachable, and this ships a registry a third
	 * party can cull a pool empty in.
	 */
	@Test
	void aPackWithNoAdjectiveAtAllFailsTheLoad(@TempDir Path pack) throws IOException {
		writeConcept(pack, "example", "silence", """
				{
				  "forms": {"dwarfcraft:noun": "silence"},
				  "usage": ["dwarfcraft:name_noun"],
				  "symbol_groups": ["dwarfcraft:quiet"]
				}""");

		assertThrows(IllegalStateException.class, () -> load(pack),
				"a pack with nothing to put in an adjective slot must not load");
	}

	/**
	 * Both halves are required of the same concept. A pack whose adjective-capable words never
	 * declare the slot leaves the pool the composer draws from empty, and §S10.4's widening then
	 * fills it with nouns — the same garbage the fallback above produces, by a different route.
	 */
	@Test
	void anAdjectiveNoConceptDeclaresIsNotAPool(@TempDir Path pack) throws IOException {
		writeConcept(pack, "example", "grim", """
				{
				  "forms": {"dwarfcraft:noun": "grimness", "dwarfcraft:adjective": "grim"},
				  "adj_dist": 2,
				  "usage": ["dwarfcraft:name_noun"],
				  "symbol_groups": ["dwarfcraft:quiet"]
				}""");

		assertThrows(IllegalStateException.class, () -> load(pack),
				"an adjective form no concept offers to the adjective slot is not a pool");
	}

	/** And the same pack with the slot declared loads, so the refusal is the rule and not the pack. */
	@Test
	void oneAdjectiveCapableConceptIsEnough(@TempDir Path pack) throws IOException {
		writeConcept(pack, "example", "grim", """
				{
				  "forms": {"dwarfcraft:noun": "grimness", "dwarfcraft:adjective": "grim"},
				  "adj_dist": 2,
				  "usage": ["dwarfcraft:name_noun", "dwarfcraft:adjective"],
				  "symbol_groups": ["dwarfcraft:quiet"]
				}""");

		assertEquals(1, load(pack).size());
	}

	private static Lexicon load(Path pack) {
		try (CloseableResourceManager resources = manager(List.of(pack))) {
			return new LexiconLoader().reloadFrom(resources);
		}
	}

	private static void writeConcept(Path packRoot, String namespace, String concept, String json)
			throws IOException {
		Path dir = packRoot.resolve("data").resolve(namespace).resolve("dwarfcraft").resolve("lexicon");
		Files.createDirectories(dir);
		Files.writeString(dir.resolve(concept + ".json"), json);
	}

	private static CloseableResourceManager manager(List<Path> roots) {
		return ShippedLexicon.manager(roots);
	}

	private static void assertSorted(List<Identifier> ids) {
		for (int i = 1; i < ids.size(); i++) {
			assertTrue(ids.get(i - 1).compareTo(ids.get(i)) < 0,
					"candidate tables must be sorted for seeded picks to reproduce: " + ids);
		}
	}

	private static Identifier id(String id) {
		return Identifier.parse(id);
	}
}
