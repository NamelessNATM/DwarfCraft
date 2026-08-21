package com.dwarfcraft.sim.race;

import com.dwarfcraft.DwarfCraft;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

import net.fabricmc.fabric.api.resource.v1.ResourceLoader;

import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.InactiveProfiler;
import net.minecraft.util.profiling.ProfilerFiller;

import java.io.BufferedReader;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Loads {@code data/<ns>/dwarfcraft/civ_template/<name>.json} into {@link CivTemplates} (§S3.1).
 *
 * <p><b>Malformed hard-fails the reload, naming the file and the token,</b> the same discipline
 * {@link RaceLoader} keeps and for the same reason: a template that quietly failed to parse is a
 * people that quietly stops founding anything, and the world it produces is short of civilizations
 * everywhere without anything having said so.
 *
 * <p><b>An empty table is not refused here</b>, which is the one place this differs from
 * {@link RaceLoader}. A pack with no races is a world nobody can live in; a pack with no templates
 * is a world whose peoples found nothing, and §S3.2.4 already gives the placement loop a stall
 * detector and a player-facing toggle for exactly that outcome. It is logged, because a shortfall
 * with no cause attached is the failure this project has recorded twice.
 *
 * <p>Nothing here resolves a template's races against {@link Races}, or its stances against the
 * ethics registry: all three are separate listeners with no ordering between them. What fails here
 * is the token; the reference fails at the dereference, where the other table is in hand — the
 * ethics at {@link com.dwarfcraft.sim.ethics.EthicBlock#layer}, the races at the placement pool.
 */
public final class CivTemplateLoader extends SimplePreparableReloadListener<CivTemplates> {
	public static final Identifier LISTENER_ID = DwarfCraft.id("civ_template");

	private static final FileToIdConverter TEMPLATES =
			FileToIdConverter.json("dwarfcraft/civ_template");

	/**
	 * What one template file may say (§S3.1, F1.4). {@code evil} is the one with no consumer; the
	 * five site-shaping fields have one reader between them today and it is the farming gate.
	 */
	private static final Set<String> FIELDS = Set.of("default_site_type", "ethics", "values",
			"positions", "races", "evil", "biome_support", "start_biome", "settlement_biome",
			"likes_site", "tolerates_site", "farming");

	/**
	 * What the farming block may say (F1.4). Checked here for the reason a lifespan's ends are: all
	 * four are required, so a misspelled key is a codec failure rather than a silent default — but
	 * the failure a codec reports is "missing indoor_farming", which names the field that is right
	 * and not the one that is wrong. A pack author staring at a line that plainly says
	 * {@code indoor_farmign} needs to be told about that line.
	 */
	private static final Set<String> FARMING_FIELDS = Set.of("indoor_farming", "outdoor_farming",
			"indoor_orchards", "outdoor_orchards");

	/**
	 * What one value declaration may say (§S3.1.1). Checked here because the key is a value type a
	 * pack names, and {@code range} misspelled is not a codec failure — it is a value that quietly
	 * stops being per-civ character and becomes a racial constant, which reads as thirty-three
	 * civilizations that happen to agree.
	 */
	private static final Set<String> VALUE_FIELDS = Set.of("base", "range");

	private static final Set<String> RANGE_FIELDS = Set.of("min", "max");

	/**
	 * Datapack content, not world state, so it hangs off the listener. Written on the reload thread
	 * and read by simulation on the main thread; the reference swap is atomic and what it points at
	 * is immutable.
	 */
	private volatile CivTemplates templates;

	CivTemplateLoader() {
	}

	/** Registers the loader and returns it. Call once, from mod init. */
	public static CivTemplateLoader register() {
		CivTemplateLoader loader = new CivTemplateLoader();
		ResourceLoader.get(PackType.SERVER_DATA).registerReloadListener(LISTENER_ID, loader);
		return loader;
	}

	/**
	 * The templates from the most recent reload.
	 *
	 * @throws IllegalStateException before the first datapack load. An empty table here would turn a
	 *         lifecycle bug into a world that founds no civilizations and says why it did not.
	 */
	public CivTemplates templates() {
		CivTemplates loaded = templates;

		if (loaded == null) {
			throw new IllegalStateException("civ templates read before the first datapack reload");
		}

		return loaded;
	}

	/**
	 * Runs both halves of a reload against {@code resources} on the calling thread. Package-private
	 * so tests drive the exact prepare/apply pair the server runs rather than parsing the files down
	 * a second path.
	 */
	CivTemplates reloadFrom(ResourceManager resources) {
		ProfilerFiller profiler = InactiveProfiler.INSTANCE;
		apply(prepare(resources, profiler), resources, profiler);
		return templates();
	}

	@Override
	protected CivTemplates prepare(ResourceManager resources, ProfilerFiller profiler) {
		Map<Identifier, CivTemplate> loaded = new LinkedHashMap<>();

		TEMPLATES.listMatchingResources(resources).forEach((file, resource) -> {
			Identifier id = TEMPLATES.fileToId(file);
			loaded.put(id, parse(file, resource, id));
		});

		return CivTemplates.of(loaded);
	}

	@Override
	protected void apply(CivTemplates loaded, ResourceManager resources, ProfilerFiller profiler) {
		templates = loaded;

		if (loaded.isEmpty()) {
			DwarfCraft.LOGGER.warn("No civ templates loaded from data/<ns>/dwarfcraft/civ_template; "
					+ "no civilization can be founded in this world (§S3.2.4)");
		} else {
			DwarfCraft.LOGGER.info("Loaded {} civ templates", loaded.size());
		}
	}

	@Override
	public String getName() {
		return LISTENER_ID.toString();
	}

	private static CivTemplate parse(Identifier file, Resource resource, Identifier id) {
		JsonObject json = readObject(file, resource);

		for (String key : json.keySet()) {
			if (!FIELDS.contains(key)) {
				throw new IllegalStateException(file + " declares unknown field '" + key
						+ "'; a civ template accepts " + FIELDS);
			}
		}

		checkValueFields(file, json.get("values"));
		checkFarmingFields(file, json.get("farming"));

		try {
			return CivTemplate.codec(id).parse(JsonOps.INSTANCE, json)
					.getOrThrow(message -> new IllegalStateException(file + ": " + message));
		} catch (IllegalArgumentException refused) {
			// A template's own invariants — a duplicated office, an empty roster, a race listed
			// twice — fire inside the codec, which knows the lists but not the file they came from.
			// Rethrown rather than swallowed: a pack author needs the filename most of all.
			throw new IllegalStateException(file + ": " + refused.getMessage(), refused);
		}
	}

	private static void checkFarmingFields(Identifier file, JsonElement declared) {
		if (declared == null) {
			return;
		}

		JsonObject farming = requireObject(file, declared, "'farming'",
				"it is the four flags saying which of a site's ladders this people works");

		for (String key : farming.keySet()) {
			if (!FARMING_FIELDS.contains(key)) {
				throw new IllegalStateException(file + " declares unknown field '" + key
						+ "' on 'farming'; the block accepts " + FARMING_FIELDS);
			}
		}
	}

	private static void checkValueFields(Identifier file, JsonElement declared) {
		if (declared == null) {
			return;
		}

		JsonObject values = requireObject(file, declared, "'values'",
				"it is a table keyed by value type id");

		for (Map.Entry<String, JsonElement> value : values.entrySet()) {
			JsonObject row = requireObject(file, value.getValue(), "value '" + value.getKey() + "'",
					"a value declaration is a base and an optional range");

			for (String key : row.keySet()) {
				if (!VALUE_FIELDS.contains(key)) {
					throw new IllegalStateException(file + " declares unknown field '" + key
							+ "' on value '" + value.getKey() + "'; a declaration accepts "
							+ VALUE_FIELDS);
				}
			}

			JsonElement range = row.get("range");

			if (range == null) {
				continue;
			}

			JsonObject band = requireObject(file, range, "the range on value '" + value.getKey() + "'",
					"a range is a min and a max");

			for (String key : band.keySet()) {
				if (!RANGE_FIELDS.contains(key)) {
					throw new IllegalStateException(file + " declares unknown field '" + key
							+ "' on the range of value '" + value.getKey() + "'; a range accepts "
							+ RANGE_FIELDS);
				}
			}
		}
	}

	private static JsonObject requireObject(Identifier file, JsonElement element, String what,
			String why) {
		if (!element.isJsonObject()) {
			throw new IllegalStateException(file + " declares " + what + " as something other than "
					+ "an object; " + why);
		}

		return element.getAsJsonObject();
	}

	private static JsonObject readObject(Identifier file, Resource resource) {
		try (BufferedReader reader = resource.openAsReader()) {
			JsonElement json = JsonParser.parseReader(reader);

			if (!json.isJsonObject()) {
				throw new IllegalStateException(file + " is not a JSON object");
			}

			return json.getAsJsonObject();
		} catch (IOException | JsonParseException e) {
			throw new IllegalStateException("failed to read " + file, e);
		}
	}
}
