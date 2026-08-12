package com.dwarfcraft.sim.recall;

import com.dwarfcraft.DwarfCraft;
import com.dwarfcraft.sim.knowledge.KnowledgeLoader;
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
 * Loads {@code data/<ns>/dwarfcraft/event_shape/<type>.json} into {@link EventShapes} (§2.3).
 *
 * <p>A pack adding an event type ships its slots here and its sentences in
 * {@code dwarfcraft/text/event_prose/<type>.txt}, and edits no DwarfCraft file to do it.
 *
 * <p><b>Malformed hard-fails the reload, naming the file and the token</b>, as
 * {@code ContentFormLoader} and {@code KnowledgeLoader} do and for the same reason: the
 * {@code SimpleJsonResourceReloadListener} contract is to log a bad file and carry on, which here
 * means a slot that quietly stopped existing and every account of that event type quietly naming
 * one fewer person. Vaguer accounts are a legal state in this layer, so nothing downstream could
 * ever tell the typo from the design.
 *
 * <p>Three things fail rather than default: an unknown field, a slot token that is not a
 * {@code [TOKEN]} name or shadows the shared vocabulary ({@link EventShape}), and a
 * {@code requires} naming a knowledge flag no pack ships. The last is checked against the resource
 * manager rather than against {@link KnowledgeLoader}'s table, because reload listeners have no
 * ordering between them — asking for a tree that may not have loaded yet would make the check pass
 * or fail by luck.
 *
 * <p>An empty table is not a failure ({@link EventShapes}).
 */
public final class EventShapeLoader extends SimplePreparableReloadListener<EventShapes> {
	public static final Identifier LISTENER_ID = DwarfCraft.id("event_shape");

	private static final FileToIdConverter SHAPES = FileToIdConverter.json("dwarfcraft/event_shape");

	/** What one event shape file may say. Anything else is a typo, and a typo is a load failure. */
	private static final Set<String> FIELDS = Set.of("roles");

	/**
	 * Datapack content, not world state, so it hangs off the listener. Written on the reload thread
	 * and read by simulation on the main thread; the reference swap is atomic and what it points at
	 * is immutable.
	 */
	private volatile EventShapes shapes;

	EventShapeLoader() {
	}

	/** Registers the loader and returns it. Call once, from mod init. */
	public static EventShapeLoader register() {
		EventShapeLoader loader = new EventShapeLoader();
		ResourceLoader.get(PackType.SERVER_DATA).registerReloadListener(LISTENER_ID, loader);
		return loader;
	}

	/**
	 * The shapes from the most recent reload, or {@link EventShapes#NONE} before the first one.
	 *
	 * <p>Unlike the loaders that throw here, an empty table is a legal value for this one: an
	 * account that binds no slots is what a teller who can name nobody produces, and it narrates.
	 * A throw would turn a startup ordering question into a crash in the middle of a page.
	 */
	public EventShapes shapes() {
		EventShapes loaded = shapes;
		return loaded == null ? EventShapes.NONE : loaded;
	}

	/**
	 * Runs both halves of a reload against {@code resources} on the calling thread. Package-private
	 * so tests drive the exact prepare/apply pair the server runs rather than parsing the files down
	 * a second path.
	 */
	EventShapes reloadFrom(ResourceManager resources) {
		ProfilerFiller profiler = InactiveProfiler.INSTANCE;
		apply(prepare(resources, profiler), resources, profiler);
		return shapes();
	}

	@Override
	protected EventShapes prepare(ResourceManager resources, ProfilerFiller profiler) {
		Map<Identifier, EventShape> loaded = new LinkedHashMap<>();

		SHAPES.listMatchingResources(resources).forEach((file, resource) -> {
			Identifier type = SHAPES.fileToId(file);
			EventShape shape = parse(file, resource, type);

			requireDeclaredGates(resources, file, shape);
			loaded.put(type, shape);
		});

		return EventShapes.of(loaded);
	}

	@Override
	protected void apply(EventShapes loaded, ResourceManager resources, ProfilerFiller profiler) {
		shapes = loaded;
		DwarfCraft.LOGGER.info("Loaded {} event shapes", loaded.size());
	}

	@Override
	public String getName() {
		return LISTENER_ID.toString();
	}

	private static EventShape parse(Identifier file, Resource resource, Identifier type) {
		JsonObject json = readObject(file, resource);

		for (String key : json.keySet()) {
			if (!FIELDS.contains(key)) {
				throw new IllegalStateException(file + " declares unknown field '" + key
						+ "'; an event shape accepts " + FIELDS);
			}
		}

		return EventShape.codec(type).parse(JsonOps.INSTANCE, json)
				.getOrThrow(message -> new IllegalStateException(file + ": " + message));
	}

	/**
	 * A gate naming a flag nothing declares is a slot no teller can ever speak, which reads exactly
	 * like a slot deliberately left out of the shipped banks. Caught here, where the file that
	 * mistyped it can be named.
	 */
	private static void requireDeclaredGates(ResourceManager resources, Identifier file,
			EventShape shape) {
		for (EventShape.Slot slot : shape.slots()) {
			slot.requires().ifPresent(flag -> {
				if (!KnowledgeLoader.declaresFlag(resources, flag)) {
					throw new IllegalStateException(file + " gates the slot [" + slot.token()
							+ "] behind " + flag + ", which no pack declares as a knowledge flag "
							+ "(§2.5). A gate nobody can hold is a slot nobody can ever name, and "
							+ "an account that names less is a legal state — so nothing downstream "
							+ "could tell this from the design");
				}
			});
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
