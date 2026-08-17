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
 * Loads {@code data/<ns>/dwarfcraft/race/<name>.json} into {@link Races} (§S3.1).
 *
 * <p><b>Malformed hard-fails the reload, naming the file and the token,</b> the same discipline
 * {@code ContentFormLoader} and {@code EthicsLoader} keep and for the same reason: this table is
 * what a site's population is made of, so a file that quietly failed to parse is a people that
 * quietly stopped existing, and the world it produces is short of them everywhere without anything
 * having said so.
 *
 * <p>An empty table is the same failure at a larger scale and is refused here rather than in
 * {@link Races} — a region can legitimately hold an empty table (see there), but a datapack that
 * produced one has shipped a world nobody can live in.
 *
 * <p>Nothing checks that a race's language is one a pack ships. A name in a missing tongue renders
 * through the English fallback (§S10.4), so an absent language is a degrading state rather than an
 * error, and a load-time check would also have to guess at reload ordering between two listeners
 * that have none.
 */
public final class RaceLoader extends SimplePreparableReloadListener<Races> {
	public static final Identifier LISTENER_ID = DwarfCraft.id("race");

	private static final FileToIdConverter RACES = FileToIdConverter.json("dwarfcraft/race");

	/** What one race file may say. Anything else is a typo, and a typo is a load failure. */
	private static final Set<String> FIELDS = Set.of("language", "lifespan", "adult_age",
			"wild", "orientation", "sex", "traits", "civilization");

	/**
	 * What a lifespan may say (§A7.3). Guarded for the reason a value declaration is, and harder:
	 * the whole field is optional and its absence means age never kills this people, so a file that
	 * misspelled it — or one still writing the flat {@code min_age} / {@code max_age} pair this
	 * replaced — would otherwise load as an immortal people without a word. Both spellings fail on
	 * the whitelist above, which is why this check only has to cover the two ends.
	 */
	private static final Set<String> LIFESPAN_FIELDS = Set.of("min", "max");

	/**
	 * What one trait row may say (§D1). Checked here as well as at the top level because the whole
	 * point of the row is that its key is arbitrary — a pack names its own traits, so nothing else
	 * in the file is as easy to misspell one field of and as hard to notice: a row whose {@code max}
	 * was written {@code mx} is a codec failure, but a row whose {@code mixing} was misspelled would
	 * otherwise take the default and inherit the wrong way in silence.
	 */
	private static final Set<String> TRAIT_FIELDS = Set.of("min", "max", "mixing");

	/** What the civ-founding block may say (§S3.1). {@code evil} is the one with no consumer. */
	private static final Set<String> CIV_FIELDS = Set.of("default_site_type", "ethics", "values",
			"positions", "evil");

	/**
	 * What one value declaration may say (§S3.1.1). Checked here for the reason a trait row is: the
	 * key is a value type a pack names, and {@code range} misspelled is not a codec failure — it is
	 * a value that quietly stops being per-civ character and becomes a racial constant, which reads
	 * as thirty-three civilizations that happen to agree.
	 */
	private static final Set<String> VALUE_FIELDS = Set.of("base", "range");

	private static final Set<String> RANGE_FIELDS = Set.of("min", "max");

	/**
	 * Datapack content, not world state, so it hangs off the listener. Written on the reload thread
	 * and read by simulation on the main thread; the reference swap is atomic and what it points at
	 * is immutable.
	 */
	private volatile Races races;

	RaceLoader() {
	}

	/** Registers the loader and returns it. Call once, from mod init. */
	public static RaceLoader register() {
		RaceLoader loader = new RaceLoader();
		ResourceLoader.get(PackType.SERVER_DATA).registerReloadListener(LISTENER_ID, loader);
		return loader;
	}

	/**
	 * The peoples from the most recent reload.
	 *
	 * @throws IllegalStateException before the first datapack load. Returning an empty table here
	 *         would turn a lifecycle bug into a world whose settlements are all uninhabited.
	 */
	public Races races() {
		Races loaded = races;

		if (loaded == null) {
			throw new IllegalStateException("races read before the first datapack reload");
		}

		return loaded;
	}

	/**
	 * Runs both halves of a reload against {@code resources} on the calling thread. Package-private
	 * so tests drive the exact prepare/apply pair the server runs rather than parsing the files down
	 * a second path.
	 */
	Races reloadFrom(ResourceManager resources) {
		ProfilerFiller profiler = InactiveProfiler.INSTANCE;
		apply(prepare(resources, profiler), resources, profiler);
		return races();
	}

