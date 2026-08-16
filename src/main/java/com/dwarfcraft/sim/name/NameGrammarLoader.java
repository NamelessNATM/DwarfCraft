package com.dwarfcraft.sim.name;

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
 * Loads {@code data/<ns>/dwarfcraft/name_type/<id>.json} into the {@link NameGrammar} table (§S10.7).
 *
 * <p><b>The filename is the name type and the body is its two rates.</b> Name types were the last
 * key in the naming tree with no loader at all — the id was persisted on every {@link Name} and
 * interned per row in the tombstone ledger, one value existed, and nothing read a resource to define
 * a second. This is that loader, so §S10.7's rows are content rather than a switch in Java.
 *
 * <p><b>Malformed hard-fails the reload, naming the file and the token.</b> Files are read directly
 * rather than through {@code SimpleJsonResourceReloadListener}, whose contract is to log a bad file
 * and continue — which here would mean a name type that quietly stopped existing, and every object
 * of that kind then failing to compose or, worse, taking some other row. That is the same swallowed
 * validation the lexicon loader was found to have, written the right way round the first time.
 *
 * <p>An unknown field fails for its own reason: the rates are keyed on the name type and nothing
 * else (§S10.7), so a row naming a category or a language would be authoring that looks like tuning
 * and takes effect nowhere.
 */
public final class NameGrammarLoader extends SimplePreparableReloadListener<NameGrammar> {
	public static final Identifier LISTENER_ID = DwarfCraft.id("name_type");

	private static final FileToIdConverter NAME_TYPES = FileToIdConverter.json("dwarfcraft/name_type");

	/** What one row may say. Both rates are required: neither has a defensible default (§S10.7). */
	private static final Set<String> FIELDS = Set.of("compound", "full_form");

	/**
	 * Datapack content, not world state, so it hangs off the listener. Written on the reload thread
	 * and read by simulation on the main thread; the reference swap is atomic and what it points at
	 * is immutable.
	 */
	private volatile NameGrammar grammar;

	NameGrammarLoader() {
	}

	/** Registers the loader and returns it. Call once, from mod init. */
	public static NameGrammarLoader register() {
		NameGrammarLoader loader = new NameGrammarLoader();
		ResourceLoader.get(PackType.SERVER_DATA).registerReloadListener(LISTENER_ID, loader);
		return loader;
	}

	/**
	 * The grammar table from the most recent reload.
	 *
	 * @throws IllegalStateException before the first datapack load. There is no legal empty value
	 *         here (see {@link NameGrammar#of}), so returning one would turn a lifecycle bug into a
	 *         world where nothing can be named.
	 */
	public NameGrammar nameTypes() {
		NameGrammar loaded = grammar;

		if (loaded == null) {
			throw new IllegalStateException("name types read before the first datapack reload");
		}

		return loaded;
	}

	/**
	 * Runs both halves of a reload against {@code resources} on the calling thread. Package-private
	 * so tests drive the exact prepare/apply pair the server runs rather than parsing the files down
	 * a second path.
	 */
	NameGrammar reloadFrom(ResourceManager resources) {
		ProfilerFiller profiler = InactiveProfiler.INSTANCE;
		apply(prepare(resources, profiler), resources, profiler);
		return nameTypes();
	}

	@Override
	protected NameGrammar prepare(ResourceManager resources, ProfilerFiller profiler) {
		Map<Identifier, NameType> loaded = new LinkedHashMap<>();

		NAME_TYPES.listMatchingResources(resources)
				.forEach((file, resource) -> loaded.put(NAME_TYPES.fileToId(file), parse(file, resource)));

		return NameGrammar.of(loaded);
	}

	@Override
	protected void apply(NameGrammar loaded, ResourceManager resources, ProfilerFiller profiler) {
		grammar = loaded;
		DwarfCraft.LOGGER.info("Loaded {} name types", loaded.size());
	}

	@Override
	public String getName() {
		return LISTENER_ID.toString();
	}

	private static NameType parse(Identifier file, Resource resource) {
		JsonObject json = readObject(file, resource);

		for (String key : json.keySet()) {
			if (!FIELDS.contains(key)) {
				throw new IllegalStateException(file + " declares unknown field '" + key
						+ "'; a name type is its two rates and nothing else (§S10.7) — the category that "
						+ "picks word tables is a separate id and never carries a probability");
			}
		}

		try {
			return NameType.CODEC.parse(JsonOps.INSTANCE, json)
					.getOrThrow(message -> new IllegalStateException(file + ": " + message));
		} catch (IllegalArgumentException e) {
			// NameType validates in its constructor so hand-built and datapack rows fail alike; the
			// codec lets that through untouched, and this is where the file's name is added back.
			throw new IllegalStateException(file + ": " + e.getMessage(), e);
		}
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
