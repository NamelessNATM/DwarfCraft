package com.dwarfcraft.sim.figure;

import com.dwarfcraft.DwarfCraft;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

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
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Loads {@code data/<ns>/dwarfcraft/counter/<name>.json} into {@link Counters} (§S8.1).
 *
 * <p><b>The file is the declaration and the filename is the id.</b> A counter entry carries no
 * fields today, so a shipped file is an empty object: what a tally means is decided by the system
 * that writes it, and the thresholds that would read one do not exist yet. A file per counter rather
 * than one list because that is what lets a pack add, override or delete a single counter without
 * restating the rest.
 *
 * <p><b>Malformed hard-fails the reload, naming the file and the token.</b> Files are read directly
 * rather than through {@code SimpleJsonResourceReloadListener}, whose contract is to log a bad file
 * and carry on — which here means a counter that quietly stopped existing. Any field at all is a
 * failure for the same reason a misspelt one is elsewhere: nothing reads a counter's body, so a
 * field written in good faith would be silently ignored for as long as it took somebody to notice
 * their tuning did nothing.
 */
public final class CounterLoader extends SimplePreparableReloadListener<Counters> {
	public static final Identifier LISTENER_ID = DwarfCraft.id("counter");

	private static final FileToIdConverter COUNTERS = FileToIdConverter.json("dwarfcraft/counter");

	/**
	 * Datapack content, not world state, so it hangs off the listener. Written on the reload thread
	 * and read by simulation on the main thread; the reference swap is atomic and what it points at
	 * is immutable.
	 */
	private volatile Counters counters;

	CounterLoader() {
	}

	/** Registers the loader and returns it. Call once, from mod init. */
	public static CounterLoader register() {
		CounterLoader loader = new CounterLoader();
		ResourceLoader.get(PackType.SERVER_DATA).registerReloadListener(LISTENER_ID, loader);
		return loader;
	}

	/**
	 * The counters from the most recent reload.
	 *
	 * @throws IllegalStateException before the first datapack load. There is no legal empty value
	 *         here (see {@link Counters#of}), so returning one would turn a lifecycle bug into a
	 *         world that declares no tallies.
	 */
	public Counters counters() {
		Counters loaded = counters;

		if (loaded == null) {
			throw new IllegalStateException("counters read before the first datapack reload");
		}

		return loaded;
	}

	/**
	 * Runs both halves of a reload against {@code resources} on the calling thread. Package-private
	 * so tests drive the exact prepare/apply pair the server runs rather than parsing the files down
	 * a second path.
	 */
	Counters reloadFrom(ResourceManager resources) {
		ProfilerFiller profiler = InactiveProfiler.INSTANCE;
		apply(prepare(resources, profiler), resources, profiler);
		return counters();
	}

	@Override
	protected Counters prepare(ResourceManager resources, ProfilerFiller profiler) {
		Set<Identifier> loaded = new LinkedHashSet<>();

		COUNTERS.listMatchingResources(resources).forEach((file, resource) -> {
			requireEmptyObject(file, resource);
			loaded.add(COUNTERS.fileToId(file));
		});

		return Counters.of(loaded);
	}

	@Override
	protected void apply(Counters loaded, ResourceManager resources, ProfilerFiller profiler) {
		counters = loaded;
		DwarfCraft.LOGGER.info("Loaded {} counters", loaded.size());
	}

	@Override
	public String getName() {
		return LISTENER_ID.toString();
	}

	private static void requireEmptyObject(Identifier file, Resource resource) {
		JsonObject json = readObject(file, resource);

		for (String key : json.keySet()) {
			throw new IllegalStateException(file + " declares field '" + key
					+ "'; a counter entry is its name and nothing else (§S8.1) — what a tally is worth "
					+ "is decided by systems that do not exist yet, so a field here would be read by "
					+ "nobody and look like tuning that took effect");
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
