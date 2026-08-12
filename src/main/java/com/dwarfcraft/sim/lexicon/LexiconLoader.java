package com.dwarfcraft.sim.lexicon;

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
 * Loads {@code data/<ns>/dwarfcraft/lexicon/<concept>.json} into a {@link Lexicon}.
 *
 * <p>This is the only door into the lexicon (§S11.1). The shipped concepts under the
 * {@code dwarfcraft} namespace, a modder's hand-authored pack and a world-generated language pack
 * all arrive here as files in a datapack; there is no runtime construction path to add a concept,
 * and the loader cannot tell which pack a concept came from. Generated content therefore gets the
 * one parser, the one validation pass and the one set of error messages.
 *
 * <p>Directory is mod-namespaced ({@code dwarfcraft/lexicon}, not {@code lexicon}) so a datapack
 * can add DwarfCraft concepts under its own namespace without claiming a top-level datapack
 * directory name.
 */
public final class LexiconLoader extends SimpleJsonResourceReloadListener<LexiconEntry> {
	public static final Identifier LISTENER_ID = DwarfCraft.id("lexicon");
	private static final FileToIdConverter FILES = FileToIdConverter.json("dwarfcraft/lexicon");

	/**
	 * Not world data — datapack content, the same lifetime and reload semantics as vanilla recipes,
	 * so it hangs off the listener rather than off {@code ServerLevel}. The field is written on the
	 * reload thread and read by simulation on the main thread; the reference swap is atomic and the
	 * {@link Lexicon} it points at is immutable.
	 */
	private volatile Lexicon lexicon;

	LexiconLoader() {
		super(LexiconEntry.CODEC, FILES);
	}

	/** Registers the loader and returns it. Call once, from mod init. */
	public static LexiconLoader register() {
		LexiconLoader loader = new LexiconLoader();
		ResourceLoader.get(PackType.SERVER_DATA).registerReloadListener(LISTENER_ID, loader);
		return loader;
	}

	/**
	 * The concepts from the most recent reload.
	 *
	 * @throws IllegalStateException before the first datapack load. Returning an empty lexicon here
	 *         would turn a lifecycle bug into names silently composed from nothing.
	 */
	public Lexicon lexicon() {
		Lexicon loaded = lexicon;

		if (loaded == null) {
			throw new IllegalStateException("lexicon read before the first datapack reload");
		}

		return loaded;
	}

	/**
	 * Runs both halves of a reload against {@code resources} on the calling thread and returns the
	 * result. Package-private: this exists so tests can drive a real {@link ResourceManager} —
	 * the shipped pack, a generated one, or both — through the exact prepare/apply pair the server
	 * runs, rather than re-parsing the files down a second path the mod does not use (§S11.1).
	 */
	Lexicon reloadFrom(ResourceManager resources) {
		ProfilerFiller profiler = InactiveProfiler.INSTANCE;
		apply(prepare(resources, profiler), resources, profiler);
		return lexicon();
	}

	@Override
	protected void apply(Map<Identifier, LexiconEntry> entries, ResourceManager resources,
			ProfilerFiller profiler) {
		lexicon = Lexicon.of(entries);
		DwarfCraft.LOGGER.info("Loaded {} lexicon concepts in {} symbol groups",
				lexicon.size(), lexicon.symbolGroups().size());
	}

	@Override
	public String getName() {
		return LISTENER_ID.toString();
	}
}
