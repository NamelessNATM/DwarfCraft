package com.dwarfcraft.sim.language.gen;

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
 * Loads {@code data/<ns>/dwarfcraft/language_generator/<key>.json} into {@link LanguageGenerators}.
 *
 * <p>The generator is data too. A pack that wants an eleventh-hour tongue for its own pantheon adds
 * a key here rather than a class, and a pack that dislikes how divine names sound overrides
 * {@code dwarfcraft:divine} the ordinary way.
 */
public final class LanguageGeneratorLoader extends SimpleJsonResourceReloadListener<Phonology> {
	public static final Identifier LISTENER_ID = DwarfCraft.id("language_generator");
	private static final FileToIdConverter FILES =
			FileToIdConverter.json("dwarfcraft/language_generator");

	/** Datapack content, swapped atomically on reload; the table it points at is immutable. */
	private volatile LanguageGenerators generators;

	LanguageGeneratorLoader() {
		super(Phonology.CODEC, FILES);
	}

	/** Registers the loader and returns it. Call once, from mod init. */
	public static LanguageGeneratorLoader register() {
		LanguageGeneratorLoader loader = new LanguageGeneratorLoader();
		ResourceLoader.get(PackType.SERVER_DATA).registerReloadListener(LISTENER_ID, loader);
		return loader;
	}

	/**
	 * The generator keys from the most recent reload.
	 *
	 * @throws IllegalStateException before the first datapack load. An empty table is a legal value,
	 *         so returning one would turn a lifecycle bug into a world that silently mints nothing.
	 */
	public LanguageGenerators generators() {
		LanguageGenerators loaded = generators;

		if (loaded == null) {
			throw new IllegalStateException("language generators read before the first datapack reload");
		}

		return loaded;
	}

	/**
	 * Runs both halves of a reload against {@code resources} on the calling thread. Package-private
	 * so tests drive the exact prepare/apply pair the server runs (§S11.1).
	 */
	LanguageGenerators reloadFrom(ResourceManager resources) {
		ProfilerFiller profiler = InactiveProfiler.INSTANCE;
		apply(prepare(resources, profiler), resources, profiler);
		return generators();
	}

	@Override
	protected void apply(Map<Identifier, Phonology> loaded, ResourceManager resources,
			ProfilerFiller profiler) {
		generators = LanguageGenerators.of(loaded);
		DwarfCraft.LOGGER.info("Loaded {} language generator keys", generators.size());
	}

	@Override
	public String getName() {
		return LISTENER_ID.toString();
	}
}
