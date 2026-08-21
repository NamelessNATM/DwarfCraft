package com.dwarfcraft.sim.site;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.race.CivTemplate;
import com.dwarfcraft.sim.race.CivTemplates;
import com.dwarfcraft.sim.race.ShippedCivTemplates;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * F1.4: <b>an empty preference list is maximally restrictive, and a missing one is a refusal.</b>
 *
 * <p>The two look identical in a file and mean opposite things, which is the failure this entry
 * exists to make unreachable. DF's biome and site arrays default all-zero and its tokens only ever
 * set bits, so a raws file that mentions none of them describes a civilization that may found
 * nowhere and will live nowhere — a real state, and the exact state a pack author reaches by
 * forgetting a line. So the restrictive answer is sayable and has to be said: no field here has a
 * codec default.
 *
 * <p>The weight table is the one member that is not a filter, and it is asserted alongside for the
 * same reason the two are separate types: an empty weight table <em>is</em> neutral, and the
 * adjacency of the two blanks is DF's own trap.
 */
class AnEmptyListIsNowhereAndAMissingOneIsARefusalTest {
	/** Every list on a template, by the name the file writes it under. */
	private static final List<String> LISTS = List.of("biome_support", "start_biome",
			"settlement_biome", "likes_site", "tolerates_site", "farming");

	/** Empty loads. It is a legal, sayable people: one that may not found anything anywhere. */
	@Test
	void anEmptyFoundingListLoadsAndRefusesEveryBiome(@TempDir Path pack) throws IOException {
		write(pack, template(Map.of("start_biome", "[]")));

		SiteShaping shaping = loaded(pack).siteShaping();

		assertTrue(shaping.foundBiomes().isEmpty());
		assertFalse(shaping.canFoundIn(biome("forest")),
				"an empty founding list read as 'anywhere'; it is DF's all-zero array and it means "
						+ "nowhere");
		assertFalse(shaping.canFoundIn(biome("plains")));

		// And it is only the founding half. The one that was written is unaffected, which is the
		// pair EXCLUSIVE_START_BIOME exists to produce.
		assertTrue(shaping.canSettleIn(biome("forest")));
	}

	/** Missing does not load. Each field on its own, because a group check passes on one survivor. */
	@Test
	void aMissingListFailsTheReloadRatherThanDefaulting(@TempDir Path pack) throws IOException {
		for (String field : LISTS) {
			Path root = pack.resolve(field);
			write(root, without(template(Map.of()), field));

			IllegalStateException refused = assertThrows(IllegalStateException.class,
					() -> loaded(root), () -> "a template with no '" + field + "' loaded; the default "
							+ "it would take is the restrictive answer, reached by forgetting a line");

			assertTrue(refused.getMessage().contains("forest.json"),
					() -> "the failure does not name the file to fix: " + refused.getMessage());
		}
	}

	/**
	 * A biome named twice is one bit set twice: the file says something it cannot mean, and the
	 * likeliest cause is a copied line whose other half was meant to be edited.
	 */
	@Test
	void aBiomeNamedTwiceIsRefused(@TempDir Path pack) throws IOException {
		write(pack, template(Map.of("start_biome",
				"[\"minecraft:forest\", \"minecraft:forest\"]")));

		assertThrows(IllegalStateException.class, () -> loaded(pack));
	}

	/**
	 * The farming block's keys are a closed set, so a misspelled one is caught by name. Without the
	 * whitelist the codec reports the field that is <em>missing</em>, which is the one the author is
	 * looking straight at.
	 */
	@Test
	void aTypoInTheFarmingBlockFailsTheReloadNamingIt(@TempDir Path pack) throws IOException {
		write(pack, template(Map.of("farming", "{\"indoor_farmign\": false, "
				+ "\"outdoor_farming\": true, \"indoor_orchards\": false, "
				+ "\"outdoor_orchards\": true}")));

		IllegalStateException refused = assertThrows(IllegalStateException.class,
				() -> loaded(pack));

		assertTrue(refused.getMessage().contains("indoor_farmign"), refused.getMessage());
	}

