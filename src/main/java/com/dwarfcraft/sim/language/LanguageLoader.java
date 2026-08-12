package com.dwarfcraft.sim.language;

import com.dwarfcraft.DwarfCraft;

import net.fabricmc.fabric.api.resource.v1.ResourceLoader;

import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.InactiveProfiler;
import net.minecraft.util.profiling.ProfilerFiller;

import java.util.Map;

/**
 * Loads {@code data/<ns>/dwarfcraft/language/<language>.json} into a {@link Languages} table.
 *
 * <p>The only door into languages (§S11.1). The shipped dwarvish cipher, a modder's tongue and a
 * world-minted divine language (§S11.2) all arrive here as datapack files; the loader cannot tell
 * which pack a language came from, which is exactly the property §S11.4 depends on when it says
 * origin changes precisely one thing and nothing else branches on it.
 */
public final class LanguageLoader extends SimpleJsonResourceReloadListener<Language> {
	public static final Identifier LISTENER_ID = DwarfCraft.id("language");
	private static final FileToIdConverter FILES = FileToIdConverter.json("dwarfcraft/language");

	/**
	 * Datapack content, not world data, so it hangs off the listener rather than off
	 * {@code ServerLevel}. Written on the reload thread and read by rendering on the main thread;
	 * the reference swap is atomic and the {@link Languages} it points at is immutable.
	 */
	private volatile Languages languages;

	LanguageLoader() {
		super(Language.CODEC, FILES);
	}

	/** Registers the loader and returns it. Call once, from mod init. */
	public static LanguageLoader register() {
		LanguageLoader loader = new LanguageLoader();
		ResourceLoader.get(PackType.SERVER_DATA).registerReloadListener(LISTENER_ID, loader);
		return loader;
	}

	/**
	 * The languages from the most recent reload.
	 *
	 * @throws IllegalStateException before the first datapack load. An empty table would be a legal
	 *         value here (see {@link Languages}), so returning one would turn a lifecycle bug into
	 *         every name silently rendering in English.
	 */
	public Languages languages() {
		Languages loaded = languages;

		if (loaded == null) {
			throw new IllegalStateException("languages read before the first datapack reload");
		}

		return loaded;
	}

	/**
	 * Runs both halves of a reload against {@code resources} on the calling thread. Package-private
	 * so tests drive the exact prepare/apply pair the server runs rather than re-parsing the files
	 * down a second path the mod does not use (§S11.1).
	 */
	Languages reloadFrom(ResourceManager resources) {
		ProfilerFiller profiler = InactiveProfiler.INSTANCE;
		apply(prepare(resources, profiler), resources, profiler);
		return languages();
	}

	@Override
	protected void apply(Map<Identifier, Language> loaded, ResourceManager resources,
			ProfilerFiller profiler) {
		languages = Languages.of(loaded);
		DwarfCraft.LOGGER.info("Loaded {} languages", languages.size());
	}

	@Override
	public String getName() {
		return LISTENER_ID.toString();
	}
}
