package com.dwarfcraft.sim.knowledge;

import com.dwarfcraft.DwarfCraft;
import com.dwarfcraft.sim.ethics.EthicsLoader;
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
 * Loads {@code data/<ns>/dwarfcraft/knowledge/<category…>/<name>.json} into {@link KnowledgeFlags}
 * (§2.5).
 *
 * <p><b>The directory layout is the tree.</b> A flag under {@code knowledge/philosophy/metaphysics/}
 * is a flag of {@code philosophy.metaphysics}, and no file says so. A declared tree could disagree
 * with the files that make it up; this one cannot, and a pack extends a branch by dropping a file
 * in it.
 *
 * <p><b>Malformed hard-fails the reload, naming the file and the token</b>, as
 * {@code ContentFormLoader} and {@code EthicsLoader} do and for the same reason: the
 * {@code SimpleJsonResourceReloadListener} contract is to log a bad file and carry on, which here
 * means a fact that quietly stopped existing and every book teaching it quietly teaching nothing.
 *
 * <p>The clash check is why this listener reads the ethics loader's file layout rather than its
 * table. A flag, a value type and an ethic trigger are all reachable as a
 * {@code ReferenceTarget.OfTopic} token, which resolves nothing and so cannot tell them apart — one
 * id meaning both a fact and an abstraction is an ambiguity nothing downstream could detect. Reload
 * listeners have no ordering between them, so asking for a table that may not have loaded yet would
 * make the check pass or fail by luck; the {@link ResourceManager} this reload runs against is the
 * one thing both halves agree on.
 */
public final class KnowledgeLoader extends SimplePreparableReloadListener<KnowledgeFlags> {
	public static final Identifier LISTENER_ID = DwarfCraft.id("knowledge");

	private static final FileToIdConverter FLAGS = FileToIdConverter.json("dwarfcraft/knowledge");

	/** What one flag file may say. Anything else is a typo, and a typo is a load failure. */
	private static final Set<String> FIELDS = Set.of("bit");

	/**
	 * Datapack content, not world state, so it hangs off the listener. Written on the reload thread
	 * and read by simulation on the main thread; the reference swap is atomic and what it points at
	 * is immutable.
	 */
	private volatile KnowledgeFlags flags;

	KnowledgeLoader() {
	}

	/**
	 * Whether any pack in {@code resources} declares the flag {@code id}.
	 *
	 * <p>For another listener's cross-check, in the shape {@code EthicsLoader.declaresTopic} has and
	 * for the same reason: reload listeners have no ordering between them, so a check against
	 * {@link #flags()} would pass or fail by whichever load had happened yet. The resource manager
	 * the reload is running against is the one thing both halves agree on.
	 */
	public static boolean declaresFlag(ResourceManager resources, Identifier id) {
		return resources.getResource(FLAGS.idToFile(id)).isPresent();
	}

	/** Registers the loader and returns it. Call once, from mod init. */
	public static KnowledgeLoader register() {
		KnowledgeLoader loader = new KnowledgeLoader();
		ResourceLoader.get(PackType.SERVER_DATA).registerReloadListener(LISTENER_ID, loader);
		return loader;
	}

	/**
	 * The flags from the most recent reload.
	 *
	 * @throws IllegalStateException before the first datapack load. There is no legal empty value
	 *         here (see {@link KnowledgeFlags}), so returning one would turn a lifecycle bug into a
	 *         world where reading teaches nothing.
	 */
	public KnowledgeFlags flags() {
		KnowledgeFlags loaded = flags;

		if (loaded == null) {
			throw new IllegalStateException("knowledge flags read before the first datapack reload");
		}

		return loaded;
	}

	/**
	 * Runs both halves of a reload against {@code resources} on the calling thread. Package-private
	 * so tests drive the exact prepare/apply pair the server runs rather than parsing the files down
	 * a second path.
	 */
	KnowledgeFlags reloadFrom(ResourceManager resources) {
		ProfilerFiller profiler = InactiveProfiler.INSTANCE;
		apply(prepare(resources, profiler), resources, profiler);
		return flags();
	}

	@Override
	protected KnowledgeFlags prepare(ResourceManager resources, ProfilerFiller profiler) {
		Map<Identifier, KnowledgeFlag> loaded = new LinkedHashMap<>();

		FLAGS.listMatchingResources(resources).forEach((file, resource) -> {
			Identifier id = FLAGS.fileToId(file);

			requireUnclaimedToken(resources, file, id);
			loaded.put(id, parse(file, resource, id));
		});

		return KnowledgeFlags.of(loaded);
	}

	@Override
	protected void apply(KnowledgeFlags loaded, ResourceManager resources, ProfilerFiller profiler) {
		flags = loaded;
		DwarfCraft.LOGGER.info("Loaded {} knowledge flags across {} categories", loaded.size(),
				loaded.categories().size());
	}

	@Override
	public String getName() {
		return LISTENER_ID.toString();
	}

	private static KnowledgeFlag parse(Identifier file, Resource resource, Identifier id) {
		JsonObject json = readObject(file, resource);

		for (String key : json.keySet()) {
			if (!FIELDS.contains(key)) {
				throw new IllegalStateException(file + " declares unknown field '" + key
						+ "'; a knowledge flag accepts " + FIELDS);
			}
		}

		return KnowledgeFlag.codec(id).parse(JsonOps.INSTANCE, json)
				.getOrThrow(message -> new IllegalStateException(file + ": " + message));
	}

	private static void requireUnclaimedToken(ResourceManager resources, Identifier file,
			Identifier id) {
		if (EthicsLoader.declaresTopic(resources, id)) {
			throw new IllegalStateException(file + " declares the flag " + id + ", which is already "
					+ "an act or an abstraction (§E1.2). A work points at all three as one kind of "
					+ "token (§2.1), so a shared id is a book nothing can tell the subject of");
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