	@Override
	protected Races prepare(ResourceManager resources, ProfilerFiller profiler) {
		Map<Identifier, Race> loaded = new LinkedHashMap<>();

		RACES.listMatchingResources(resources).forEach((file, resource) -> {
			Identifier id = RACES.fileToId(file);
			loaded.put(id, parse(file, resource, id));
		});

		if (loaded.isEmpty()) {
			throw new IllegalStateException("no races loaded from data/<ns>/dwarfcraft/race; every "
					+ "headcount and every figure carries a race (§S3.1), so a world with none is a "
					+ "world whose sites cannot be populated");
		}

		return Races.of(loaded);
	}

	@Override
	protected void apply(Races loaded, ResourceManager resources, ProfilerFiller profiler) {
		races = loaded;
		DwarfCraft.LOGGER.info("Loaded {} races", loaded.size());
	}

	@Override
	public String getName() {
		return LISTENER_ID.toString();
	}

	private static Race parse(Identifier file, Resource resource, Identifier id) {
		JsonObject json = readObject(file, resource);

		for (String key : json.keySet()) {
			if (!FIELDS.contains(key)) {
				throw new IllegalStateException(file + " declares unknown field '" + key
						+ "'; a race accepts " + FIELDS);
			}
		}

		checkLifespanFields(file, json);
		checkTraitFields(file, json);
		checkCivilizationFields(file, json);

		try {
			return Race.codec(id).parse(JsonOps.INSTANCE, json)
					.getOrThrow(message -> new IllegalStateException(file + ": " + message));
		} catch (IllegalArgumentException refused) {
			// A race's own invariants — the age band's width, adulthood arriving before certain
			// death — fire inside the codec, which knows the numbers but not the file they came
			// from. Rethrown rather than swallowed: a pack author needs the filename most of all.
			throw new IllegalStateException(file + ": " + refused.getMessage(), refused);
		}
	}

	/**
	 * Refuses a typo inside the lifespan (§A7.3). A declared band that is missing an end is a codec
	 * failure and needs nothing here; a band carrying {@code mn} alongside its two real ends is not,
	 * and the field it belongs to is one whose absence changes what the people is.
	 */
	private static void checkLifespanFields(Identifier file, JsonObject json) {
		JsonElement declared = json.get("lifespan");

		if (declared == null) {
			return;
		}

		JsonObject band = requireObject(file, declared, "'lifespan'",
				"it is the min and max of the range a death by age is drawn across, and a people "
						+ "age never kills omits the field rather than widening it");

		for (String key : band.keySet()) {
			if (!LIFESPAN_FIELDS.contains(key)) {
				throw new IllegalStateException(file + " declares unknown field '" + key
						+ "' on 'lifespan'; a lifespan accepts " + LIFESPAN_FIELDS);
			}
		}
	}

	/**
	 * Refuses a typo inside a trait row. The trait ids themselves are not checked against anything
	 * and cannot be: a pack names its own traits, and one no renderer consumes yet is the state
	 * every trait passes through while its art is drawn (§6.1).
	 */
	private static void checkTraitFields(Identifier file, JsonObject json) {
		JsonElement traits = json.get("traits");

		if (traits == null) {
			return;
		}

		if (!traits.isJsonObject()) {
			throw new IllegalStateException(file + " declares 'traits' as something other than an "
					+ "object; it is a table keyed by trait id");
		}

		for (Map.Entry<String, JsonElement> trait : traits.getAsJsonObject().entrySet()) {
			if (!trait.getValue().isJsonObject()) {
				throw new IllegalStateException(file + " declares trait '" + trait.getKey()
						+ "' as something other than an object; a trait is a range and a mixing "
						+ "model");
			}

			for (String key : trait.getValue().getAsJsonObject().keySet()) {
				if (!TRAIT_FIELDS.contains(key)) {
					throw new IllegalStateException(file + " declares unknown field '" + key
							+ "' on trait '" + trait.getKey() + "'; a trait accepts " + TRAIT_FIELDS);
				}
			}
		}
	}

	/**
	 * Refuses a typo inside the civ-founding block (§S3.1). The ethics rows are not checked against
	 * the loaded triggers and cannot be — {@code EthicsLoader} is a separate listener with no
	 * ordering against this one — so what fails here is the token, and the reference fails at the
	 * dereference, where {@link com.dwarfcraft.sim.ethics.EthicBlock#layer} has the table in hand.
	 */
	private static void checkCivilizationFields(Identifier file, JsonObject json) {
		JsonElement declared = json.get("civilization");

		if (declared == null) {
			return;
		}

		JsonObject civ = requireObject(file, declared, "'civilization'",
				"it is the block a civilization of this people dereferences");

		for (String key : civ.keySet()) {
			if (!CIV_FIELDS.contains(key)) {
				throw new IllegalStateException(file + " declares unknown field '" + key
						+ "' on 'civilization'; the block accepts " + CIV_FIELDS);
			}
		}

		checkValueFields(file, civ.get("values"));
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
