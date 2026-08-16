package com.dwarfcraft.sim.work;

import com.dwarfcraft.DwarfCraft;
import com.dwarfcraft.sim.text.TextSetLoader;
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
 * Loads {@code data/<ns>/dwarfcraft/content_form/<name>.json} into {@link ContentForms} (§2.1).
 *
 * <p><b>Malformed hard-fails the reload, naming the file and the token.</b> Files are read directly
 * rather than through {@code SimpleJsonResourceReloadListener}, whose contract is to log a bad file
 * and carry on — which for this registry means a form that quietly stopped existing and a scribe
 * who quietly stopped writing chronicles. The same discipline {@code EthicsLoader} keeps, for the
 * same reason, and the two are separate listeners because they share no cross-check: an ethic
 * trigger and a literary form are not in one key space and never collide.
 *
 * <p>Three things fail rather than default:
 *
 * <ul>
 *   <li>a field the entry does not declare — {@code title_sets} for {@code title_set} would silently
 *       leave a form untitled, and untitled is a legal state, so nothing downstream could tell the
 *       typo from the design;
 *   <li>a {@code title_set} no pack ships, for exactly the same reason: a typo and a deliberately
 *       untitled form are indistinguishable by the time a book is being titled;
 *   <li>an empty registry, in {@link ContentForms}.
 * </ul>
 *
 * <p>The set check is why this listener reads the text loader's file layout rather than its table:
 * reload listeners have no ordering between them, so asking {@code TextSets} for the sets of a load
 * that may not have happened yet would make the check pass or fail by luck. The same
 * {@link ResourceManager} this reload is being run against is the one thing both halves agree on.
 */
public final class ContentFormLoader extends SimplePreparableReloadListener<ContentForms> {
	public static final Identifier LISTENER_ID = DwarfCraft.id("content_form");

	private static final FileToIdConverter FORMS = FileToIdConverter.json("dwarfcraft/content_form");

	/** What one form file may say. Anything else is a typo, and a typo is a load failure. */
	private static final Set<String> FIELDS = Set.of("title_set", "readership", "values_agenda");

	/**
	 * Datapack content, not world state, so it hangs off the listener. Written on the reload thread
	 * and read by simulation on the main thread; the reference swap is atomic and what it points at
	 * is immutable.
	 */
	private volatile ContentForms forms;

	ContentFormLoader() {
	}

	/** Registers the loader and returns it. Call once, from mod init. */
	public static ContentFormLoader register() {
		ContentFormLoader loader = new ContentFormLoader();
		ResourceLoader.get(PackType.SERVER_DATA).registerReloadListener(LISTENER_ID, loader);
		return loader;
	}

	/**
	 * The forms from the most recent reload.
	 *
	 * @throws IllegalStateException before the first datapack load. There is no legal empty value
	 *         here (see {@link ContentForms}), so returning one would turn a lifecycle bug into a
	 *         world where nothing can be written.
	 */
	public ContentForms forms() {
		ContentForms loaded = forms;

		if (loaded == null) {
			throw new IllegalStateException("content forms read before the first datapack reload");
		}

		return loaded;
	}

	/**
	 * Runs both halves of a reload against {@code resources} on the calling thread. Package-private
	 * so tests drive the exact prepare/apply pair the server runs rather than parsing the files down
	 * a second path.
	 */
	ContentForms reloadFrom(ResourceManager resources) {
		ProfilerFiller profiler = InactiveProfiler.INSTANCE;
		apply(prepare(resources, profiler), resources, profiler);
		return forms();
	}

	@Override
	protected ContentForms prepare(ResourceManager resources, ProfilerFiller profiler) {
		Map<Identifier, ContentForm> loaded = new LinkedHashMap<>();

		FORMS.listMatchingResources(resources).forEach((file, resource) -> {
			Identifier id = FORMS.fileToId(file);
			ContentForm form = parse(file, resource, id);

			form.titleSet().ifPresent(set -> requireShipped(resources, file, set));
			loaded.put(id, form);
		});

		return ContentForms.of(loaded);
	}

	@Override
	protected void apply(ContentForms loaded, ResourceManager resources, ProfilerFiller profiler) {
		forms = loaded;
		DwarfCraft.LOGGER.info("Loaded {} content forms", loaded.size());
	}

	@Override
	public String getName() {
		return LISTENER_ID.toString();
	}

	private static ContentForm parse(Identifier file, Resource resource, Identifier id) {
		JsonObject json = readObject(file, resource);

		for (String key : json.keySet()) {
			if (!FIELDS.contains(key)) {
				throw new IllegalStateException(file + " declares unknown field '" + key
						+ "'; a content form accepts " + FIELDS);
			}
		}

		return ContentForm.codec(id).parse(JsonOps.INSTANCE, json)
				.getOrThrow(message -> new IllegalStateException(file + ": " + message));
	}

	private static void requireShipped(ResourceManager resources, Identifier file, Identifier set) {
		if (resources.getResource(TextSetLoader.files().idToFile(set)).isEmpty()) {
			throw new IllegalStateException(file + " draws its titles from " + set
					+ ", which no pack ships; a form with no set is written untitled (§2.2), so a "
					+ "misspelt set would be a silently untitled form rather than an error");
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