	/**
	 * The one cross-field statement with no reading at all. Founding nowhere is a people that never
	 * starts; wanting nothing is a people that never conquers; but a people that will not live in
	 * the settlement it builds founds a site its own founders walk out of, and the symptom lands in
	 * migration rather than in the file.
	 */
	@Test
	void aTemplateThatWillNotLiveInWhatItBuildsIsRefused(@TempDir Path pack) throws IOException {
		write(pack, template(Map.of("tolerates_site", "[\"dwarfcraft:mountain_hall\"]")));

		IllegalStateException refused = assertThrows(IllegalStateException.class,
				() -> loaded(pack));

		assertTrue(refused.getMessage().contains("tolerates_site"), refused.getMessage());
	}

	/** The other half of the pair: a weight table naming nothing is neutral, and it is not a filter. */
	@Test
	void anEmptyWeightTableIsNeutralRatherThanRestrictive(@TempDir Path pack) throws IOException {
		write(pack, template(Map.of("biome_support", "{}")));

		SiteShaping shaping = loaded(pack).siteShaping();

		assertEquals(0, shaping.support().weight(biome("forest")));
		assertTrue(shaping.canFoundIn(biome("forest")),
				"an empty weight table stopped a founding; support is a weight and never a filter");
	}

	/** A weight is a term added to a tile's score. Nothing in DF's scoring subtracts one. */
	@Test
	void aNegativeWeightIsRefused(@TempDir Path pack) throws IOException {
		write(pack, template(Map.of("biome_support", "{\"minecraft:forest\": -1}")));

		assertThrows(IllegalStateException.class, () -> loaded(pack));
	}

	private static CivTemplate loaded(Path pack) {
		CivTemplates templates = ShippedCivTemplates.load(List.of(pack));

		return templates.get(Identifier.fromNamespaceAndPath("dwarfcraft", "forest")).orElseThrow();
	}

	/** A well-formed template with the named fields replaced, written over the shipped forest one. */
	private static String template(Map<String, String> replaced) {
		Map<String, String> fields = new java.util.LinkedHashMap<>();
		fields.put("default_site_type", "\"dwarfcraft:forest_retreat\"");
		fields.put("biome_support", "{\"minecraft:forest\": 100, \"minecraft:plains\": 10}");
		fields.put("start_biome", "[\"minecraft:forest\"]");
		fields.put("settlement_biome", "[\"minecraft:forest\", \"minecraft:plains\"]");
		fields.put("likes_site", "[\"dwarfcraft:forest_retreat\"]");
		fields.put("tolerates_site", "[\"dwarfcraft:forest_retreat\"]");
		fields.put("farming", "{\"indoor_farming\": false, \"outdoor_farming\": true, "
				+ "\"indoor_orchards\": false, \"outdoor_orchards\": true}");
		fields.put("races", "[\"dwarfcraft:elf\"]");
		fields.put("positions", "[\"dwarfcraft:archon\"]");
		fields.put("ethics", "{\"dwarfcraft:theft\": \"dwarfcraft:acceptable\"}");
		fields.put("values", "{\"dwarfcraft:law\": {\"base\": 10}}");
		fields.putAll(replaced);

		StringBuilder json = new StringBuilder("{");

		for (Map.Entry<String, String> field : fields.entrySet()) {
			if (json.length() > 1) {
				json.append(", ");
			}

			json.append('"').append(field.getKey()).append("\": ").append(field.getValue());
		}

		return json.append('}').toString();
	}

	/** {@code json} with one whole field deleted, which is what a forgotten line looks like. */
	private static String without(String json, String field) {
		String dropped = json.replaceAll(",? ?\"" + field + "\": (\\{[^}]*}|\\[[^]]*]|[^,}]*)", "");

		assertFalse(dropped.contains("\"" + field + "\""),
				() -> "the fixture still declares " + field + ": " + dropped);
		return dropped;
	}

	private static void write(Path pack, String json) throws IOException {
		Path directory = pack.resolve("data/dwarfcraft/dwarfcraft/civ_template");
		Files.createDirectories(directory);
		Files.writeString(directory.resolve("forest.json"), json);
	}

	private static Identifier biome(String path) {
		return Identifier.fromNamespaceAndPath("minecraft", path);
	}
}
